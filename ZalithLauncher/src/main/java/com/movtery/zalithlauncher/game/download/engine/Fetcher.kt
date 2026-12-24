/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.download.engine

import com.movtery.zalithlauncher.path.URL_USER_AGENT
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

private const val TAG = "Fetcher"

/** 响应的状态码、最终地址与响应头集合（键不区分大小写） */
class ResponseInfo(
    val code: Int,
    val url: URL,
    headers: Map<String, List<String>>
) {
    private val values: Map<String, String> = headers.entries
        .associate { it.key.lowercase() to it.value.first() }

    fun header(name: String): String? = values[name.lowercase()]

    fun headerAsLong(name: String): Long = header(name)?.trim()?.toLongOrNull() ?: -1L

    companion object {
        /**
         * 按索引枚举响应头
         */
        fun of(code: Int, url: URL, connection: HttpURLConnection): ResponseInfo {
            val headers = LinkedHashMap<String, MutableList<String>>()
            var index = 0
            while (true) {
                val value = connection.getHeaderField(index) ?: break
                val name = connection.getHeaderFieldKey(index)
                if (!name.isNullOrEmpty()) {
                    headers.getOrPut(name) { mutableListOf() }.add(value)
                }
                index++
            }
            return ResponseInfo(code, url, headers)
        }
    }
}

/** 响应体传输编码；不支持 broker 压缩（如 br），遇到即视为该次尝试失败 */
enum class ContentEncoding {
    IDENTITY, GZIP;

    fun wrap(input: InputStream): InputStream =
        if (this == GZIP) GZIPInputStream(input) else input

    companion object {
        fun fromHeaders(response: ResponseInfo): ContentEncoding {
            val encoding = response.header("content-encoding") ?: return IDENTITY
            return when {
                encoding.isEmpty() || encoding == "identity" -> IDENTITY
                encoding.equals("gzip", ignoreCase = true) -> GZIP
                else -> throw IOException("Unsupported content encoding: $encoding")
            }
        }
    }
}

/**
 * Range 续传的资格上下文：只有 200 OK + accept-ranges: bytes + identity 编码 + 已知长度，
 * 且携带强 ETag 或 Last-Modified 的响应才具备续传资格。
 * 宽松模式（文件有 sha1 兜底校验）：不要求校验头，续传请求不携带 If-Range，
 * 206 应答只看字节区间是否自洽——CDN 副本间校验头不一致不再阻断续传，
 * 内容正确性由落盘后的 sha1 校验最终保证。
 */
