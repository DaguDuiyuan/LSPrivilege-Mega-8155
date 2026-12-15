@file:Suppress("UnstableApiUsage")

import com.android.build.api.variant.HostTestBuilder
import groovy.json.JsonSlurper
import groovy.json.JsonOutput
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.internal.tasks.testing.filter.DefaultTestFilter
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.testing.Test
import org.gradle.process.ExecOperations
import javax.inject.Inject
import org.gradle.api.tasks.bundling.Jar

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("kotlin-parcelize")
}

// Keep this module's output under the repository-root build/ directory.
layout.buildDirectory.set(rootProject.layout.buildDirectory.dir("androidApp"))

val appName = "LSPrivilege"
val appVersionName = "2.0.12"

abstract class UnitTestXmlRuns : org.gradle.api.services.BuildService<org.gradle.api.services.BuildServiceParameters.None> {
    val started = ConcurrentHashMap<String, File>()
    val completed = ConcurrentHashMap<String, File>()
    val reported = ConcurrentHashMap<String, File>()
}

abstract class BuildHostFixtureAndroidAsset @Inject constructor(
    private val execOperations: ExecOperations,
) : org.gradle.api.DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val fixtureClasspath: ConfigurableFileCollection
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val fixtureJar: RegularFileProperty
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val builderScript: RegularFileProperty
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val d8Jar: RegularFileProperty
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val javaExecutable: RegularFileProperty
    @get:Input abstract val hostPlatform: org.gradle.api.provider.Property<String>
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val dexdumpExecutable: RegularFileProperty
    @get:OutputDirectory abstract val workDirectory: DirectoryProperty
    @get:OutputDirectory abstract val assetsDirectory: DirectoryProperty

    @TaskAction
    fun build() {
        val fixture = fixtureJar.get().asFile
        val arguments = mutableListOf(
            "python3", builderScript.get().asFile.absolutePath,
            "--d8-java", javaExecutable.get().asFile.absolutePath,
            "--d8-jar", d8Jar.get().asFile.absolutePath,
            "--dexdump", dexdumpExecutable.get().asFile.absolutePath,
            "--platform", hostPlatform.get(),
            "--fixture", fixture.absolutePath,
            "--output", workDirectory.file("fixture-dex.jar").get().asFile.absolutePath,
            "--assets", assetsDirectory.get().asFile.absolutePath,
        )
        fixtureClasspath.files.filter { it.canonicalFile != fixture.canonicalFile }
            .sortedBy(File::getAbsolutePath)
            .forEach { arguments += listOf("--classpath", it.absolutePath) }
        execOperations.exec { commandLine(arguments) }.assertNormalExitValue()
    }
}

abstract class StageBundledPluginArchives : org.gradle.api.DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE)
    abstract val archives: ConfigurableFileCollection
    @get:OutputDirectory abstract val assetsDirectory: DirectoryProperty

    @TaskAction
    fun stage() {
        val output = assetsDirectory.get().asFile
        output.deleteRecursively()
        val archiveDirectory = output.resolve("lsprivilege-plugins/archives")
        check(archiveDirectory.mkdirs() || archiveDirectory.isDirectory)
        val paths = archives.files.sortedWith(compareBy<File>({ it.name }, { it.absolutePath }))
            .mapIndexed { index, source ->
                check(source.isFile) { "bundled plugin archive is missing: ${source.absolutePath}" }
                val path = "lsprivilege-plugins/archives/${index.toString().padStart(4, '0')}.glplugin.zip"
                source.copyTo(output.resolve(path), overwrite = false)
                path
            }
        output.resolve("lsprivilege-plugins/index.json").writeText(JsonOutput.toJson(mapOf("archives" to paths)))
    }
}


abstract class HostFixtureGeneratedMetadataArguments : CommandLineArgumentProvider {
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val physical: RegularFileProperty
    @get:org.gradle.api.tasks.InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val inspection: RegularFileProperty

    override fun asArguments(): Iterable<String> = listOf(
        "-Dlsprivilege.fixture.manifest=${manifest.get().asFile.absolutePath}",
        "-Dlsprivilege.fixture.physical=${physical.get().asFile.absolutePath}",
        "-Dlsprivilege.fixture.inspection=${inspection.get().asFile.absolutePath}",
    )
}

