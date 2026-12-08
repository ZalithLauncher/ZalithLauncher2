import com.android.build.api.variant.FilterConfiguration.FilterType.ABI
import com.android.build.api.variant.impl.VariantOutputImpl
import com.android.build.gradle.tasks.MergeSourceSetFolders
import groovy.json.JsonOutput
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.*

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    id("com.google.devtools.ksp")
    id("kotlinx-serialization")
    id("kotlin-parcelize")
    id("com.movtery.buildkeys")
}

val zalithPackageName = "com.movtery.zalithlauncher"
// HyperOS lifts its per-app CPU frequency caps only for packages on its benchmark list
val benchmarkPackageName = "com.futuremark.dmandroid.application"
val isBenchmarkVariant = project.findProperty("benchmark_variant")?.toString() == "true"
val launcherAPPName = project.findProperty("launcher_app_name") as? String ?: error("The \"launcher_app_name\" property is not set in gradle.properties.")
val launcherName = project.findProperty("launcher_name") as? String ?: error("The \"launcher_name\" property is not set in gradle.properties.")
val launcherShortName = project.findProperty("launcher_short_name") as? String ?: error("The \"launcher_short_name\" property is not set in gradle.properties.")
val launcherUrl = project.findProperty("url_home") as? String ?: error("The \"url_home\" property is not set in gradle.properties.")

val launcherVersionCode = (project.findProperty("launcher_version_code") as? String)?.toIntOrNull() ?: error("The \"launcher_version_code\" property is not set as an integer in gradle.properties.")
val launcherVersionName = project.findProperty("launcher_version_name") as? String ?: error("The \"launcher_version_name\" property is not set in gradle.properties.")

val defaultOAuthClientID = project.findProperty("oauth_client_id") as? String
val defaultStorePassword = project.findProperty("default_store_password") as? String ?: error("The \"default_store_password\" property is not set in gradle.properties.")
val defaultKeyPassword = project.findProperty("default_key_password") as? String ?: error("The \"default_key_password\" property is not set in gradle.properties.")
val defaultCurseForgeApiKey = project.findProperty("curseforge_api_key") as? String

val projectArch: String = System.getProperty("arch", "all")

fun getKeyFromLocal(envKey: String, fileName: String? = null, default: String? = null): String {
    val key = System.getenv(envKey)
    return key ?: fileName?.let {
        val file = File(rootDir, fileName)
        if (file.canRead() && file.isFile) file.readText() else null
    } ?: default ?: run {
        logger.warn("BUILD: $envKey not set; related features may throw exceptions.")
        ""
    }
}

