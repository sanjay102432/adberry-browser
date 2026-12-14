pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // A local mirror of the two large media-engine AARs keeps repeat builds
        // fast and works when Maven Central is slow. It is optional: when the
        // folder is absent, Gradle falls back to Google/Maven Central.
        val offline = file("../offline-maven")
        if (offline.isDirectory) {
            maven { url = uri(offline) }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "MiniTube"
include(":app")