val unitTestXmlRuns = gradle.sharedServices.registerIfAbsent("unitTestXmlRuns", UnitTestXmlRuns::class) {}

/** Keeps producer freshness/full-scope proof here; Allure owns parsing, statistics and reports. */
abstract class UnitTestAllureReportTask : org.gradle.api.DefaultTask() {
    @get:org.gradle.api.tasks.Input
    abstract val producerPath: org.gradle.api.provider.Property<String>

    @get:org.gradle.api.tasks.InputFile
    abstract val reportBridge: org.gradle.api.file.RegularFileProperty

    @get:org.gradle.api.tasks.OutputDirectory
    abstract val reportDirectory: org.gradle.api.file.DirectoryProperty

    @get:org.gradle.api.services.ServiceReference("unitTestXmlRuns")
    abstract val runs: org.gradle.api.provider.Property<UnitTestXmlRuns>

    @get:javax.inject.Inject
    abstract val execOps: org.gradle.process.ExecOperations

    @org.gradle.api.tasks.TaskAction
    fun verifyResults() {
        reportDirectory.get().asFile.deleteRecursively()
        // The executing Test supplies its actual report location; no inferred success dependency.
        val root = runs.get().started[producerPath.get()] ?: error(
            "no current-run unit-test execution evidence for ${producerPath.get()}; old XML is not execution evidence",
        )
        val completed = runs.get().completed[producerPath.get()] == root.canonicalFile
        logger.lifecycle("UNIT_TEST_PRODUCER={} COMPLETED={}", producerPath.get(), completed)
        execOps.exec {
            commandLine(listOf("python3", reportBridge.get().asFile.absolutePath,
                "--scope", reportDirectory.get().asFile.name, "--output", reportDirectory.get().asFile.absolutePath,
                root.absolutePath) + (if (completed) emptyList() else listOf("--runner-failed")))
        }.assertNormalExitValue()
        runs.get().reported[producerPath.get()] = root.canonicalFile
    }
}

val gitVersionCode = runCatching {
    providers.exec {
        commandLine("git", "rev-list", "--count", "HEAD")
    }.standardOutput.asText.get().trim().toInt()
}.getOrElse {
    logger.warn("git rev-list failed (${it.message}); versionCode falls back to 1")
    1
}

