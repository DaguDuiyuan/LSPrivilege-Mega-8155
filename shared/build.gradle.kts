plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlinx.rpc.plugin")
    id("kotlin-parcelize")
}

val pluginV2SchemaSource = rootProject.file(
    "tools/engineering/openspec/changes/plugin-sdk-v2-exact-design/schemas/plugin-package-v2.schema.json",
)

val generatePluginV2Schema = tasks.register<Copy>("generatePluginV2Schema") {
    from(pluginV2SchemaSource)
    into(layout.buildDirectory.dir("generated/plugin-v2-schema/commonMain/com/ghostlock/plugin/core/v2"))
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
        namespace = "com.ghostlock.shared"
        packaging {
            resources {
                excludes += "META-INF/DEPENDENCIES"
            }
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        androidResources {
            enable = true
        }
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
        commonMain {
            resources.srcDir(generatePluginV2Schema)
        }
        val jvmSharedMain = getByName("jvmSharedMain") {
            dependencies {
                api(project(":plugin-devel:api")) {
                    exclude(group = "net.java.dev.jna", module = "jna")
                }
                api(project(":plugin-devel:ui-api")) {
                    exclude(group = "net.java.dev.jna", module = "jna")
                }
                implementation("org.apache.logging.log4j:log4j-api:2.26.1")
                api("org.apache.logging.log4j:log4j-core:2.26.1")
                implementation("androidx.compose.runtime:runtime:1.12.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
                implementation("org.jetbrains.kotlinx:kotlinx-rpc-krpc-core:0.10.4")
                implementation("org.jetbrains.kotlinx:kotlinx-rpc-krpc-client:0.10.4")
                implementation("org.jetbrains.kotlinx:kotlinx-rpc-krpc-server:0.10.4")
                implementation("org.jetbrains.kotlinx:kotlinx-rpc-krpc-serialization-json:0.10.4")
                implementation(kotlin("reflect"))
            }
        }
        getByName("jvmTest") {
            dependencies {
                implementation(project(":tools:tests:testkit"))
                implementation(project(":tools:tests:host-fixture"))
                implementation(kotlin("test"))
                implementation("org.apache.logging.log4j:log4j-core:2.26.1")
                implementation("junit:junit:4.13.2")
            }
        }
        getByName("jvmMain") {
            dependencies {
                api("net.java.dev.jna:jna:5.19.1")
            }
        }
        getByName("androidHostTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation("junit:junit:4.13.2")
                implementation("org.robolectric:robolectric:4.17")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
                implementation("androidx.compose.ui:ui-test-junit4:1.12.1")
            }
        }
        getByName("androidDeviceTest") {
            dependencies {
                implementation("androidx.test:runner:1.7.0")
                implementation("androidx.test.ext:junit:1.3.0")
                implementation("androidx.compose.ui:ui-test-junit4:1.12.1")
                implementation("org.apache.logging.log4j:log4j-core:2.26.1")
            }
        }
        getByName("androidMain") {
            dependsOn(jvmSharedMain)
            dependencies {
                compileOnly("net.java.dev.jna:jna:5.19.1")
                implementation("androidx.activity:activity-compose:1.13.0")
                implementation("androidx.compose.foundation:foundation:1.12.1")
                implementation("androidx.compose.material3:material3:1.5.0-beta02")
                implementation("androidx.compose.material:material-icons-extended:1.7.8")
                implementation("androidx.compose.ui:ui-tooling-preview:1.12.1")
                implementation("org.luaj:luaj-jse:3.0.1")
                implementation("org.apache.commons:commons-compress:1.28.0")
                implementation("dev.rikka.shizuku:api:13.1.5")
                implementation("dev.rikka.shizuku:provider:13.1.5")
                implementation("androidx.core:core-splashscreen:1.2.0")
                implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
                implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
                implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
                implementation("androidx.navigationevent:navigationevent-compose:1.2.0")
                implementation("androidx.datastore:datastore:1.3.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
                implementation("org.tukaani:xz:1.12")
                implementation("org.commonmark:commonmark:0.32.0")
                implementation("org.commonmark:commonmark-ext-gfm-tables:0.32.0")
                implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.32.0")
                implementation("org.commonmark:commonmark-ext-autolink:0.32.0")
                implementation("org.commonmark:commonmark-ext-task-list-items:0.32.0")
                implementation("androidx.webkit:webkit:1.18.0")
                implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.2")
                implementation("me.zhanghai.android.appiconloader:appiconloader:1.5.0")
                implementation("com.materialkolor:material-kolor:5.0.1")
                implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.4")
                implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.4")
                implementation("top.yukonga.miuix.kmp:miuix-nav:0.9.4")
                implementation("top.yukonga.miuix.kmp:miuix-icons:0.9.4")
                implementation("top.yukonga.miuix.kmp:miuix-preference:0.9.4")
            }
        }
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.12.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.named<Test>("jvmTest") {
    systemProperty("ghostlock.plugin.v2.schema.source", pluginV2SchemaSource.absolutePath)
}

tasks.withType<Test>().configureEach {
    if (name == "testAndroidHostTest") {
        val builtinPluginAssets = project(":androidApp").layout.buildDirectory
            .dir("generated/builtinPlugins/assets")
        dependsOn(":androidApp:generateBuiltinPluginAssets")
        inputs.dir(builtinPluginAssets)
        systemProperty("ghostlock.builtinPluginAssets", builtinPluginAssets.get().asFile.absolutePath)
        jvmArgs(
            "--add-opens=java.base/java.lang=ALL-UNNAMED",
            "--add-opens=java.base/java.util=ALL-UNNAMED",
            "--add-opens=java.base/java.io=ALL-UNNAMED",
            "--add-opens=java.base/java.net=ALL-UNNAMED",
            "--add-opens=java.base/java.security=ALL-UNNAMED",
            "--add-opens=java.base/java.text=ALL-UNNAMED",
            "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
            "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
            "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
            "--add-opens=jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED",
        )
    }
}

evaluationDependsOn(":tools:tests:host-fixture")
val hostFixtureJar = project(":tools:tests:host-fixture").tasks.named<Jar>("jar")

tasks.named<Test>("jvmTest") {
    dependsOn(hostFixtureJar)
    systemProperty("ghostlock.host.fixture.jar", hostFixtureJar.get().archiveFile.get().asFile.absolutePath)
}

tasks.named("check") {
    dependsOn(tasks.named("compileAndroidMain"))
}
