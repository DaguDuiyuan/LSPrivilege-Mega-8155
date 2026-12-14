plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.ghostlock.plugin-package")
}

group = "com.ghostlock.firstparty"
version = "1.0.0"

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":plugin-devel:api"))
    implementation(project(":plugin-devel:ui-api"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("androidx.compose.material3:material3:1.5.0-beta02")
    ghostlockOperationProcessor(project(":plugin-devel:operation-ksp"))
}

ghostlockPluginPackage {
    sourceManifest.set(layout.projectDirectory.file("plugin-manifest.json"))
    operationModuleId.set("diagnose")
    targets {
        register("androidArm64") {
            platform.set("ANDROID")
            architecture.set("ARM64")
            minPlatform.set(31)
            operationOutputs.from(tasks.named("kspKotlin"))
            artifacts {
                register("diagnoseCode") {
                    moduleId.set("diagnose")
                    role.set("CODE")
                    from(tasks.named("jar"))
                }
            }
        }
    }
}
