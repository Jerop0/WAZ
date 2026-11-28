pluginManagement {
    repositories {
        // Plain repositories, no content filters. Google serves what only it hosts
        // (AGP + its com.google.testing.platform deps, com.android.*, androidx.*); the
        // KSP plugin marker (com.google.devtools.ksp) 404s on Google and falls through
        // to Maven Central / the Gradle Plugin Portal. Content filters on Google were
        // interfering with that fall-through in CI, so they are intentionally omitted.
        google()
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
