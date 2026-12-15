@file:Suppress("UnstableApiUsage")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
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
        maven {
            name = "kernelSymbolExtractorLocalStaging"
            url = uri("/Users/nickji/Documents/Program/Project/KernelSymbolExtractor/build/staging-deploy")
            content {
                includeModule("io.github.nickji2019", "kernel-symbol-extractor")
                includeModule("io.github.nickji2019", "kernel-symbol-extractor-android")
            }
        }
    }
}

rootProject.name = "LSPrivilege"
include(":app")
include(":profile-core")
