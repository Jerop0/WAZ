pluginManagement {
    repositories {
        // NOTE: do NOT claim com.google.* here. KSP's plugin id is
        // com.google.devtools.ksp; if Google's Maven is allowed to serve that group,
        // the KSP plugin-marker lookup is diverted to dl.google.com (which does not
        // host it) and does not fall through to Maven Central in CI. Keeping only
        // com.android.* and androidx.* for Google lets KSP resolve from Central/Portal.
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "WaDhakkir"
include(":app")
