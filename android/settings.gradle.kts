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
        google()
        mavenCentral()
        // GoreeCloud UI for Android comes straight from its GitHub release. Its checksum is pinned in
        // gradle/verification-metadata.xml, and nothing else may come from here.
        exclusiveContent {
            forRepository {
                ivy {
                    url = uri("https://github.com/GoreeCloud/gc-ui/releases/download")
                    patternLayout { artifact("v[revision]/[artifact]-[revision](-[classifier]).[ext]") }
                    metadataSources { gradleMetadata() }
                }
            }
            filter { includeModule("com.goreecloud.ui", "gc-ui-compose") }
        }
    }
}
rootProject.name = "GoreeCloudMemos"
include(":app")
