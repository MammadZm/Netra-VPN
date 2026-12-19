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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NetraVpn"

include(":app")
include(":core:common")
include(":core:designsystem")
include(":core:ui")
include(":core:security")
include(":core:datastore")
include(":core:network")
include(":domain")
include(":data")
include(":vpn:api")
include(":vpn:core")
include(":vpn:protocol-l2tp")
include(":vpn:protocol-ikev2")
include(":feature:splash")
include(":feature:dashboard")
include(":feature:servers")
include(":feature:protocols")
include(":feature:account")
include(":feature:settings")
include(":feature:diagnostics")
