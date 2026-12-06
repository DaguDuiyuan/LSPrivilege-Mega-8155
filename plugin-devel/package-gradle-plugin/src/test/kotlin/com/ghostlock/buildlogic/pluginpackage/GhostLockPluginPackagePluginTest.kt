package com.ghostlock.buildlogic.pluginpackage

import com.fasterxml.jackson.databind.json.JsonMapper
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class GhostLockPluginPackagePluginTest {
    @TempDir lateinit var temporaryDirectory: Path

    @Test
    fun `clean provider graph builds target code and derives final manifest and hashes`() {
        val project = fixture("mixed", sourceManifest())
        val result = run(project, "packageAndroidArm64GlPlugin")

        assertEquals(TaskOutcome.SUCCESS, result.task(":produceCode")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":packageAndroidArm64GlPlugin")?.outcome)
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        val manifest = manifest(archive)
        assertEquals("ANDROID", manifest.path("target").path("platform").asText())
        assertEquals("ARM64", manifest.path("target").path("architecture").asText())
        assertEquals(31, manifest.path("target").path("minimumPlatformVersion").asInt())
        assertEquals("modules/main/code/main.jar", manifest.path("main").path("codeRoots").single().asText())
        assertTrue(manifest.path("main").path("resources").isEmpty)
        assertPayloadHashes(archive, manifest)
        assertFalse(Files.exists(project.resolve("packageDirectory")))
    }

    @Test
    fun `two targets package isolated outputs and runtime coordinates`() {
        val project = fixture("two-targets", sourceManifest(), targetBlock("androidArm64", "ANDROID", "ARM64", 31) +
            "; " + targetBlock("linuxX64", "DESKTOP_LINUX", "X86_64", null))
        val result = run(project, "packageAndroidArm64GlPlugin", "packageLinuxX64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":packageAndroidArm64GlPlugin")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":packageLinuxX64GlPlugin")?.outcome)
        val android = manifest(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip"))
        val linux = manifest(project.resolve("build/outputs/glplugin/linuxX64/fixture.glplugin.zip"))
        assertEquals("ANDROID", android.path("target").path("platform").asText())
        assertEquals("DESKTOP_LINUX", linux.path("target").path("platform").asText())
        assertEquals(android.path("files").single().path("path").asText(), linux.path("files").single().path("path").asText())
    }

    @Test
    fun `same coordinate content update changes file integrity and republishes one package`() {
        val project = fixture("same-coordinate-update", sourceManifest())
        run(project, "packageAndroidArm64GlPlugin")
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        val first = manifest(archive)
        val firstHash = first.path("files").single().path("sha256").asText()

        Files.writeString(project.resolve("source-code.txt"), "compiled-code-version-two")
        val updated = run(project, "packageAndroidArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, updated.task(":produceCode")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, updated.task(":packageAndroidArm64GlPlugin")?.outcome)
        val second = manifest(archive)
        assertEquals(first.path("plugin"), second.path("plugin"))
        assertEquals(first.path("target"), second.path("target"))
        assertNotEquals(firstHash, second.path("files").single().path("sha256").asText())
        assertFalse(second.has("semanticContentRoot"))
        assertFalse(second.has("exactPackageObject"))
    }

    @Test
    fun `prebuilt and data only provider artifacts need no prepared directory`() {
        val source = sourceManifest().replace("\"resources\":[]", "\"resources\":[{\"id\":\"profile\",\"mediaType\":\"application/json\"}]")
        val project = fixture("data-only", source, targetBlock("universal", "UNIVERSAL", "UNIVERSAL", null,
            "register(\"profileData\") { moduleId.set(\"main\"); role.set(\"DATA\"); resourceId.set(\"profile\"); from(tasks.named(\"produceData\")) }"))
        val result = run(project, "packageUniversalGlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":produceData")?.outcome)
        val archive = project.resolve("build/outputs/glplugin/universal/fixture.glplugin.zip")
        val manifest = manifest(archive)
        assertEquals("data/main/profile/profile.json", manifest.path("main").path("resources").single().path("path").asText())
        assertPayloadHashes(archive, manifest)
        assertFalse(Files.exists(project.resolve("packageDirectory")))
    }

    @Test
    fun `direct prebuilt regular file uses target staging and final archive`() {
        val source = sourceManifest().replace("\"resources\":[]", "\"resources\":[{\"id\":\"profile\",\"mediaType\":\"application/json\"}]")
        val binding = "register(\"prebuiltProfile\") { moduleId.set(\"main\"); role.set(\"DATA\"); resourceId.set(\"profile\"); from(layout.projectDirectory.file(\"prebuilt/profile.json\")) }"
        val project = fixture("direct-prebuilt", source, targetBlock("androidArm64", "ANDROID", "ARM64", 31, binding))
        Files.createDirectories(project.resolve("prebuilt"))
        Files.writeString(project.resolve("prebuilt/profile.json"), "prebuilt-profile-bytes")

        val result = run(project, "packageAndroidArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":packageAndroidArm64GlPlugin")?.outcome)
        assertEquals(null, result.task(":produceData")?.outcome)
        assertEquals(null, result.task(":produceCode")?.outcome)
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        val manifest = manifest(archive)
        assertEquals("data/main/profile/profile.json", manifest.path("main").path("resources").single().path("path").asText())
        ZipFile(archive.toFile()).use { zip ->
            assertEquals("prebuilt-profile-bytes", zip.getInputStream(zip.getEntry("data/main/profile/profile.json")).readBytes().decodeToString())
        }
        assertTrue(Files.isDirectory(project.resolve("build/intermediates/glplugin/androidArm64/staging")))
        assertPayloadHashes(archive, manifest)
    }

    @Test
    fun `native output facts are derived from current provider bytes and target`() {
        val project = fixture("native", sourceManifest(), targetBlock("nativeArm64", "ANDROID", "ARM64", 31,
            "register(\"privateNative\") { moduleId.set(\"main\"); role.set(\"NATIVE\"); logicalName.set(\"fixture_native\"); from(tasks.named(\"buildNativeFixture\")) }"))
        val result = run(project, "packageNativeArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":buildNativeFixture")?.outcome)
        val archive = project.resolve("build/outputs/glplugin/nativeArm64/fixture.glplugin.zip")
        val library = manifest(archive).path("main").path("nativeLibraries").single()
        assertEquals("fixture_native", library.path("logicalName").asText())
        assertEquals("ANDROID", library.path("platform").asText())
        assertEquals("ARM64", library.path("architecture").asText())
        assertEquals(64, library.path("elfClass").asInt())
        assertEquals(183, library.path("elfMachine").asInt())
        assertPayloadHashes(archive, manifest(archive))
    }

    @Test
    fun `failed producer blocks outgoing consumer after a successful package`() {
        val project = fixture("producer-failure", sourceManifest(), includeConsumer = true)
        run(project, ":consumer:consumeAndroidArm64")
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        assertTrue(Files.isRegularFile(archive))
        val readEvidence = project.resolve("consumer/build/read-evidence.txt")
        assertTrue(Files.isRegularFile(readEvidence))
        assertTrue(Files.readString(readEvidence).contains("modules/main/code/main.jar"))
        Files.deleteIfExists(readEvidence)
        Files.writeString(project.resolve("fail-producer"), "yes")
        val failure = runAndFail(project, ":consumer:consumeAndroidArm64")
        assertTrue(failure.output.contains("Task :produceCode FAILED"))
        assertTrue(failure.output.contains("produceCode"), failure.output)
        assertTrue(Files.isRegularFile(archive))
        assertFalse(Files.exists(readEvidence), failure.output)
    }

    @Test
    fun `operation facts flow from a selected provider output without changing source manifest`() {
        val source = sourceManifest().replace("\"services\":[]", "\"services\":[{\"interfaceClass\":\"fixture.Ops\",\"implementationClass\":\"fixture.OpsImpl\",\"scope\":\"RUN_SESSION\"}]")
        val operationBinding = "operationOutputs.from(tasks.named(\"produceOperations\"))"
        val project = fixture("operations", source, targetBlock("androidArm64", "ANDROID", "ARM64", 31, operationBinding))
        val result = run(project, "packageAndroidArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":produceOperations")?.outcome)
        assertTrue(manifest(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip"))
            .path("main").path("extensions").single().path("point").asText() == "ghostlock.operationSurface")
        assertFalse(Files.readString(project.resolve("manifest-source.json")).contains("ghostlock.operationSurface"))
    }

    @Test
    fun `clean Kotlin KSP and jar providers feed a target package`() {
        val project = kspFixture("real-ksp")
        val result = run(project, "packageAndroidArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":operationProcessor:jar")?.outcome, result.output)
        assertEquals(TaskOutcome.SUCCESS, result.task(":pluginApi:jar")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":kspKotlin")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":jar")?.outcome)
        val manifest = manifest(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip"))
        assertEquals("fixture.Ops", manifest.path("main").path("services").single().path("interfaceClass").asText())
        assertEquals("ghostlock.operationSurface", manifest.path("main").path("extensions").single().path("point").asText())
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        ZipFile(archive.toFile()).use { zip ->
            assertTrue(zip.getEntry("META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json") != null)
        }
        assertPayloadHashes(archive, manifest)
    }

    @Test
    fun `one target merges KSP fragments owned by multiple source modules`() {
        val project = kspFixture("multi-module-ksp", multiModule = true)
        val result = run(project, "packageAndroidArm64GlPlugin")
        assertEquals(TaskOutcome.SUCCESS, result.task(":kspKotlin")?.outcome, result.output)
        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        val manifest = manifest(archive)
        val main = manifest.path("main")
        val content = manifest.path("content").single()
        assertEquals("mainOps", main.path("extensions").single().path("id").asText())
        assertEquals("contentOps", content.path("extensions").single().path("id").asText())
        assertEquals("fixture.MainOps", main.path("services").single().path("interfaceClass").asText())
        assertEquals("fixture.ContentOps", content.path("services").single().path("interfaceClass").asText())
        ZipFile(archive.toFile()).use { zip ->
            assertTrue(zip.getEntry("META-INF/ghostlock/operation-descriptors/dev.fixture_main_mainOps.json") != null)
            assertTrue(zip.getEntry("META-INF/ghostlock/operation-descriptors/dev.fixture_content_contentOps.json") != null)
        }
        assertPayloadHashes(archive, manifest)
    }

    @Test
    fun `clean mixed providers resolve through outgoing consumer and read verified archive`() {
        val project = kspFixture("mixed-outgoing-consumer", completeConsumer = true)
        val result = run(project, ":consumer:consumeAndroidArm64")
        listOf(":operationProcessor:jar", ":pluginApi:jar", ":kspKotlin", ":jar", ":buildNativeFixture", ":produceResource", ":produceData")
            .forEach { task -> assertEquals(TaskOutcome.SUCCESS, result.task(task)?.outcome, result.output) }
        assertEquals(TaskOutcome.SUCCESS, result.task(":packageAndroidArm64GlPlugin")?.outcome)

        val archive = project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")
        val manifest = manifest(archive)
        assertEquals("fixture.Ops", manifest.path("main").path("services").single().path("interfaceClass").asText())
        assertEquals("fixture_private", manifest.path("main").path("nativeLibraries").single().path("logicalName").asText())
        assertEquals("resources/main/asset/asset.bin", manifest.path("main").path("resources").first().path("path").asText())
        assertEquals("data/main/profile/profile.json", manifest.path("main").path("resources").last().path("path").asText())
        ZipFile(archive.toFile()).use { zip ->
            assertEquals("resource-provider-bytes", zip.getInputStream(zip.getEntry("resources/main/asset/asset.bin")).readBytes().decodeToString())
            assertEquals("data-provider-bytes", zip.getInputStream(zip.getEntry("data/main/profile/profile.json")).readBytes().decodeToString())
            assertEquals(fakeArm64Elf().toList(), zip.getInputStream(zip.getEntry("native/fixture_private/libfixture.so")).readBytes().toList())
            assertTrue(zip.getInputStream(zip.getEntry("modules/main/code/fixture.jar")).readBytes().take(2) == listOf(0x50.toByte(), 0x4b.toByte()))
            assertTrue(zip.getEntry("META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json") != null)
        }
        val evidence = Files.readString(project.resolve("consumer/build/read-evidence.txt"))
        assertTrue(evidence.contains("resources/main/asset/asset.bin"))
        assertTrue(evidence.contains("data/main/profile/profile.json"))
        assertTrue(evidence.contains("native/fixture_private/libfixture.so"))
        assertPayloadHashes(archive, manifest)
    }

    @Test
    fun `source authoring manifest rejects target and physical fields`() {
        val project = fixture("source-leak", sourceManifest().replace("\"hostApi\"", "\"target\":{\"platform\":\"ANDROID\",\"architecture\":\"ARM64\"},\"hostApi\""))
        val failure = runAndFail(project, "packageAndroidArm64GlPlugin")
        assertTrue(failure.output.contains("source manifest"), failure.output)
        assertFalse(Files.exists(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")))
    }

    @Test
    fun `duplicate main and content module ids fail before publishing package`() {
        val duplicateModule = contentModule("main")
        val duplicate = sourceManifest().replace("\"content\":[]", "\"content\":[$duplicateModule]")
        val project = fixture("duplicate-main-content", duplicate)
        val failure = runAndFail(project, "packageAndroidArm64GlPlugin")
        assertTrue(failure.output.contains("globally unique"), failure.output)
        assertFalse(Files.exists(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")))
    }

    @Test
    fun `duplicate content module ids fail before publishing package`() {
        val duplicateContent = "[${contentModule("shared")},${contentModule("shared")}]"
        val duplicate = sourceManifest().replace("\"content\":[]", "\"content\":$duplicateContent")
        val project = fixture("duplicate-content-content", duplicate)
        val failure = runAndFail(project, "packageAndroidArm64GlPlugin")
        assertTrue(failure.output.contains("globally unique"), failure.output)
        assertFalse(Files.exists(project.resolve("build/outputs/glplugin/androidArm64/fixture.glplugin.zip")))
    }

    private fun fixture(
        name: String,
        source: String,
        target: String = targetBlock("androidArm64", "ANDROID", "ARM64", 31),
        includeConsumer: Boolean = false,
    ): Path {
        val project = temporaryDirectory.resolve(name)
        Files.createDirectories(project)
        val schema = Path.of(requireNotNull(System.getProperty("ghostlock.repository.root")))
            .resolve("tools/engineering/openspec/changes/plugin-sdk-v2-exact-design/schemas/plugin-package-v2.schema.json")
        Files.writeString(project.resolve("settings.gradle.kts"), "rootProject.name = \"fixture\"\n${if (includeConsumer) "include(\":consumer\")" else ""}")
        Files.writeString(project.resolve("manifest-source.json"), source)
        Files.writeString(project.resolve("source-code.txt"), "compiled-code")
        Files.writeString(project.resolve("fail-producer"), "")
        if (target.contains("role.set(\"NATIVE\")")) {
            Files.createDirectories(project.resolve("native"))
            Files.write(project.resolve("native/fake-elf.so"), fakeArm64Elf())
            Files.writeString(project.resolve("native/CMakeLists.txt"), """
                cmake_minimum_required(VERSION 3.20)
                project(provider_fixture NONE)
                add_custom_command(
                    OUTPUT "${'$'}{CMAKE_BINARY_DIR}/libfixture.so"
                    COMMAND "${'$'}{CMAKE_COMMAND}" -E copy "${'$'}{CMAKE_SOURCE_DIR}/fake-elf.so" "${'$'}{CMAKE_BINARY_DIR}/libfixture.so"
                    DEPENDS "${'$'}{CMAKE_SOURCE_DIR}/fake-elf.so"
                    VERBATIM
                )
                add_custom_target(native_fixture ALL DEPENDS "${'$'}{CMAKE_BINARY_DIR}/libfixture.so")
            """.trimIndent())
        }
        Files.writeString(project.resolve("build.gradle.kts"), buildScript(schema, target))
        if (includeConsumer) {
            Files.createDirectories(project.resolve("consumer"))
            Files.writeString(project.resolve("consumer/build.gradle.kts"), """
                plugins { base }
                val pluginArtifact = configurations.create("pluginArtifact") {
                    isCanBeResolved = true
                    isCanBeConsumed = false
                }
                dependencies.add(pluginArtifact.name, dependencies.project(mapOf("path" to ":", "configuration" to "glPluginElementsAndroidArm64")))
                tasks.register("consumeAndroidArm64") {
                    inputs.files(pluginArtifact)
                    doLast {
                        val archive = pluginArtifact.singleFile
                        java.util.zip.ZipFile(archive).use { zip ->
                            val manifest = zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().readText()
                            check(manifest.contains("modules/main/code/main.jar"))
                            val payload = zip.getInputStream(zip.getEntry("modules/main/code/main.jar")).readBytes()
                            check(payload.decodeToString() == "compiled-code")
                            layout.buildDirectory.file("read-evidence.txt").get().asFile.apply {
                                parentFile.mkdirs()
                                writeText("${'$'}{archive.name}:modules/main/code/main.jar:${'$'}{payload.size}")
                            }
                        }
                    }
                }
            """.trimIndent())
        }
        return project
    }

    private fun kspFixture(name: String, multiModule: Boolean = false, completeConsumer: Boolean = false): Path {
        val project = temporaryDirectory.resolve(name)
        val repo = Path.of(requireNotNull(System.getProperty("ghostlock.repository.root")))
        Files.createDirectories(project.resolve("operationProcessor"))
        Files.createDirectories(project.resolve("pluginApi"))
        Files.createDirectories(project.resolve("src/main/kotlin/fixture"))
        Files.writeString(project.resolve("settings.gradle.kts"), """
            pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
            dependencyResolutionManagement { repositories { mavenCentral() } }
            rootProject.name = "fixture"
            include(":operationProcessor", ":pluginApi"${if (completeConsumer) ", \":consumer\"" else ""})
        """.trimIndent())
        Files.writeString(project.resolve("operationProcessor/build.gradle.kts"), """
            plugins { id("org.jetbrains.kotlin.jvm") }
            dependencies { compileOnly("com.google.devtools.ksp:symbol-processing-api:2.3.14") }
            kotlin { jvmToolchain(21) }
            sourceSets.main {
                kotlin.srcDir("${repo.resolve("plugin-devel/operation-ksp/src/main/kotlin")}")
                resources.srcDir("${repo.resolve("plugin-devel/operation-ksp/src/main/resources")}")
            }
        """.trimIndent())
        Files.writeString(project.resolve("pluginApi/build.gradle.kts"), """
            buildscript {
                repositories { mavenCentral() }
                dependencies { classpath("org.jetbrains.kotlin:kotlin-serialization:2.4.20") }
            }
            plugins { id("org.jetbrains.kotlin.jvm") }
            apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
            dependencies {
                implementation("org.apache.logging.log4j:log4j-api:2.26.1")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.12.0")
            }
            sourceSets.main {
                kotlin.srcDir("${repo.resolve("plugin-devel/api/src/main/kotlin")}")
                java.srcDir("${repo.resolve("plugin-devel/api/src/main/java")}")
            }
        """.trimIndent())
        val manifestWithOperations = if (multiModule) {
            sourceManifest()
                .replace("\"services\":[]", "\"services\":[{\"interfaceClass\":\"fixture.MainOps\",\"implementationClass\":\"fixture.MainOpsImpl\",\"scope\":\"RUN_SESSION\"}]")
                .replace("\"content\":[]", "\"content\":[{\"id\":\"content\",\"loading\":\"REQUIRED\",\"dependencies\":[],\"extensionPoints\":[],\"extensions\":[],\"services\":[{\"interfaceClass\":\"fixture.ContentOps\",\"implementationClass\":\"fixture.ContentOpsImpl\",\"scope\":\"RUN_SESSION\"}],\"stateComponents\":[],\"resources\":[],\"i18n\":[]}]")
        } else {
            sourceManifest().replace(
                "\"services\":[]", "\"services\":[{\"interfaceClass\":\"fixture.Ops\",\"implementationClass\":\"fixture.OpsImpl\",\"scope\":\"RUN_SESSION\"}]",
            )
        }
        val manifestSource = if (completeConsumer) {
            manifestWithOperations.replace("\"resources\":[]", "\"resources\":[{\"id\":\"asset\",\"mediaType\":\"application/octet-stream\"},{\"id\":\"profile\",\"mediaType\":\"application/json\"}]")
        } else manifestWithOperations
        Files.writeString(project.resolve("manifest-source.json"), manifestSource)
        if (completeConsumer) {
            Files.createDirectories(project.resolve("native"))
            Files.write(project.resolve("native/fake-elf.so"), fakeArm64Elf())
            Files.writeString(project.resolve("native/CMakeLists.txt"), """
                cmake_minimum_required(VERSION 3.20)
                project(mixed_provider_fixture NONE)
                add_custom_command(
                    OUTPUT "${'$'}{CMAKE_BINARY_DIR}/libfixture.so"
                    COMMAND "${'$'}{CMAKE_COMMAND}" -E copy "${'$'}{CMAKE_SOURCE_DIR}/fake-elf.so" "${'$'}{CMAKE_BINARY_DIR}/libfixture.so"
                    DEPENDS "${'$'}{CMAKE_SOURCE_DIR}/fake-elf.so"
                    VERBATIM
                )
                add_custom_target(native_fixture ALL DEPENDS "${'$'}{CMAKE_BINARY_DIR}/libfixture.so")
            """.trimIndent())
        }
        if (!multiModule) {
            Files.writeString(project.resolve("src/main/kotlin/fixture/Ops.kt"), """
                package fixture
                import com.ghostlock.plugin.api.v2.*
                @GhostLockOperationSurface(localId = "ops", displayNameKey = "ops.title")
                interface Ops {
                    @GhostLockOperation(localId = "run", displayNameKey = "ops.run", domains = [ExecutionDomain.HOST])
                    suspend fun run(request: String): OperationOutcome<String>
                }
            """.trimIndent())
        }
        if (multiModule) {
            Files.writeString(project.resolve("src/main/kotlin/fixture/MainOps.kt"), """
                package fixture
                import com.ghostlock.plugin.api.v2.*
                @GhostLockOperationSurface(localId = "mainOps", displayNameKey = "main.ops.title")
                interface MainOps {
                    @GhostLockOperation(localId = "run", displayNameKey = "main.ops.run", domains = [ExecutionDomain.HOST])
                    suspend fun run(request: String): OperationOutcome<String>
                }
            """.trimIndent())
            Files.writeString(project.resolve("src/main/kotlin/fixture/ContentOps.kt"), """
                package fixture
                import com.ghostlock.plugin.api.v2.*
                @GhostLockOperationSurface(localId = "contentOps", displayNameKey = "content.ops.title")
                interface ContentOps {
                    @GhostLockOperation(localId = "run", displayNameKey = "content.ops.run", domains = [ExecutionDomain.HOST])
                    suspend fun run(request: String): OperationOutcome<String>
                }
            """.trimIndent())
        }
        val schema = repo.resolve("tools/engineering/openspec/changes/plugin-sdk-v2-exact-design/schemas/plugin-package-v2.schema.json")
        val mixedArtifactBindings = if (completeConsumer) """
            register("privateNative") {
                moduleId.set("main")
                role.set("NATIVE")
                logicalName.set("fixture_private")
                from(tasks.named("buildNativeFixture"))
            }
            register("resource") {
                moduleId.set("main")
                role.set("RESOURCE")
                resourceId.set("asset")
                from(tasks.named("produceResource"))
            }
            register("data") {
                moduleId.set("main")
                role.set("DATA")
                resourceId.set("profile")
                from(tasks.named("produceData"))
            }
        """.trimIndent() else ""
        Files.writeString(project.resolve("build.gradle.kts"), """
            plugins {
                id("com.ghostlock.plugin-package")
            }
            apply(plugin = "org.jetbrains.kotlin.jvm")
            dependencies.add("implementation", project(":pluginApi"))
            dependencies.add("implementation", "org.jetbrains.kotlinx:kotlinx-serialization-core:1.12.0")
            dependencies.add("ghostlockOperationProcessor", project(":operationProcessor"))
            val nativeBuildDirectory = layout.buildDirectory.dir("native-cmake")
            val configureNative = tasks.register("configureNative", Exec::class.java) {
                commandLine("cmake", "-S", file("native").absolutePath, "-B", nativeBuildDirectory.get().asFile.absolutePath)
                outputs.file(nativeBuildDirectory.map { it.file("CMakeCache.txt") })
            }
            val nativeOutput = nativeBuildDirectory.map { it.file("libfixture.so") }
            tasks.register("buildNativeFixture", Exec::class.java) {
                dependsOn(configureNative)
                commandLine("cmake", "--build", nativeBuildDirectory.get().asFile.absolutePath)
                outputs.file(nativeOutput)
            }
            val resourceOutput = layout.buildDirectory.file("producers/asset.bin")
            tasks.register("produceResource") {
                outputs.file(resourceOutput)
                doLast { resourceOutput.get().asFile.apply { parentFile.mkdirs(); writeBytes("resource-provider-bytes".toByteArray()) } }
            }
            val dataOutput = layout.buildDirectory.file("producers/profile.json")
            tasks.register("produceData") {
                outputs.file(dataOutput)
                doLast { dataOutput.get().asFile.apply { parentFile.mkdirs(); writeBytes("data-provider-bytes".toByteArray()) } }
            }
            ghostlockPluginPackage {
                sourceManifest.set(layout.projectDirectory.file("manifest-source.json"))
                schemaFile.set(file("$schema"))
                targets {
                    register("androidArm64") {
                        platform.set("ANDROID")
                        architecture.set("ARM64")
                        minPlatform.set(31)
                        operationOutputs.from(tasks.matching { it.name == "kspKotlin" })
                        artifacts {
                            register("mainCode") {
                                moduleId.set("main")
                                role.set("CODE")
                                from(tasks.named("jar"))
                            }
                            ${mixedArtifactBindings}
                            ${if (multiModule) "register(\"contentCode\") { moduleId.set(\"content\"); role.set(\"CODE\"); from(tasks.named(\"jar\")) }" else ""}
                        }
                    }
                }
            }
        """.trimIndent())
        if (completeConsumer) {
            Files.createDirectories(project.resolve("consumer"))
            Files.writeString(project.resolve("consumer/build.gradle.kts"), """
                plugins { base }
                val pluginArtifact = configurations.create("pluginArtifact") {
                    isCanBeResolved = true
                    isCanBeConsumed = false
                }
                dependencies.add(pluginArtifact.name, dependencies.project(mapOf("path" to ":", "configuration" to "glPluginElementsAndroidArm64")))
                tasks.register("consumeAndroidArm64") {
                    inputs.files(pluginArtifact)
                    doLast {
                        val archive = pluginArtifact.singleFile
                        java.util.zip.ZipFile(archive).use { zip ->
                            val manifest = zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().readText()
                            check(manifest.contains("fixture_private"))
                            check(manifest.contains("fixture.Ops"))
                            check(zip.getInputStream(zip.getEntry("modules/main/code/fixture.jar")).readBytes().take(2) == listOf(0x50.toByte(), 0x4b.toByte()))
                            check(zip.getInputStream(zip.getEntry("native/fixture_private/libfixture.so")).readBytes()[0] == 0x7f.toByte())
                            check(zip.getInputStream(zip.getEntry("resources/main/asset/asset.bin")).readBytes().decodeToString() == "resource-provider-bytes")
                            check(zip.getInputStream(zip.getEntry("data/main/profile/profile.json")).readBytes().decodeToString() == "data-provider-bytes")
                            check(zip.getEntry("META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json") != null)
                            layout.buildDirectory.file("read-evidence.txt").get().asFile.apply {
                                parentFile.mkdirs()
                                writeText("${'$'}{archive.name}:modules/main/code/fixture.jar:native/fixture_private/libfixture.so:resources/main/asset/asset.bin:data/main/profile/profile.json:META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json")
                            }
                        }
                    }
                }
            """.trimIndent())
        }
        return project
    }

    private fun buildScript(schema: Path, target: String): String = """
        plugins { id("com.ghostlock.plugin-package") }
        val codeOutput = layout.buildDirectory.file("producers/main.jar")
        val produceCode = tasks.register("produceCode") {
            inputs.file(layout.projectDirectory.file("fail-producer"))
            inputs.file(layout.projectDirectory.file("source-code.txt"))
            outputs.file(codeOutput)
            doLast { codeOutput.get().asFile.apply { parentFile.mkdirs(); writeText(layout.projectDirectory.file("source-code.txt").asFile.readText()) } }
            doLast { if (file("fail-producer").readText() == "yes") throw GradleException("deliberate producer failure") }
        }
        val dataOutput = layout.buildDirectory.file("producers/profile.json")
        val produceData = tasks.register("produceData") {
            outputs.file(dataOutput)
            doLast { dataOutput.get().asFile.apply { parentFile.mkdirs(); writeText("{}") } }
        }
        val nativeBuildDirectory = layout.buildDirectory.dir("native-cmake")
        val configureNative = tasks.register("configureNative", Exec::class.java) {
            commandLine("cmake", "-S", file("native").absolutePath, "-B", nativeBuildDirectory.get().asFile.absolutePath)
            outputs.file(nativeBuildDirectory.map { it.file("CMakeCache.txt") })
        }
        val nativeOutput = nativeBuildDirectory.map { it.file("libfixture.so") }
        tasks.register("buildNativeFixture", Exec::class.java) {
            dependsOn(configureNative)
            commandLine("cmake", "--build", nativeBuildDirectory.get().asFile.absolutePath)
            outputs.file(nativeOutput)
        }
        val operationsDirectory = layout.buildDirectory.dir("producers")
        val fragmentOutput = operationsDirectory.map { it.file("META-INF/ghostlock/operations/dev.fixture_main_ops.json") }
        val descriptorOutput = operationsDirectory.map { it.file("META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json") }
        val produceOperations = tasks.register("produceOperations") {
            outputs.dir(operationsDirectory)
            doLast {
                fragmentOutput.get().asFile.apply { parentFile.mkdirs(); writeText("{\"moduleId\":\"main\",\"point\":\"ghostlock.operationSurface\",\"id\":\"ops\",\"properties\":{\"surfaceId\":{\"pluginId\":\"dev.fixture\",\"localId\":\"ops\"},\"serviceInterface\":\"fixture.Ops\",\"dispatcherClass\":\"fixture.OpsDispatcher\",\"requestEncoderClass\":\"fixture.OpsRequestEncoder\",\"descriptorResource\":\"META-INF/ghostlock/operation-descriptors/dev.fixture_main_ops.json\"}}") }
                descriptorOutput.get().asFile.apply { parentFile.mkdirs(); writeText("{\"id\":{\"pluginId\":\"dev.fixture\",\"localId\":\"ops\"},\"displayNameKey\":\"ops.title\",\"serviceInterface\":\"fixture.Ops\",\"operations\":[]}") }
            }
        }
        ghostlockPluginPackage {
            sourceManifest.set(layout.projectDirectory.file("manifest-source.json"))
            schemaFile.set(file("${schema.toString().replace("\\", "\\\\")}"))
            targets { $target }
        }
    """.trimIndent()

    private fun targetBlock(name: String, platform: String, architecture: String, min: Int?, body: String? = null): String =
        "register(\"$name\") { platform.set(\"$platform\"); architecture.set(\"$architecture\"); " +
            (min?.let { "minPlatform.set($it); " } ?: "") +
            "${if (body?.startsWith("operationOutputs.") == true) "$body; " else ""}artifacts { ${if (body?.startsWith("operationOutputs.") == true) "" else body ?: "register(\"classes\") { moduleId.set(\"main\"); role.set(\"CODE\"); from(tasks.named(\"produceCode\")) }"} } }"

    private fun sourceManifest(): String = """{"format":{"major":2,"minor":0},"plugin":{"id":"dev.fixture","versionCode":1,"versionName":"Fixture"},"hostApi":{"major":2,"minMinor":0},"main":{"id":"main","loading":"REQUIRED","dependencies":[],"extensionPoints":[],"extensions":[],"services":[],"stateComponents":[],"resources":[],"i18n":[]},"content":[]}"""

    private fun contentModule(id: String): String =
        """{"id":"$id","loading":"REQUIRED","dependencies":[],"extensionPoints":[],"extensions":[],"services":[],"stateComponents":[],"resources":[],"i18n":[]}"""

    private fun fakeArm64Elf(): ByteArray = ByteArray(20).apply {
        this[0] = 0x7f.toByte(); this[1] = 'E'.code.toByte(); this[2] = 'L'.code.toByte(); this[3] = 'F'.code.toByte()
        this[4] = 2; this[5] = 1; this[18] = 183.toByte()
    }

    private fun manifest(archive: Path) = ZipFile(archive.toFile()).use { zip ->
        JsonMapper.builder().build().readTree(zip.getInputStream(zip.getEntry("manifest.json")))
    }

    private fun assertPayloadHashes(archive: Path, manifest: com.fasterxml.jackson.databind.JsonNode) {
        ZipFile(archive.toFile()).use { zip ->
            val declarations = manifest.path("files").toList()
            val declaredPaths = declarations.map { it.path("path").asText() }
            val payloadEntries = zip.entries().asSequence().map { it.name }.filter { it != "manifest.json" }.toList()
            assertEquals(declaredPaths.size, declaredPaths.toSet().size, "manifest files[] contains duplicate paths")
            assertEquals(declaredPaths.toSet(), payloadEntries.toSet(), "ZIP payload entry set must equal manifest files[] path set")
            assertEquals(payloadEntries.size, payloadEntries.toSet().size, "ZIP contains duplicate payload entries")
            declarations.forEach { declaration ->
                val entry = zip.getEntry(declaration.path("path").asText())
                assertTrue(entry != null)
                val bytes = zip.getInputStream(entry).readBytes()
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                assertEquals(declaration.path("sha256").asText(), hash)
            }
        }
    }

    private fun run(project: Path, vararg tasks: String) = GradleRunner.create()
        .withProjectDir(project.toFile()).withPluginClasspath()
        .withArguments(tasks.toList() + "--stacktrace")
        .build()

    private fun runAndFail(project: Path, vararg tasks: String) = GradleRunner.create()
        .withProjectDir(project.toFile()).withPluginClasspath()
        .withArguments(tasks.toList() + "--stacktrace")
        .buildAndFail()
}
