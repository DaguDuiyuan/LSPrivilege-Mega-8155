plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.lsposed.lsprivilege.plugin-package")
}

group = "org.lsposed.lsprivilege.firstparty"
version = "1.0.0"

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":plugin-devel:api"))
    compileOnly(project(":bundled-plugins:diagnose"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
}

lsprivilegePluginPackage {
    sourceManifest.set(layout.projectDirectory.file("plugin-manifest.json"))
    operationModuleId.set("diagnosePlanProvider")
    targets {
        register("androidArm64") {
            platform.set("ANDROID")
            architecture.set("ARM64")
            minPlatform.set(31)
            artifacts {
                register("planProviderCode") {
                    moduleId.set("diagnosePlanProvider")
                    role.set("CODE")
                    from(tasks.named("jar"))
                }
            }
        }
    }
}