val hostFixtureRuntimeClasspath = configurations.create("hostFixtureRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies.add(hostFixtureRuntimeClasspath.name, project(":tools:tests:host-fixture"))
evaluationDependsOn(":tools:tests:host-fixture")
val hostFixtureJarTask = project(":tools:tests:host-fixture").tasks.named<Jar>("jar")
val hostFixtureAndroidRoot = layout.buildDirectory.dir("generated/hostFixtureAndroid")
val generateHostFixtureAndroidAsset = tasks.register<BuildHostFixtureAndroidAsset>("generateHostFixtureAndroidAsset") {
    group = "build"
    description = "D8 the host fixture only and generate androidTest physical-carrier assets."
    val buildToolsVersion = providers.provider { android.buildToolsVersion }
    val buildTools = androidComponents.sdkComponents.sdkDirectory.zip(buildToolsVersion) { sdk, revision ->
        sdk.dir("build-tools/$revision")
    }
    val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
    val executableSuffix = if (isWindows) ".exe" else ""
    val javaExecutableName = if (isWindows) "java.exe" else "java"
    fixtureJar.set(hostFixtureJarTask.flatMap { it.archiveFile })
    fixtureClasspath.from(hostFixtureRuntimeClasspath)
    builderScript.set(rootProject.layout.projectDirectory.file("tools/tests/build_host_fixture_android_asset.py"))
    d8Jar.set(buildTools.map { it.file("lib/d8.jar") })
    javaExecutable.set(layout.file(providers.provider {
        File(System.getProperty("java.home"), "bin/$javaExecutableName")
    }))
    hostPlatform.set(if (isWindows) "windows" else if (System.getProperty("os.name").contains("Mac", ignoreCase = true)) "macos" else "linux")
    dexdumpExecutable.set(buildTools.map { it.file("dexdump$executableSuffix") })
    workDirectory.set(hostFixtureAndroidRoot.map { it.dir("work") })
    assetsDirectory.set(hostFixtureAndroidRoot.map { it.dir("assets") })
}

val hostFixtureGeneratedMetadataArguments = objects.newInstance<HostFixtureGeneratedMetadataArguments>().apply {
    manifest.set(hostFixtureAndroidRoot.map { it.file("assets/host-fixture-v2/manifest.json") })
    physical.set(hostFixtureAndroidRoot.map { it.file("assets/host-fixture-v2/physical.json") })
    inspection.set(hostFixtureAndroidRoot.map { it.file("assets/host-fixture-v2/inspection.json") })
}
tasks.withType<Test>().configureEach {
    if (name.matches(Regex("test[A-Z].*UnitTest"))) {
        dependsOn(generateHostFixtureAndroidAsset)
        jvmArgumentProviders.add(hostFixtureGeneratedMetadataArguments)
    }
}

tasks.register("verifyHostFixtureAndroidAsset") {
    group = "verification"
    description = "Verify the fixture-only dex jar and generated physical carrier assets."
    dependsOn(generateHostFixtureAndroidAsset)
    val root = hostFixtureAndroidRoot
    inputs.dir(root)
    doLast {
        val directory = root.get().asFile
        val codeRoot = directory.resolve("work/fixture-dex.jar")
        ZipFile(codeRoot).use { archive ->
            check(archive.entries().asSequence().map { it.name }.toSet() == setOf(
                "classes.dex",
                "META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json",
                "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json",
            )) { "fixture code root contains unexpected files" }
        }
        val assets = directory.resolve("assets/host-fixture-v2")
        check(assets.resolve("fixture-dex.jar").readBytes().contentEquals(codeRoot.readBytes()))
        listOf("manifest.json", "profile.json", "physical.json", "inspection.json")
            .forEach { check(assets.resolve(it).isFile) { "missing generated host fixture asset $it" } }
        val sha256 = { bytes: ByteArray ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }
        val manifestBytes = assets.resolve("manifest.json").readBytes()
        val codeDigest = sha256(codeRoot.readBytes())
        val manifestDigest = sha256(manifestBytes)
        val manifest = JsonSlurper().parse(assets.resolve("manifest.json")) as Map<*, *>
        val main = manifest["main"] as Map<*, *>
        check(main["codeRoots"] == listOf("fixture-dex.jar")) { "whole APK/test jar must not be used as code root" }
        check((main["i18n"] as List<*>).isEmpty()) { "fixture package must not require i18n" }
        val manifestFile = (manifest["files"] as List<*>).single() as Map<*, *>
        check(manifestFile["sha256"] == codeDigest)
        val physical = JsonSlurper().parse(assets.resolve("physical.json")) as Map<*, *>
        check(physical["locale"] == "en-CA")
        val modules = physical["modules"] as List<*>
        check(modules.single() == mapOf("pluginId" to "dev.lsprivilege.hostfixture", "moduleId" to "main"))
        val files = physical["files"] as List<*>
        check(files.size == 2)
        val manifestInput = files.map { it as Map<*, *> }.single { it["role"] == "MANIFEST" }
        val codeInput = files.map { it as Map<*, *> }.single { it["role"] == "CODE" }
        check(manifestInput["relativePath"] == "manifest.json")
        check(manifestInput["sha256"] == manifestDigest)
        check((manifestInput["size"] as Number).toLong() == manifestBytes.size.toLong())
        check(manifestInput["id"] == "dev.lsprivilege.hostfixture:1:manifest.json")
        check(codeInput["relativePath"] == "fixture-dex.jar")
        check(codeInput["sha256"] == codeDigest)
        check((codeInput["size"] as Number).toLong() == codeRoot.length())
        check(codeInput["id"] == "dev.lsprivilege.hostfixture:1:fixture-dex.jar")
        val configuration = (physical["configurations"] as List<*>).single() as Map<*, *>
        check(configuration["fileId"] == "configuration:0")
        check(configuration["payloadDigest"] == sha256(assets.resolve("profile.json").readBytes()))
        check((physical["artifacts"] as List<*>).isEmpty())
        val inspection = JsonSlurper().parse(assets.resolve("inspection.json")) as Map<*, *>
        check(inspection["codeSha256"] == codeDigest)
        check(inspection["manifestSha256"] == manifestDigest)
        check(inspection["operationResource"] == "META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json")
        check(inspection["operationDescriptorResource"] == "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json")
        check(inspection["classes"] is List<*>)
        val classes = inspection["classes"] as List<*>
        val fixtureGeneratedOperationClasses = setOf(
            "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationModule;",
            "Lorg/lsposed/lsprivilege/generated/LSPrivilegeGeneratedOperationRefs;",
        )
        check(classes.isNotEmpty() && classes.all {
            (it as String).startsWith("Ldev/lsprivilege/hostfixture/") ||
                it in fixtureGeneratedOperationClasses ||
                it == "Lcom/android/tools/r8/annotations/LambdaMethod;"
        }) { "fixture dex inspection contains non-fixture dependency classes" }
        check(assets.listFiles().orEmpty().map { it.name }.toSet() == setOf(
            "fixture-dex.jar", "manifest.json", "profile.json", "physical.json", "inspection.json",
        )) { "generated androidTest asset set differs from the fixture contract" }
    }
}

val buildInfoSrc = layout.buildDirectory.dir("generated/source/buildInfo")
val bundledPluginArchiveInputs = listOf(
    project(":bundled-plugins:diagnose").layout.buildDirectory.file("outputs/glplugin/androidArm64/diagnose.glplugin.zip"),
)
val bundledPluginArchiveTasks = listOf(":bundled-plugins:diagnose:packageAndroidArm64GlPlugin")
val bundledPluginAssets = layout.buildDirectory.dir("generated/assets/bundledPlugins")
val stageBundledPluginArchives = tasks.register<StageBundledPluginArchives>("stageBundledPluginArchives") {
    dependsOn(bundledPluginArchiveTasks)
    archives.from(bundledPluginArchiveInputs.map { it.get().asFile })
    assetsDirectory.set(bundledPluginAssets)
}

val generateBuildInfo = tasks.register("generateBuildInfo") {
    description = "generateBuildInfo"
    val outputDirectory = buildInfoSrc
    outputs.dir(outputDirectory)
    // Always rewrite so the debug UI shows the timestamp of the installed build.
    outputs.upToDateWhen { false }
    doLast {
        val directory = outputDirectory.get().asFile.resolve("org/lsposed/lsprivilege")
        directory.mkdirs()
        // CPP-BUILD-02: this task is the only writer of the directory, so any
        // other file is a stale duplicate that must not reach the Kotlin build.
        directory.listFiles()?.forEach { stale -> if (stale.isFile) stale.delete() }
        val timeMillis = System.currentTimeMillis()
        val label = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
            .format(Date(timeMillis))
        directory.resolve("BuildInfo.kt").writeText(
            buildString {
                appendLine("package org.lsposed.lsprivilege")
                appendLine()
                appendLine("/** Generated per build; shown only by debug builds. */")
                appendLine("object BuildInfo {")
                appendLine("    const val BUILD_TIME_EPOCH_MILLIS: Long = ${timeMillis}L")
                appendLine("    const val BUILD_TIME_LABEL: String = \"$label\"")
                appendLine("}")
            },
        )
    }
}

android {
    namespace = "org.lsposed.lsprivilege"
    ndkVersion = "30.0.16248370"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "org.lsposed.lsprivilege"
        minSdk = 31
        targetSdk = 37
        versionCode = gitVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        /* Direct-cleanup D1e: generated app BuildConfig is the single build-metadata authority. */
        buildConfigField("boolean", "IS_PR_BUILD", "false")
    }
    androidResources {
        localeFilters += listOf("en", "zh-rCN")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        /* Robolectric 4.17 needs these JDK module openings on Java 17+ test workers. */
        unitTests.all {
            it.jvmArgs(
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.net=ALL-UNNAMED",
                "--add-opens=java.base/java.security=ALL-UNNAMED",
                "--add-opens=java.base/java.text=ALL-UNNAMED",
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
            )
        }
    }
    sourceSets {
        named("main") {
            kotlin.directories.add(buildInfoSrc.get().asFile.absolutePath)
            /* A6-4 finishing script, copied from the repository source. */
        }
    }
    val properties = Properties()
    runCatching { properties.load(project.rootProject.file("local.properties").inputStream()) }
    val keystorePath = (properties.getProperty("KEYSTORE_PATH") ?: System.getenv("KEYSTORE_PATH"))?.trim()?.takeIf { it.isNotEmpty() }
    val keystorePwd = properties.getProperty("KEYSTORE_PASS") ?: System.getenv("KEYSTORE_PASS")
    val alias = properties.getProperty("KEY_ALIAS") ?: System.getenv("KEY_ALIAS")
    val pwd = properties.getProperty("KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
    val keystoreFile = keystorePath?.let(::file)?.takeIf { it.isFile && it.length() > 0L }
    if (keystoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = keystoreFile
                storePassword = keystorePwd
                keyAlias = alias
                keyPassword = pwd
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        release {
            optimization.enable = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystoreFile != null) "release" else "debug")
        }
        debug {
            signingConfig = signingConfigs.getByName(if (keystoreFile != null) "release" else "debug")
        }
    }
    buildFeatures {
        buildConfig = true
        aidl = true
        /* 2026-10-17：模块必须声明 Compose，Android Studio 才会把 @Preview 当预览渲染
         * （没有这一行，gutter 上的图标只会给出运行配置，预览面板不启动）。 */
        compose = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    // The native exploit runtime is deliberately shipped only for arm64.
    lint {
        disable += "ChromeOsAbiSupport"
    }
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
        }
        jniLibs {
            useLegacyPackaging = true
            excludes += "lib/*/libandroidx.graphics.path.so"
            excludes += setOf(
                "lib/armeabi/**",
                "lib/armeabi-v7a/**",
                "lib/mips/**",
                "lib/mips64/**",
                "lib/x86/**",
                "lib/x86_64/**",
            )
        }
        dex {
            useLegacyPackaging = true
        }
    }
    splits {
        abi {
            isEnable = true
            isUniversalApk = false
            reset()
            include("arm64-v8a")
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(stageBundledPluginArchives) { task -> task.assetsDirectory }
    }
    /** Enables the release host-test component required by the R6 debug/release parity gate. */
    beforeVariants(selector().withBuildType("release")) { variantBuilder ->
        variantBuilder.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
    onVariants(selector().withBuildType("release")) {
        it.packaging.resources.excludes
            .add("**")
    }
    onVariants { variant ->
        variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(
            generateHostFixtureAndroidAsset,
            BuildHostFixtureAndroidAsset::assetsDirectory,
        )
    }
}

listOf("Debug", "Release").forEach { variant ->
    val producerName = "test${variant}UnitTest"
    val producerIdentity = "$path:$producerName"
    val freshResultsRequired = objects.property<Boolean>().convention(false)
    val evidence = unitTestXmlRuns
    val allureOutput = rootProject.layout.buildDirectory.dir("reports/allure/android-${variant.lowercase()}")
    val report = tasks.register<UnitTestAllureReportTask>("report${variant}UnitTestAllure") {
        val producer = tasks.named<Test>(producerName)
        producerPath.set(producerIdentity)
        reportBridge.set(rootProject.layout.projectDirectory.file("tools/allure_report.py"))
        reportDirectory.set(allureOutput)
        onlyIf { freshResultsRequired.get() }
        outputs.upToDateWhen { false }
        dependsOn(providers.provider { if (freshResultsRequired.get()) listOf(":prepareAllure") else emptyList<String>() })
        mustRunAfter(producer)
    }
    tasks.withType<Test>().matching { it.name == producerName }.configureEach {
        // The existing verification entry reruns only its Test; direct Test retains caching.
        outputs.upToDateWhen { !freshResultsRequired.get() }
        // Finalizers run after a failed Test too; only the existing gate enables this report.
        finalizedBy(report)
        usesService(evidence)
        doFirst {
            evidence.get().completed.remove(path)
            evidence.get().started.remove(path)
            evidence.get().reported.remove(path)
            allureOutput.get().asFile.deleteRecursively()
            val test = this as Test
            if (freshResultsRequired.get()) {
                check(test.filter.includePatterns.isEmpty() && test.filter.excludePatterns.isEmpty() &&
                    // Gradle 9 exposes task-bound CLI filters only on this implementation.
                    (test.filter as DefaultTestFilter).commandLineIncludePatterns.isEmpty() &&
                    test.includes.isEmpty() && test.excludes.isEmpty()) {
                    "full-variant verification requires an unfiltered Test; use $path directly for selected tests"
                }
            }
            val directory = (this as Test).reports.junitXml.outputLocation.get().asFile
            directory.walkTopDown().filter { it.isFile && it.extension.equals("xml", ignoreCase = true) }
                .forEach { Files.delete(it.toPath()) }
            evidence.get().started[path] = directory.canonicalFile
        }
        doLast {
            evidence.get().completed[path] =
                (this as Test).reports.junitXml.outputLocation.get().asFile.canonicalFile
        }
    }
    tasks.register("verify${variant}UnitTestXml") {
        group = "verification"
        description = "Verifies current full $variant unit tests and creates the Allure human/agent report."
        val producer = tasks.named<Test>(producerName)
        freshResultsRequired.set(true)
        dependsOn(producer)
        // A success-dependency on the finalizer would cancel it when Test fails in Gradle 9.
        mustRunAfter(report)
        usesService(evidence)
        doLast {
            if (!evidence.get().reported.containsKey(producerIdentity)) {
                allureOutput.get().asFile.deleteRecursively()
                error("missing current-run Allure verification for $producerIdentity")
            }
        }
    }
}

base {
    archivesName.set("$appName-v$appVersionName($gitVersionCode)")
}

kotlin {
    jvmToolchain(21)
    /* LSPrivilege dual-skin UI uses these Material3 experimental APIs. */
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

// The app's instrumentation test exercises the real composite call while keeping its bridge
// out of shared Android production sources. Grant this test compilation friend access only to
// shared's Android main output so it can reach the internal execution entry and wire DTOs.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    if (name == "compileDebugAndroidTestKotlin") {
        val sharedAndroidCompileJar = project(":shared").tasks.named("bundleAndroidMainClassesToCompileJar")
        dependsOn(sharedAndroidCompileJar)
        compilerOptions.freeCompilerArgs.add(sharedAndroidCompileJar.map { task ->
            "-Xfriend-paths=${task.outputs.files.singleFile.absolutePath}"
        })
    }
}

