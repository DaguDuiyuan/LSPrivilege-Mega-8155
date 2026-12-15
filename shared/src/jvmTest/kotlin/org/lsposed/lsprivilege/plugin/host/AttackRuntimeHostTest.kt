package org.lsposed.lsprivilege.plugin.host

import org.lsposed.lsprivilege.plugin.api.ArtifactWriter
import org.lsposed.lsprivilege.plugin.api.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.OperationValue
import org.lsposed.lsprivilege.plugin.api.PluginMessages
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AttackRuntimeHostTest {
    @Test
    fun genericAttackFromInstalledPluginUsesGeneratedOperationAndFrozenAttackRootSnapshot() = runBlocking {
        val root = createTempDirectory("generic-attack-runtime-host")
        val archive = packageArchive(root.resolve("fixture.glplugin.zip"))
        val manager = PluginManager(root, ANDROID_ARM64_HOST)
        val installed = manager.installExternal(archive)
        val build = manager.buildRuntime(
            JvmModuleClassLoaderFactory(),
            PluginRuntimeEnvironment(
                messages = object : PluginMessages {
                    override val locale = MutableStateFlow("en-CA")
                    override fun message(key: String, arguments: Map<String, org.lsposed.lsprivilege.plugin.api.PluginValue>) = key
                },
                loggerProvider = org.apache.logging.log4j.LogManager::getLogger,
            ),
        )
        val runtime = assertNotNull(build.runtime, build.minimalHostReason)
        val snapshots = mutableListOf<FrozenRunSnapshot>()
        val data = runtime.openDataRuntime(object : PluginDataIo {
            override suspend fun openImport(request: PluginDataImportRequest) = null
            override suspend fun openExport(request: PluginDataExportRequest): ArtifactWriter? = null
        })
        val coordinator = runtime.runCoordinator(data, root.resolve("runs"), PluginRunLauncher { snapshot ->
            snapshots += snapshot
            TestPluginRunHandle(
                PluginRunTerminal(
                    snapshot.runId,
                    OperationOutcome.Completed(
                        OperationValue.StringValue("fixture-result"),
                        ExternalEffectState.NONE,
                    ),
                    emptyList(),
                    null,
                ),
            ).also { snapshot.close() }
        })
        val identity = installed.identity
        val plugin = identity.toApiIdentity()
        val caller = org.lsposed.lsprivilege.plugin.api.ExactExtensionRef(
            plugin, "main", "lsprivilege.operationSurface", "attack",
        )
        val attackRef = org.lsposed.lsprivilege.plugin.api.ExactExtensionRef(
            plugin, "main", "lsprivilege.attack", "fixture-attack",
        )
        val uiRef = org.lsposed.lsprivilege.plugin.api.ExactExtensionRef(
            plugin, "main", "lsprivilege.attackUiProfile", "fixture-attack",
        )
        val bindings = OperationBindingPlan(
            selections = listOf(OperationBindingSelection(caller, "attack", caller)),
            domainEnabledInstallations = setOf(identity),
            extensionSelections = listOf(
                ExtensionBindingSelection(caller, "lsprivilege.attack", listOf(attackRef)),
                ExtensionBindingSelection(caller, "lsprivilege.attackUiProfile", listOf(uiRef)),
            ),
        )
        val host = runtime.openAttackHost(data, coordinator, "fixture-host", ExecutionDomain.APP_UID, bindings)
        try {
            val entry = host.entries().single()
            assertEquals(attackRef, entry.exactRef)
            val handle = host.open(entry.exactRef)
            assertEquals("dev.lsprivilege.hostfixture.HostFixtureAttackUiProfile", handle.profile.javaClass.name)
            assertEquals("fixture-attack", handle.profile.attackId)
            handle.execute()

            assertEquals(1, snapshots.size)
            val snapshot = snapshots.single()
            assertEquals(PluginRunKind.ATTACK_ROOT, snapshot.kind)
            assertEquals(caller, snapshot.caller)
            assertEquals("attack", snapshot.operation.contractId)
            assertTrue(snapshot.operation.dispatchKey.startsWith("op."))
            assertEquals(ExecutionDomain.APP_UID, snapshot.executionDomain)
            assertEquals(OperationValue.ObjectValue(mapOf("value" to OperationValue.StringValue("fixture-request"))), snapshot.request)
            assertEquals("en-CA", snapshot.locale)
            val outcome = assertIs<OperationOutcome.Completed<*>>(handle.outcome)
            assertEquals("fixture-result", outcome.value)
            val received = assertIs<OperationOutcome.Completed<*>>(
                handle.session.javaClass.getMethod("getReceived").invoke(handle.session),
            )
            assertEquals("fixture-result", received.value)

            host.close()
            handle.close()
            data.close()
            runtime.close()
            assertTrue(runCatching { handle.execute() }.isFailure)
        } finally {
            runCatching { host.close() }
            runCatching { data.close() }
            runCatching { runtime.close() }
        }
    }

    private fun packageArchive(path: Path): Path {
        val codeRoot = Path.of(requireNotNull(System.getProperty("lsprivilege.host.fixture.jar")))
        val codeBytes = Files.readAllBytes(codeRoot)
        val operationFragment = resourceText("META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json")
            .trim().replaceFirst("{\"moduleId\":\"main\",", "{")
        val descriptorPath = "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json"
        val descriptorBytes = resourceBytes(descriptorPath)
        val manifest = """
            {"format":2,"apiVersion":2,
             "plugin":{"groupId":"dev.lsprivilege.hostfixture","pluginId":"dev.lsprivilege.hostfixture","versionCode":1,"versionName":"Host fixture"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},
             "hostApi":{"major":2,"minMinor":0},
             "files":[{"path":"fixture.jar","usage":"code","sha256":"${sha256(codeBytes)}"},{"path":"$descriptorPath","usage":"module-registration","sha256":"${sha256(descriptorBytes)}"}],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":["fixture.jar"],
               "extensionPoints":[
                 {"id":"lsprivilege.attack","interfaceClass":"org.lsposed.lsprivilege.plugin.api.AttackDefinition","cardinality":"MANY"},
                 {"id":"lsprivilege.attackUiProfile","interfaceClass":"org.lsposed.lsprivilege.plugin.ui.AttackUiProfile","cardinality":"MANY"}],
               "extensions":[
                 {"point":"lsprivilege.attack","id":"fixture-attack","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureAttackDefinition","properties":{"operationContractId":"attack"}},
                 {"point":"lsprivilege.attackUiProfile","id":"fixture-attack","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureAttackUiProfile","properties":{}},
                 $operationFragment
               ],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json")); zip.write(manifest.encodeToByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("fixture.jar")); zip.write(codeBytes); zip.closeEntry()
            zip.putNextEntry(ZipEntry(descriptorPath)); zip.write(descriptorBytes); zip.closeEntry()
        }
        return path
    }

    private fun resourceText(name: String): String = resourceBytes(name).decodeToString()

    private fun resourceBytes(name: String): ByteArray =
        requireNotNull(Thread.currentThread().contextClassLoader.getResourceAsStream(name)) { "missing KSP resource $name" }
            .use { it.readBytes() }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}

private class TestPluginRunHandle(private val terminal: PluginRunTerminal) : PluginRunHandle {
    override suspend fun await(): PluginRunTerminal = terminal
    override fun requestStop() = Unit
    override fun close() = Unit
}
