pluginManagement {
    repositories {
        // Plugin Portal first: avoids flaky "plugin not found" when Google/Maven
        // are queried for org.gradle.toolchains.* markers that only exist here.
        gradlePluginPortal()
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    // Auto-provision JVMs for jvmToolchain / gradle-daemon-jvm.properties when
    // the requested JDK is not already installed (CI usually has JDK 21 via setup-java).
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "Vincent"
include(":composeApp")

val gkToolsRoot = System.getenv("GK_TOOLS")
    ?: listOf("geoking-tools", "../geoking-tools", "../../geoking-tools")
        .map { rootDir.resolve(it) }
        .firstOrNull { it.resolve("android").isDirectory }
        ?.absolutePath
        ?: error("geoking-tools not found; clone sibling or set GK_TOOLS")

includeBuild("$gkToolsRoot/android") {
    dependencySubstitution {
        substitute(module("fr.geoking.tools:in-app-update"))
            .using(project(":in-app-update"))
    }
}
