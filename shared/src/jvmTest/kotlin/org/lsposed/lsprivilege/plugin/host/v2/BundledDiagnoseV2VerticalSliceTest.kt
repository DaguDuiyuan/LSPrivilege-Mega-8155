package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.PluginApi
import org.lsposed.lsprivilege.plugin.api.v2.PluginMessages
import org.lsposed.lsprivilege.plugin.core.v2.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.v2.PlatformModel
import org.lsposed.lsprivilege.plugin.core.v2.TargetModel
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
        val providerArchive = repository.resolve(
            "bundled-plugins/diagnose-plan-provider/build/outputs/glplugin/androidArm64/diagnose-plan-provider.glplugin.zip",
        )
        assertTrue("real Diagnose product package must be built before this test", Files.isRegularFile(archive))
        assertTrue("independent Diagnose Provider package must be built before this test", Files.isRegularFile(providerArchive))
        val root = Files.createTempDirectory("diagnose-v2-product-")
        val manager = PluginManager(
            root,
            HostCompatibility(PlatformModel.ANDROID, ArchitectureModel.ARM64, 35, PluginApi.MAJOR, PluginApi.MINOR),
        )
        manager.installExternal(archive)
        manager.installExternal(providerArchive)
        assertTrue(manager.selectionSnapshot().selections.values.all { it.source == PluginSelectionSource.EXTERNAL })
        assertEquals(2, manager.selectionSnapshot().selections.size)
        val environment = PluginRuntimeEnvironment(
            object : PluginMessages {
                override val locale = MutableStateFlow("en-US")
                override fun message(key: String, arguments: Map<String, org.lsposed.lsprivilege.plugin.api.v2.PluginValue>) = key
            },
            LogManager::getLogger,
        )

        val first = openProductRuntime(manager, root, environment)
        val activation = requireNotNull(first.activation)
        assertEquals(first.attacks.entries().single().exactRef, activation.attack)
        val handle = first.attacks.open(activation.attack)
        handle.prepareProvider("diagnose.planProviders")
        val request = handle.session.getQ()
        val frozenRef = request.javaClass.getMethod("getPlan").invoke(request)
        assertEquals(1L, frozenRef.javaClass.getMethod("getRevision").invoke(frozenRef))
        assertEquals("org.lsposed.lsprivilege.firstparty.diagnose.plan", frozenRef.javaClass.getMethod("getTypeId").invoke(frozenRef))
        handle.execute()
        val outcome = handle.outcome as? OperationOutcome.Completed<*>
        assertNotNull(outcome)
        val report = requireNotNull(outcome?.value)
        assertEquals("Diagnose", report.javaClass.getMethod("getLabel").invoke(report))
        val checks = report.javaClass.getMethod("getChecks").invoke(report) as List<*>
        assertTrue(checks.any { row -> row?.javaClass?.getMethod("getId")?.invoke(row) == "plan" })
        first.close()

        val restarted = openProductRuntime(manager, root, environment)
        assertEquals(activation, restarted.activation)
        assertEquals(activation.attack, restarted.attacks.entries().single().exactRef)
        restarted.close()
    }

    private fun openProductRuntime(
        manager: PluginManager,
        root: Path,
        environment: PluginRuntimeEnvironment,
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
            val enabled = runtime.pluginSet.plugins.mapTo(linkedSetOf()) { it.installed.identity }
            var attacks = runtime.openAttackHost(
                dataRuntime,
                coordinator,
                "default-app-uid",
                ExecutionDomain.APP_UID,
                OperationBindingPlan(domainEnabledInstallations = enabled),
            )
            val store = PluginActivationStore(root)
            var activation = store.read("default-app-uid")
            if (activation == null) {
                val candidate = attacks.entries().single()
                activation = attacks.defaultActivationRecord(candidate.exactRef, "default-app-uid", ExecutionDomain.APP_UID)
                store.write(activation)
            }
            attacks.close()
            attacks = runtime.openAttackHost(
                dataRuntime, coordinator, "default-app-uid", ExecutionDomain.APP_UID, activation.bindingPlan(),
            )
            require(activation.domainEnabledInstallations.all { it in enabled })
            require(activation.attack in attacks.entries().map { it.exactRef })
            val entry = attacks.entries().single { it.exactRef == activation.attack }
            assertEquals(activation.attack.moduleId, entry.exactRef.moduleId)
            assertEquals("lsprivilege.attack", entry.exactRef.extensionPointId)
            manager.markReady(runtime.pluginSet)
            return DiagnoseV2FixtureRuntime(runtime, dataRuntime, attacks, activation)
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
        val activation: PluginActivationRecord?,
    ) : AutoCloseable {
        override fun close() {
            attacks.close()
            dataRuntime.close()
            runtime.close()
        }
    }
}
