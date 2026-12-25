pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google\\.android.*")
                includeGroup("com.google.testing.platform")
            }
        }
        // Avoid shared runner download quotas on large Robolectric runtime jars.
        if (System.getenv("TEMPSHOT_TEST_REPOSITORY") != null) {
            maven {
                url = uri("https://maven-central.storage-download.googleapis.com/maven2")
                content { includeGroup("org.robolectric") }
            }
        }
        mavenCentral()
    }
}
rootProject.name = "TempShot"
include(":app")
