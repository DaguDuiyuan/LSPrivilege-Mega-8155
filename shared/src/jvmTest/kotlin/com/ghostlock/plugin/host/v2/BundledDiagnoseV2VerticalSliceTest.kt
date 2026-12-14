package com.ghostlock.plugin.host.v2

import com.ghostlock.app.data.plugin.DiagnoseAttackBindingStore
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.OperationOutcome
import com.ghostlock.plugin.api.v2.PluginApi
import com.ghostlock.plugin.api.v2.PluginMessages
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import com.ghostlock.plugin.core.v2.TargetModel
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.apache.logging.log4j.LogManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledDiagnoseV2VerticalSliceTest {
    @Test
    fun productPackageCommitsPlanFreezesRefRunsRootReturnsReportAndKeepsBindingAcrossRestart() = runBlocking {
        val repository = generateSequence(Path.of(System.getProperty("user.dir"))) { it.parent }
            .first { Files.isDirectory(it.resolve("bundled-plugins/diagnose")) }
        val archive = repository.resolve("bundled-plugins/diagnose/build/outputs/glplugin/androidArm64/diagnose.glplugin.zip")
        assertTrue("real Diagnose product package must be built before this test", Files.isRegularFile(archive))
        val root = Files.createTempDirectory("diagnose-v2-product-")
        val manager = PluginManager(
            root,
            HostCompatibility(PlatformModel.ANDROID, ArchitectureModel.ARM64, 35, PluginApi.MAJOR, PluginApi.MINOR),
        )
        val installed = manager.installBundled(listOf(archive)).single()
        val bindingStore = DiagnoseAttackBindingStore(root.resolve("bindings/default.binding"))
        val initialBinding = bindingStore.initializeIfAbsent(installed.identity)
        val environment = PluginRuntimeEnvironment(
            object : PluginMessages {
                override val locale = MutableStateFlow("en-US")
                override fun message(key: String, arguments: Map<String, com.ghostlock.plugin.api.v2.PluginValue>) = key
            },
            LogManager::getLogger,
        )

        val first = openProductRuntime(manager, root, environment, initialBinding)
        val handle = first.attacks.open(initialBinding.attackId)
        handle.prepareProvider("com.ghostlock.firstparty.diagnose.planProviders")
        val request = handle.session.getQ()
        val frozenRef = request.javaClass.getMethod("getPlan").invoke(request)
        assertEquals(1L, frozenRef.javaClass.getMethod("getRevision").invoke(frozenRef))
        assertEquals("com.ghostlock.firstparty.diagnose.plan", frozenRef.javaClass.getMethod("getTypeId").invoke(frozenRef))
        handle.execute()
        val outcome = handle.outcome as? OperationOutcome.Completed<*>
        assertNotNull(outcome)
        val report = requireNotNull(outcome?.value)
        assertEquals("Diagnose", report.javaClass.getMethod("getLabel").invoke(report))
        val checks = report.javaClass.getMethod("getChecks").invoke(report) as List<*>
        assertTrue(checks.any { row -> row?.javaClass?.getMethod("getId")?.invoke(row) == "plan" })
        first.close()

        val restartedBinding = bindingStore.initializeIfAbsent(installed.identity)
        assertEquals(initialBinding, restartedBinding)
        val restarted = openProductRuntime(manager, root, environment, restartedBinding)
        assertEquals(initialBinding.installation, restarted.attacks.entries().single().root.plugin.toPackageIdentity())
        assertEquals(initialBinding.attackId, restarted.attacks.entries().single().id)
        restarted.close()
    }

    private fun openProductRuntime(
        manager: PluginManager,
        root: Path,
        environment: PluginRuntimeEnvironment,
        binding: DiagnoseAttackBindingStore.Binding,
    ): DiagnoseV2FixtureRuntime {
        val build = manager.buildRuntime(
            JvmModuleClassLoaderFactory(),
            environment,
        )
        val runtime = requireNotNull(build.runtime) { build.minimalHostReason ?: "product package did not activate" }
        var dataRuntime: PluginDataRuntime? = null
        try {
            dataRuntime = runtime.openDataRuntime(object : PluginDataIo {
                override suspend fun openImport(request: PluginDataImportRequest) = null
                override suspend fun openExport(request: PluginDataExportRequest) = null
            })
            val coordinator = runtime.runCoordinator(dataRuntime, root.resolve("runs"))
            val plan = OperationBindingPlan(domainEnabledInstallations = setOf(binding.installation))
            val attacks = runtime.openAttackHost(
                dataRuntime,
                coordinator,
                "default-app-uid",
                ExecutionDomain.APP_UID,
                plan,
            )
            val entry = attacks.entries().single()
            assertEquals(binding.attackId, entry.id)
            assertEquals(binding.moduleId, entry.root.moduleId)
            assertEquals(binding.pointId, entry.root.extensionPointId)
            manager.markReady(runtime.pluginSet)
            return DiagnoseV2FixtureRuntime(runtime, dataRuntime, attacks)
        } catch (failure: Throwable) {
            runCatching { dataRuntime?.close() }.onFailure(failure::addSuppressed)
            runtime.close()
            throw failure
        }
    }

    private data class DiagnoseV2FixtureRuntime(
        val runtime: PluginRuntimeSet,
        val dataRuntime: PluginDataRuntime,
        val attacks: AttackRuntimeHost,
    ) : AutoCloseable {
        override fun close() {
            attacks.close()
            dataRuntime.close()
            runtime.close()
        }
    }
}