fun File.sha1Hex(): String {
    val digest = MessageDigest.getInstance("SHA-1")
    inputStream().use { stream ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

fun File.sha256Hex(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { stream ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

fun writeAssetManifest(assetsDir: File, componentPath: String) {
    val componentDir = File(assetsDir, componentPath)
    require(componentDir.isDirectory) { "Missing component assets: $componentDir" }
    val files = componentDir.walkTopDown()
        .filter { it.isFile }
        .map { it.relativeTo(componentDir) }
        .filter { it.invariantSeparatorsPath != "version" && it.invariantSeparatorsPath != "manifest.json" }
        .sortedBy { it.invariantSeparatorsPath }
        .map { relativePath ->
            val path = relativePath.invariantSeparatorsPath
            val file = File(componentDir, path)
            linkedMapOf(
                "path" to path,
                "size" to file.length(),
                "sha1" to file.sha1Hex()
            )
        }
        .toList()
    require(files.isNotEmpty()) { "Component assets are empty: $componentDir" }

    val manifest = linkedMapOf(
        "formatVersion" to 1,
        "component" to componentPath,
        "algorithm" to "SHA-1",
        "files" to files
    )
    File(componentDir, "manifest.json").writeText(
        JsonOutput.prettyPrint(JsonOutput.toJson(manifest)) + "\n"
    )
}

fun writeComponentAssetManifests(assetsDir: File) {
    val componentPaths = mutableListOf(
        "components/auth_libs",
        "components/caciocavallo",
        "components/caciocavallo17",
        "components/launcher",
        "runtimes/jna"
    )
    val lwjglRoot = File(assetsDir, "app_runtime/lwjgl")
    require(lwjglRoot.isDirectory) { "Missing LWJGL assets: $lwjglRoot" }
    lwjglRoot.listFiles()
        ?.filter { it.isDirectory }
        ?.sortedBy { it.name }
        ?.forEach { componentPaths += "app_runtime/lwjgl/${it.name}" }
    componentPaths.forEach {
        writeAssetManifest(assetsDir, it)
    }
}


val legalDocsRepo = project.findProperty("legal_docs_repo") as? String ?: "ZalithLauncher/legal-docs"
val legalDocsRef = (project.findProperty("legal_docs_ref") as? String)?.takeIf { it.isNotBlank() }
val legalDocsToken = System.getenv("LEGAL_DOCS_TOKEN")?.takeIf { it.isNotBlank() }
val legalDocsLocalDir = (project.findProperty("legal_docs_local_dir") as? String)?.takeIf { it.isNotBlank() }
val legalDocsManifest = file("legal-docs.sha256")

fun downloadLegalDoc(url: URL, target: File, token: String) {
    val connection = url.openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 15000
    connection.readTimeout = 30000
    connection.setRequestProperty("Authorization", "Bearer $token")
    connection.setRequestProperty("User-Agent", "ZalithLauncher2-legal-docs-fetch")
    if (connection.responseCode !in 200..299) {
        throw GradleException("Legal doc download failed (HTTP ${connection.responseCode}): $url")
    }
    connection.inputStream.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    }
}

val fetchLegalDocs by tasks.registering {
    group = "build"
    description = "Injects the proprietary legal documents into the APK assets."
    doLast {
        // localDir 相对路径以仓库根目录解析
        val localRoot = legalDocsLocalDir?.let { dir -> File(dir).takeIf(File::isAbsolute) ?: rootProject.file(dir) }
        val ref = legalDocsRef
        val token = legalDocsToken
        val outputDir = layout.buildDirectory.dir("legalAssets/legal").get().asFile

        // 远端来源需要同时具备固定 commit 与密钥；两者缺一则按无协议构建处理
        if (localRoot == null && (ref == null || token == null)) {
            outputDir.deleteRecursively()
            logger.warn("BUILD: legal docs source not configured; APK will not bundle the legal documents.")
            return@doLast
        }

        require(legalDocsManifest.isFile) { "Missing legal docs manifest: $legalDocsManifest" }
        outputDir.deleteRecursively()

        legalDocsManifest.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val fields = line.split(Regex("\\s+"), limit = 2)
                val expectedSha256 = fields.getOrNull(0) ?: error("Invalid legal docs manifest line: $line")
                val path = fields.getOrNull(1) ?: error("Invalid legal docs manifest line: $line")

                val target = File(outputDir, path)
                target.parentFile.mkdirs()
                val localDoc = localRoot?.let { root -> File(root, path) }
                if (localDoc != null) {
                    require(localDoc.isFile) { "Legal doc not found in local dir: $localDoc" }
                    localDoc.copyTo(target, overwrite = true)
                } else {
                    // 走到此处必然处于远端下载路径，ref 与 token 已在入口判空
                    val remoteToken = token ?: throw GradleException("LEGAL_DOCS_TOKEN is required to fetch legal docs.")
                    val remoteRef = ref ?: throw GradleException("legal_docs_ref is required to fetch legal docs.")
                    downloadLegalDoc(
                        URL("https://raw.githubusercontent.com/$legalDocsRepo/$remoteRef/$path"),
                        target,
                        remoteToken
                    )
                }

                val actualSha256 = target.sha256Hex()
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    throw GradleException(
                        "Legal doc checksum mismatch: $path (expected $expectedSha256, actual $actualSha256)"
                    )
                }
            }
    }
}

tasks.named("preBuild") { dependsOn(fetchLegalDocs) }

androidComponents {
    onVariants { variant ->
        // 协议文件由 fetchLegalDocs 注入 build/legalAssets（fork/无密钥构建时该目录为空）
        variant.sources.assets?.addStaticSourceDirectory(
            layout.buildDirectory.dir("legalAssets").get().asFile.absolutePath
        )
    }
}

android {
    namespace = zalithPackageName
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    signingConfigs {
        create("releaseBuild") {
            storeFile = file("zalith_launcher.jks")
            storePassword = getKeyFromLocal("STORE_PASSWORD", ".store_password.txt")
            keyAlias = "movtery_zalith"
            keyPassword = getKeyFromLocal("KEY_PASSWORD", ".key_password.txt")
        }
        create("debugBuild") {
            storeFile = file("zalith_launcher_debug.jks")
            storePassword = defaultStorePassword
            keyAlias = "movtery_zalith_debug"
            keyPassword = defaultKeyPassword
        }
    }

    defaultConfig {
        if (isBenchmarkVariant) {
            applicationId = benchmarkPackageName
        } else {
            applicationId = zalithPackageName
            applicationIdSuffix = ".v2"
        }
        minSdk = 26
        targetSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = launcherVersionCode
        versionName = launcherVersionName
        manifestPlaceholders["launcher_name"] = if (isBenchmarkVariant) "$launcherAPPName Benchmark" else launcherAPPName
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("releaseBuild")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            if (!isBenchmarkVariant) applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debugBuild")
        }
    }

    lint {
        checkReleaseBuilds = false
    }

    splits {
        val arch = projectArch.takeIf { it != "all" } ?: return@splits
        abi {
            isEnable = true
            reset()
            when (arch) {
                "arm" -> include("armeabi-v7a")
                "arm64" -> include("arm64-v8a")
                "x86" -> include("x86")
                "x86_64" -> include("x86_64")
            }
        }
    }

    ndkVersion = "25.2.9519653"

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/jni/Android.mk")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf("**/libbytehook.so")
        }
    }

    compileOptions {
        // sora-editor language-textmate
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            //让 android.util.Log 等框架方法在本地单测中返回默认值而非抛出异常
            isReturnDefaultValues = true
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            if (output is VariantOutputImpl) {
                val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
                afterEvaluate {
                    val task = tasks.named("merge${variantName}Assets").get() as MergeSourceSetFolders
                    task.inputs.property("lwjglArch", projectArch)
                    task.doLast {
                        val assetsDir = task.outputDir.get().asFile
                        val tag = "JREAssetsCleanup"
                        logger.lifecycle("[$tag] arch: $projectArch")
                        val jreList = listOf("jre-8", "jre-17", "jre-21", "jre-25")
                        jreList.forEach { jreVersion ->
                            val runtimeDir = File("$assetsDir/runtimes/$jreVersion")
                            logger.lifecycle("[$tag] runtimeDir: ${runtimeDir.absolutePath}")
                            runtimeDir.listFiles()?.forEach {
                                if (projectArch != "all" && it.name != "version" && !it.name.contains("universal") && it.name != "bin-$projectArch.tar.xz") {
                                    logger.lifecycle("[$tag] delete: $it : ${it.delete()}")
                                }
                            }
                        }

                        if (projectArch != "all") {
                            val abi = when (projectArch) {
                                "arm" -> "armeabi-v7a"
                                "arm64" -> "arm64-v8a"
                                "x86" -> "x86"
                                "x86_64" -> "x86_64"
                                else -> error("Unknown project architecture: $projectArch")
                            }
                            val lwjglVersions = file("libs").listFiles { f ->
                                f.name.matches(Regex("lwjgl-\\d+\\.\\d+\\.\\d+-natives-release\\.aar"))
                            }?.map {
                                Regex("lwjgl-(\\d+\\.\\d+\\.\\d+)-natives-release\\.aar").find(it.name)!!.groupValues[1]
                            } ?: emptyList()

                            lwjglVersions.forEach { version ->
                                val nativesDir =
                                    File(assetsDir, "app_runtime/lwjgl/$version/natives")
                                if (nativesDir.isDirectory) {
                                    nativesDir.listFiles()?.forEach { dir ->
                                        if (dir.isDirectory && dir.name != abi) {
                                            logger.lifecycle("Removing non-target-arch natives: $dir")
                                            dir.deleteRecursively()
                                        }
                                    }
                                }
                            }

                            File(assetsDir, "runtimes/jna").listFiles()?.forEach { versionDir ->
                                val nativesDir = File(versionDir, "natives")
                                if (nativesDir.isDirectory) {
                                    nativesDir.listFiles()?.forEach { dir ->
                                        if (dir.isDirectory && dir.name != abi) {
                                            logger.lifecycle("Removing non-target-arch JNA natives: $dir")
                                            dir.deleteRecursively()
                                        }
                                    }
                                }
                            }
                        }
                        writeComponentAssetManifests(assetsDir)
                    }
                }

                (output.getFilter(ABI)?.identifier ?: "all").let { abi ->
                    val versionPart = if (variant.buildType == "release") launcherVersionName else "Debug-$launcherVersionName"
                    val baseName = "$launcherName-$versionPart${if (isBenchmarkVariant) "-Benchmark" else ""}"
                    output.outputFileName = if (abi == "all") "$baseName.apk" else "$baseName-$abi.apk"
                }
            }
        }
    }
}


kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }
}

buildKeys {
    string("OAUTH_CLIENT_ID", getKeyFromLocal("OAUTH_CLIENT_ID", ".oauth_client_id.txt", defaultOAuthClientID), true)
    string("LAUNCHER_NAME", launcherAPPName, true)
    string("LAUNCHER_IDENTIFIER", launcherName, true)
    string("LAUNCHER_SHORT_NAME", launcherShortName, true)
    string("URL_HOME", launcherUrl, true)
    string("CURSEFORGE_API", getKeyFromLocal("CURSEFORGE_API_KEY", ".curseforge_api.txt", defaultCurseForgeApiKey), true)
    string("BUILD_ARCH", projectArch)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.nav3)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    debugImplementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.constraintlayout.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.webkit)
    implementation(libs.documentfile)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)
    implementation(libs.coil.network.ktor3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.material)
    implementation(libs.material.color.utilities)
    implementation(libs.materialKolor)
    implementation(libs.reorderable)
    implementation(libs.richtext.commonmark)
    implementation(libs.richtext.ui)
    implementation(libs.richtext.ui.material3)
    implementation(platform(libs.editor.bom))
    implementation(libs.editor)
    implementation(libs.editor.language.textmate)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    //Project
    implementation(project(":LayerController"))
    implementation(project(":ColorPicker"))
    implementation(project(":CardGrid"))
    implementation(project(":Terracotta"))
    implementation(project(":InputMap"))
    implementation(project(":Guide"))
    implementation(project(":PetLib"))
    //NoteWeaver
    implementation(libs.noteweaver.core)
    implementation(libs.noteweaver.android)
    implementation(libs.noteweaver.provider.minecraft)
    //Utils
    implementation(libs.bytehook)
    implementation(libs.gson)
    implementation(libs.jetbrains.annotations)
    implementation(libs.commons.io)
    implementation(libs.commons.codec)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.zip4j)
    implementation(libs.okio)
    implementation(libs.okhttp)
    implementation(libs.ktor.http)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.minidns.hla)
    implementation(libs.toml4j)
    implementation(libs.maven.artifact)
    implementation(libs.mmkv)
    implementation(libs.fishnet)
    implementation(libs.process.phoenix)
    implementation(libs.lunarcalendar)
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar", "*.aar"))))
    //Safe
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.sqlcipher.android)
    ksp(libs.androidx.room.compiler)
    //Support
    implementation(libs.proxy.client.android)
    //Hilt
    implementation(libs.dagger.hilt.android)
    ksp(libs.dagger.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    //Test
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver3)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
}
