pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

rootProject.name = "msa"

include(
    ":libs:common-domain",
    ":libs:common-web",
    ":libs:common-security",
    ":libs:common-infra",
    ":libs:common-event",
    ":libs:common-archunit-rules",
    ":infrastructure:discovery-server",
    ":infrastructure:gateway-service",
    ":services:user-service",
    ":services:auth-service",
    ":services:robot-device-service",
    ":services:mqtt-bridge-service",
    ":services:engagement-service",
    ":services:robot-collection-service",
    ":services:chat-media-service",
    ":services:home-service",
    ":services:notification-service",
    ":tests:e2e",
)