// The exporter-agreement test compares against the freshly exported .bin set.
tasks.withType<Test>().configureEach {
    /* Forward the M3 one-off write-back switch to the forked test JVM. */
    providers.systemProperty("glk.m3.writeback").orNull?.let { systemProperty("glk.m3.writeback", it) }
}

tasks.named("preBuild") {
    dependsOn(generateBuildInfo)
}


dependencies {
    implementation(project(":shared"))
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-rpc-krpc-core:0.10.4")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation:1.12.1")
    /* Material3：新 UI 的默认套件（另一个是 miuix，见 app/ui/kit）；本仓无 BOM，版本显式写。
     * 1.5.0-alpha22 不是随手挑的：miuix 0.9.4 依赖的就是这一版，声明更低会被冲突解析顶上来，
     * 而"声明与实际不符"比版本标签难看更糟；miuix 升到稳定 material3 时这两行一起抬。 */
    implementation("androidx.compose.material3:material3:1.5.0-beta02")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    /* @Preview 的注解与预览渲染器（2026-10-17 用户要求加入 tooling.preview）：注解在 ui-tooling-preview，
     * 渲染器在 ui-tooling（只进 debug，不进 release APK）。 */
    implementation("androidx.compose.ui:ui-tooling-preview:1.12.1")
    debugImplementation("androidx.compose.ui:ui-tooling:1.12.1")
    implementation("org.luaj:luaj-jse:3.0.1")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    /* LSPrivilege Compose shell and renderer dependencies. */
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
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.robolectric:robolectric:4.17")
    /* Compose UI 测试（JVM/Robolectric）：版本与本仓 compose foundation 同源（1.12.1），
     * 无 BOM、无 version catalog ⇒ 必须显式版本。ui-test-manifest 未确认必需，暂不加。 */
    testImplementation("androidx.compose.ui:ui-test-junit4:1.12.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.12.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.12.1")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("org.apache.logging.log4j:log4j-core:2.26.1")
}
