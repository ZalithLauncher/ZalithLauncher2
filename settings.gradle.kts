pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version("1.0.0")
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ZalithLauncher"

val noteweaverRepo = java.util.Properties().apply {
    val file = rootDir.resolve("local.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}.getProperty("noteweaver.repo")
if (noteweaverRepo != null) {
    includeBuild(noteweaverRepo) {
        dependencySubstitution {
            substitute(module("com.movtery.noteweaver:core")).using(project(":core"))
            substitute(module("com.movtery.noteweaver:platform-android")).using(project(":platform-android"))
            substitute(module("com.movtery.noteweaver:provider-minecraft")).using(project(":provider-minecraft"))
        }
    }
    gradle.rootProject { extra["noteweaverEnabled"] = true }
}

include(":ZalithLauncher")
include(":LWJGL")
include(":LWJGL:patches")
project(":LWJGL:patches").projectDir = file("LWJGL/patches")
include(":LWJGL:lwjgl-3.3.3")
project(":LWJGL:lwjgl-3.3.3").projectDir = file("LWJGL/3.3.3")
include(":LWJGL:lwjgl-3.4.1")
project(":LWJGL:lwjgl-3.4.1").projectDir = file("LWJGL/3.4.1")
include(":LayerController")
include(":ColorPicker")
include(":CardGrid")
include(":Terracotta")
include(":InputMap")
include(":Guide")
include(":PetLib")
