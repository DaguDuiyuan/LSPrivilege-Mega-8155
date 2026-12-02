plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withJvm()
                withAndroidTarget()
            }
        }
    }

    android {
        namespace = "com.ghostlock.logging.runtime"
        compileSdk {
            version = release(37) {
                minorApiLevel = 2
            }
        }
        minSdk = 31
    }
    jvm()
    jvmToolchain(21)

    sourceSets {
        getByName("androidMain").dependsOn(getByName("jvmSharedMain"))
        getByName("jvmSharedMain").dependencies {
            implementation("org.apache.logging.log4j:log4j-api:2.26.1")
            implementation("org.apache.logging.log4j:log4j-core:2.26.1")
        }
        getByName("jvmTest").dependencies {
            implementation(kotlin("test"))
            implementation("junit:junit:4.13.2")
        }
    }
}
