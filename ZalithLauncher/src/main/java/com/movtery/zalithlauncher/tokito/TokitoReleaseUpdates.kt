/*
 * Plag Launcher release update checker.
 * Reads public GitHub Releases; it does not download or install APKs automatically.
 */
package com.movtery.zalithlauncher.tokito

import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.path.DOWNLOAD_OKHTTP_CLIENT
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.launcherMMKV
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray

private const val RELEASE_TAG_KEY = "plagLastDismissedGitHubRelease"
private const val RELEASES_URL =
    "https://api.github.com/repos/tokitolaucher/PlagLauncher/releases?per_page=30"
private const val RELEASE_CHECK_CACHE_MS = 30L * 60L * 1000L
private const val TAG = "TokitoReleaseUpdates"

data class TokitoReleaseAsset(
    val fileName: String,
    val downloadUrl: String
)

data class TokitoReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val assets: List<TokitoReleaseAsset> = emptyList()
)

data class TokitoReleaseUpdateState(
    val checking: Boolean = false,
    val release: TokitoReleaseInfo? = null,
    val failed: Boolean = false
)

private data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }
}

object TokitoReleaseUpdates {
    private val _state = MutableStateFlow(TokitoReleaseUpdateState())
    val state: StateFlow<TokitoReleaseUpdateState> = _state.asStateFlow()

    private val lock = Any()

    @Volatile
    private var running = false

    @Volatile
    private var lastCheckAt = 0L

    /**
     * Checks the official release feed off the UI thread.
     * A release is announced only when its semantic version is newer than this installed build.
     */
    suspend fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && lastCheckAt > 0L && now - lastCheckAt < RELEASE_CHECK_CACHE_MS) return

        synchronized(lock) {
            if (running) return
            running = true
        }
        _state.update { it.copy(checking = true, failed = false) }

        try {
            val update = withContext(Dispatchers.IO) { findNewRelease() }
            _state.value = TokitoReleaseUpdateState(
                checking = false,
                release = update,
                failed = false
            )
        } catch (error: CancellationException) {
            _state.update { it.copy(checking = false) }
            throw error
        } catch (error: Throwable) {
            Logger.warning(TAG, "Could not check the official Plag Launcher releases", error)
            _state.update { it.copy(checking = false, failed = true) }
        } finally {
            lastCheckAt = System.currentTimeMillis()
            running = false
        }
    }

    /** Stops the same release from opening again after the player closes its notice. */
    fun dismiss(tagName: String) {
        runCatching {
            launcherMMKV().putString(RELEASE_TAG_KEY, tagName).apply()
        }.onFailure {
            Logger.warning(TAG, "Could not save the dismissed release", it)
        }
        _state.update { it.copy(release = null) }
    }

    private fun findNewRelease(): TokitoReleaseInfo? {
        val installedVersion = parseVersion(BuildConfig.VERSION_NAME) ?: return null
        val request = createRequestBuilder(RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()

        DOWNLOAD_OKHTTP_CLIENT.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("GitHub Releases returned HTTP ${response.code}")
            }
            val payload = response.body?.string()
                ?: throw IllegalStateException("GitHub Releases returned an empty response")
            val releases = JSONArray(payload)
            val dismissedTag = runCatching {
                launcherMMKV().getString(RELEASE_TAG_KEY, "") ?: ""
            }.getOrDefault("")

            var bestVersion: ReleaseVersion? = null
            var bestRelease: TokitoReleaseInfo? = null

            for (index in 0 until releases.length()) {
                val item = releases.optJSONObject(index) ?: continue
                if (item.optBoolean("draft", false) || item.optBoolean("prerelease", false)) continue

                val tag = item.optString("tag_name").trim()
                val version = parseVersion(tag) ?: continue
                if (version <= installedVersion) continue
                if (bestVersion == null || version > bestVersion) {
                    val url = item.optString("html_url").takeIf {
                        it.startsWith("https://github.com/tokitolaucher/PlagLauncher/releases/")
                    } ?: continue
                    bestVersion = version
                    val assetsJson = item.optJSONArray("assets")
                    val assets = buildList {
                        if (assetsJson != null) {
                            for (assetIndex in 0 until assetsJson.length()) {
                                val asset = assetsJson.optJSONObject(assetIndex) ?: continue
                                val fileName = asset.optString("name").trim()
                                val downloadUrl = asset.optString("browser_download_url").trim()
                                if (fileName.isNotBlank() &&
                                    downloadUrl.startsWith("https://github.com/tokitolaucher/PlagLauncher/releases/download/")
                                ) {
                                    add(TokitoReleaseAsset(fileName, downloadUrl))
                                }
                            }
                        }
                    }
                    bestRelease = TokitoReleaseInfo(
                        tagName = tag,
                        name = item.optString("name").ifBlank { "Plag Launcher $tag" },
                        body = item.optString("body").trim().take(900),
                        htmlUrl = url,
                        assets = assets
                    )
                }
            }
            return bestRelease?.takeUnless { it.tagName == dismissedTag }
        }
    }

    private fun parseVersion(value: String): ReleaseVersion? {
        val match = Regex("""(?i)(?:r|v)?(\d+)\.(\d+)\.(\d+)""").find(value)
            ?: return null
        return runCatching {
            ReleaseVersion(
                major = match.groupValues[1].toInt(),
                minor = match.groupValues[2].toInt(),
                patch = match.groupValues[3].toInt()
            )
        }.getOrNull()
    }
}
