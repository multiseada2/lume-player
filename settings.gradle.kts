pluginManagement {
    repositories {
        maven(url = uri("local-maven"))
        google()
        maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
        maven(url = "https://repo1.maven.org/maven2/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(url = uri("local-maven"))
        google()
        maven(url = "https://maven-central.storage-download.googleapis.com/maven2/")
        maven(url = "https://repo1.maven.org/maven2/")
    }
}

rootProject.name = "Lume"
include(":app")
include(":benchmark")