class ResumeContext private constructor(
    private val url: URL,
    private val contentLength: Long,
    private val strongETag: String?,
    private val lastModified: String?,
    private val lenient: Boolean
) {
    /** 未压缩口径的已收字节，与 Content-Range 的起点语义对齐 */
    var countUncompressed = 0L
        private set

    fun addBytes(count: Long) {
        countUncompressed += count
    }

    /** 宽松模式返回 null（不发送 If-Range）：副本间校验头不一致不应把可续传的 206 变成 200 */
    fun ifRange(): String? = if (lenient) null else (strongETag ?: lastModified!!)

    /** 206 响应是否与既有分段匹配：校验长度、验证器（宽松模式跳过）与 Content-Range 的逐字段一致性 */
    fun canResume(code: Int, response: ResponseInfo): Boolean {
        if (code != HttpURLConnection.HTTP_PARTIAL) return false
        if (ContentEncoding.fromHeaders(response) != ContentEncoding.IDENTITY) return false

        val bodyLength = response.headerAsLong("content-length")
        if (contentLength != bodyLength + countUncompressed) return false

        if (!lenient) {
            if (strongETag != null) {
                if (strongETag != response.header("etag")) return false
            } else {
                if (url != response.url) return false
                if (lastModified != response.header("last-modified").orEmpty()) return false
            }
        }

        val match = CONTENT_RANGE_PATTERN.find(response.header("content-range").orEmpty())
            ?: return false
        val (start, end, total) = match.destructured
        val startValue = start.toLongOrNull() ?: return false
        val endValue = end.toLongOrNull() ?: return false
        val totalValue = total.toLongOrNull() ?: return false

        if (startValue != countUncompressed || endValue < startValue || totalValue != contentLength) {
            return false
        }
        return endValue - startValue + 1 == bodyLength
    }

    fun hasPartialContent(): Boolean = countUncompressed in 1 until contentLength

    companion object {
        private val CONTENT_RANGE_PATTERN = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+)""")

        fun of(response: ResponseInfo, lenient: Boolean = false): ResumeContext? {
            if (response.code != HttpURLConnection.HTTP_OK) return null
            if (!response.header("accept-ranges").orEmpty().equals("bytes", ignoreCase = true)) return null
            if (ContentEncoding.fromHeaders(response) != ContentEncoding.IDENTITY) return null

            val contentLength = response.headerAsLong("content-length")
            if (contentLength < 0) return null

            val eTag = response.header("etag")
            val strongETag = eTag?.takeIf { it.isNotBlank() && !it.startsWith("W/", ignoreCase = true) }
            val lastModified = response.header("last-modified").orEmpty()
            //宽松模式由最终 sha1 兜底内容正确性，不要求校验头
            if (!lenient && strongETag == null && lastModified.isBlank()) return null

            return ResumeContext(response.url, contentLength, strongETag, lastModified, lenient)
        }
    }
}

/** 单个候选源重试耗尽后的失败包装 */
class DownloadException(
    val url: String,
    cause: Throwable
) : IOException("Unable to download $url, ${cause.message}", cause)

/** 下载内容的校验和与声明不符 */
class ChecksumMismatchException(
    val algorithm: String,
    val expected: String,
    val actual: String
) : IOException("Checksum mismatch ($algorithm): expected=$expected, actual=$actual")

/**
 * [Modified from HMCL FetchTask](https://github.com/HMCL-dev/HMCL/blob/59bcc7fe/HMCLCore/src/main/java/org/jackhuang/hmcl/task/FetchTask.java)
 *
 * 候选源顺序下载的核心实现：单源内至多重试 [DEFAULT_RETRY] 次（间隔 200ms），
 * 手动跟随重定向（上限 20 跳），Range 断点续传（默认强校验；sha1 已知时放宽为
 * 字节区间自洽、不发 If-Range，由落盘后的哈希校验兜底），连接与读取超时 10s；
 * 4xx 视为该源无货（不重试、立即换下一候选），写盘损坏从头重试且不消耗重试次数。
 * 提供 [SpeedGuard] 时，存在下一候选的源速率长期不划算会被主动放弃并切换
 * （不消耗重试次数，已下载部分按既有换源行为作废重下）；
 * 对最后一个候选源，判慢改为放弃本次尝试并重连换路——消耗重试次数，
 * 至多 2 次慢速重连后不再干预，保底让文件下完。
 * 失败重试中被丢弃的字节会从统计中回滚，[Fetcher.downloadFile] 的 onBytes 回调因此可能收到负增量。
 */
object Fetcher {
    const val DEFAULT_RETRY = 5

    private const val TIMEOUT_MILLIS = 10_000
    private const val MAX_REDIRECTS = 20
    private const val RETRY_BACKOFF_MILLIS = 200L
    private const val BUFFER_SIZE = 32 * 1024

    /** 最后一个候选源判慢后的慢速重连上限：用尽后该候选不再监控，放任下完 */
    private const val MAX_SLOW_RECONNECTS = 2

    /** 源不可达的标记有效期 */
    private const val UNREACHABLE_TTL_MILLIS = 300_000L

    /** 记录连不通的源，避免每个文件都先吃一次连接超时 */
    private val unreachableSources = ConcurrentHashMap<String, Long>()

    /**
     * 按候选源顺序下载文件；全部候选耗尽后抛 [AllSourcesFailedException]，
     * message 内含每个源，因果链保留最后一次失败。
     *
     * @param speedGuard 慢速源判定参数；null 时不做速率监控。
     * 存在下一候选的源判慢即切换，最后一源判慢则受限重连（至多 2 次）
     * @param onBytes 落盘字节的带符号增量回调（未压缩口径）：失败重试丢弃的字节以负增量回滚，
     * 全部增量的代数和等于最终落盘大小
     */
    suspend fun downloadFile(
        urls: List<String>,
        targetFile: File,
        sha1: String? = null,
        retry: Int = DEFAULT_RETRY,
        speedGuard: SpeedGuard? = null,
        onBytes: (Long) -> Unit = {}
    ) {
        require(urls.isNotEmpty()) { "At least one URL is required" }
        require(retry > 0) { "Retry count must be greater than 0" }

        val failures = mutableListOf<DownloadException>()
        //已知连不通的源排到最后，避免每个文件都先等一次连接超时
        val candidates = urls.sortedBy { if (isUnreachable(it)) 1 else 0 }
        for ((index, candidate) in candidates.withIndex()) {
            val url = try {
                URL(candidate)
            } catch (e: Exception) {
                failures += DownloadException(candidate, IOException("Invalid URL", e))
                continue
            }
            try {
                downloadCandidate(
                    url = url,
                    targetFile = targetFile,
                    sha1 = sha1,
                    retry = retry,
                    speedGuard = speedGuard,
                    hasNextCandidate = index < candidates.lastIndex,
                    onBytes = onBytes
                )
                unreachableSources.remove(originOf(candidate))
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: DownloadException) {
                Logger.warning(TAG, "Candidate source failed: $candidate", e)
                if (e.isUnreachable()) markUnreachable(candidate)
                failures += e
            }
        }

        val last = failures.removeAt(failures.lastIndex)
        failures.forEach { last.addSuppressed(it) }
        val detail = urls.joinToString(separator = "\n") { "- $it" }
        throw AllSourcesFailedException("All ${urls.size} candidate source(s) failed:\n$detail", last)
    }

    private fun originOf(url: String): String = try {
        val parsed = URL(url)
        "${parsed.protocol}://${parsed.host}:${parsed.port}"
    } catch (e: Exception) {
        url
    }

    private fun isUnreachable(url: String): Boolean {
        val origin = originOf(url)
        val markedAt = unreachableSources[origin] ?: return false
        if (System.currentTimeMillis() - markedAt > UNREACHABLE_TTL_MILLIS) {
            unreachableSources.remove(origin)
            return false
        }
        return true
    }

    private fun markUnreachable(url: String) {
        unreachableSources[originOf(url)] = System.currentTimeMillis()
    }

    /** 连接层失败（连不上、域名解析不了），重试同一源没有意义 */
    private fun Throwable.isUnreachable(): Boolean {
        var current: Throwable? = this
        while (current != null) {
            when (current) {
                is ConnectException, is UnknownHostException, is NoRouteToHostException -> return true
                is SocketTimeoutException -> if (current.message?.contains("connect", ignoreCase = true) == true) return true
            }
            current = current.cause?.takeIf { it !== current }
        }
        return false
    }

    /** 单个候选源的跨尝试状态：落盘上下文与续传资格在重试间延续 */
    private class CandidateState(
        private val onBytes: (Long) -> Unit
    ) {
        var sink: FileSink? = null
        var resume: ResumeContext? = null

        /** 当前 sink 存续期间已上报统计的字节数 */
        private var countedBytes = 0L

        /** 落盘字节增量上报，正负均可（负数为回滚） */
        fun reportBytes(delta: Long) {
            countedBytes += delta
            onBytes(delta)
        }

        /** 丢弃落盘上下文：关闭并删除临时文件，并回滚该 sink 已计入统计的字节 */
        fun discardSink() {
            val current = sink
            if (current != null) {
                runCatching { current.close() }
                sink = null
            }
            if (countedBytes != 0L) {
                onBytes(-countedBytes)
                countedBytes = 0L
            }
        }

        /** 下载成功提交：已计入的字节随目标文件落地，此后不再回滚 */
        fun commitSink() {
            sink = null
            resume = null
            countedBytes = 0L
        }
    }

    private enum class AttemptResult { DONE, RESTART_FREE }

    private suspend fun downloadCandidate(
        url: URL,
        targetFile: File,
        sha1: String?,
        retry: Int,
        speedGuard: SpeedGuard?,
        hasNextCandidate: Boolean,
        onBytes: (Long) -> Unit
    ) {
        val state = CandidateState(onBytes)
        val exceptions = mutableListOf<Exception>()
        var retryLimit = retry
        var retryTime = 0
        //最后一源的慢速重连计数：判慢后放弃当次尝试重连换路，用尽额度即关闭监控
        var slowReconnects = 0
        try {
            while (retryTime < retryLimit) {
                currentCoroutineContext().ensureActive()
                Logger.info(TAG, "Download started: $url")
                val attempt = retryTime
                retryTime++
                //有备用源时监控始终武装；最后一源在慢速重连额度用尽后关闭监控
                val allowSlowAbort = hasNextCandidate || slowReconnects < MAX_SLOW_RECONNECTS

                try {
                    val result = runInterruptible(Dispatchers.IO) {
                        attempt(url, targetFile, sha1, state, speedGuard, allowSlowAbort)
                    }
                    if (result == AttemptResult.DONE) return
                    //续传失效或 416：从头重来且不消耗重试次数
                    retryLimit++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SlowSourceException) {
                    if (hasNextCandidate) {
                        //该源速率长期不划算：立即放弃本候选（不消耗重试次数），切换下一候选源
                        throw DownloadException(url.toString(), e)
                    }
                    //最后一源无处可切：放弃当次尝试并重连换路（消耗重试次数，与超时同权）；
                    //同候选重试可走 Range 续传，已下载部分不丢
                    Logger.warning(TAG, "Download failed: $url", e)
                    slowReconnects++
                    exceptions += e
                    if (attempt < retryLimit - 1) delay(RETRY_BACKOFF_MILLIS.milliseconds)
                } catch (e: HttpResultException) {
                    Logger.warning(TAG, "Download failed: $url", e)
                    if (e.code in 400..499) throw DownloadException(url.toString(), e)
                    exceptions += e
                    if (attempt < retryLimit - 1) delay(RETRY_BACKOFF_MILLIS.milliseconds)
                } catch (e: Exception) {
                    Logger.warning(TAG, "Download failed: $url", e)
                    //连不上就不在这个源上继续重试，直接换源
                    if (e.isUnreachable()) throw DownloadException(url.toString(), e)
                    exceptions += e
                    if (attempt < retryLimit - 1) delay(RETRY_BACKOFF_MILLIS.milliseconds)
                }
            }
        } finally {
            state.discardSink()
        }

        val last = exceptions.lastOrNull() ?: IOException("No exceptions")
        exceptions.dropLast(1).forEach { last.addSuppressed(it) }
        throw DownloadException(url.toString(), last)
    }

    /** 一次完整尝试：手动跟随重定向、处理续传握手、流式落盘并提交。阻塞执行，取消依赖线程中断 */
    private fun attempt(
        url: URL,
        targetFile: File,
        sha1: String?,
        state: CandidateState,
        speedGuard: SpeedGuard?,
        allowSlowAbort: Boolean
    ): AttemptResult {
        var redirects: MutableList<URL>? = null

        val headers = linkedMapOf("accept-encoding" to "gzip")
        val resumeRequested = state.resume?.hasPartialContent() == true
        if (resumeRequested) {
            val resume = state.resume!!
            headers["range"] = "bytes=${resume.countUncompressed}-"
            //宽松模式为 null：不携带 If-Range，避免副本校验头不一致毁掉可续传的响应
            resume.ifRange()?.let { headers["if-range"] = it }
        }

        var currentUri = url
        var connection: HttpURLConnection?
        var response: ResponseInfo?

        while (true) {
            val conn = openConnection(currentUri)
            var keep = false
            try {
                headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
                val code = conn.responseCode
                response = ResponseInfo.of(code, conn.url, conn)

                if (code in 300..308 && code != HttpURLConnection.HTTP_NOT_MODIFIED && code != 306) {
                    val seen = redirects ?: mutableListOf<URL>().also { redirects = it }
                    if (seen.size >= MAX_REDIRECTS) throw IOException("Too much redirects")

                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) throw IOException("Redirected to an empty location")

                    val target = currentUri.toURI().resolve(location).toURL()
                    seen.add(target)
                    if (!isHttpUri(target)) throw IOException("Redirected to non-HTTP URL: $target")
                    currentUri = target
                } else {
                    keep = true
                    connection = conn
                    break
                }
            } finally {
                if (!keep) disconnectQuietly(conn)
            }
        }

        val code = response.code

        if (resumeRequested && code == 416 /* HTTP_RANGE_NOT_SATISFIABLE */) {
            //已有分段不再可用：丢弃续传上下文，从头下载
            state.resume = null
            state.discardSink()
            return AttemptResult.RESTART_FREE
        }
        if (code / 100 == 4) throw HttpResultException(code, "HTTP $code: $url")
        if (code / 100 != 2) throw HttpResultException(code, "HTTP $code: $url")

        val contentLength = response.headerAsLong("content-length")
        val contentEncoding = ContentEncoding.fromHeaders(response)

        if (state.sink == null) {
            state.sink = FileSink(targetFile, sha1)
            state.resume = ResumeContext.of(response, lenient = sha1 != null)
        } else if (resumeRequested) {
            if (state.resume!!.canResume(code, response)) {
                Logger.info(TAG, "Resuming $url from ${state.resume!!.countUncompressed}")
            } else {
                //服务器没能按段续传：丢弃已有内容，从头开始
                state.resume = null
                state.discardSink()
                return AttemptResult.RESTART_FREE
            }
        } else {
            state.discardSink()
            state.sink = FileSink(targetFile, sha1)
            state.resume = ResumeContext.of(response, lenient = sha1 != null)
        }

        var inputStream: InputStream? = null
        var bodyConsumed = false
        val monitor = SlowSourceMonitor.arm(
            speedGuard = speedGuard,
            allowSlowAbort = allowSlowAbort,
            contentEncoding = contentEncoding,
            contentLength = contentLength,
            resumedBytes = state.resume?.countUncompressed ?: 0L,
            fileName = targetFile.name,
            sourceLabel = url.host
        )
        try {
            inputStream = connection.inputStream
            transfer(state.sink!!, state.resume, inputStream, contentLength, contentEncoding, monitor, state::reportBytes)
            inputStream = null
            bodyConsumed = true
        } catch (e: Throwable) {
            if (state.sink?.broken == true) {
                //写盘失败（磁盘错误等）：整个上下文作废，重试从零开始
                state.resume = null
                state.discardSink()
            }
            throw e
        } finally {
            runCatching { inputStream?.close() }
            if (!bodyConsumed) disconnectQuietly(connection)
        }

        try {
            state.sink!!.finish()
        } catch (e: Throwable) {
            state.resume = null
            state.discardSink()
            throw e
        }
        state.commitSink()
        return AttemptResult.DONE
    }

    private fun transfer(
        sink: FileSink,
        resume: ResumeContext?,
        rawInput: InputStream,
        contentLength: Long,
        contentEncoding: ContentEncoding,
        monitor: SlowSourceMonitor?,
        onBytes: (Long) -> Unit
    ) {
        contentEncoding.wrap(rawInput).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            var written = 0L
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Cancelled")
                val len = input.read(buffer)
                if (len == -1) break
                sink.write(buffer, 0, len)
                resume?.addBytes(len.toLong())
                written += len
                onBytes(len.toLong())
                if (monitor != null && monitor.observe(written, contentLength - written)) {
                    throw SlowSourceException("Source too slow: ${monitor.verdict()}")
                }
            }
            if (Thread.currentThread().isInterrupted) throw InterruptedIOException("Cancelled")

            //gzip 响应的 content-length 是压缩口径，与落盘字节数不可比，截断由 GZIPInputStream 的尾部校验兜底
            if (contentEncoding == ContentEncoding.IDENTITY && contentLength >= 0 && written != contentLength) {
                throw IOException("Unexpected file size: $written, expected: $contentLength")
            }
        }
    }

    private fun openConnection(url: URL): HttpURLConnection {
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", URL_USER_AGENT)
        return connection
    }

    private fun isHttpUri(url: URL): Boolean =
        url.protocol.equals("http", ignoreCase = true) || url.protocol.equals("https", ignoreCase = true)

    private fun disconnectQuietly(connection: HttpURLConnection?) {
        if (connection == null) return
        runCatching { connection.errorStream?.close() }
        connection.disconnect()
    }
}
