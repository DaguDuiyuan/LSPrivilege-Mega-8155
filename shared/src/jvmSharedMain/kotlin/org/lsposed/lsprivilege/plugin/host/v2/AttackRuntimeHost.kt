package org.lsposed.lsprivilege.plugin.host.v2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import org.lsposed.lsprivilege.plugin.api.v2.AttackDefinition
import org.lsposed.lsprivilege.plugin.api.v2.AttackInputException
import org.lsposed.lsprivilege.plugin.api.v2.AttackSession
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.RunInfrastructureFailure
import org.lsposed.lsprivilege.plugin.api.v2.ProviderDefinition
import org.lsposed.lsprivilege.plugin.api.v2.ResourceProvider
import org.lsposed.lsprivilege.plugin.api.v2.ResourceLibrary
import org.lsposed.lsprivilege.plugin.api.v2.ResourceRef
import org.lsposed.lsprivilege.plugin.api.v2.ExtensionPointName
import org.lsposed.lsprivilege.plugin.core.v2.OperationSurfaceBeanModel
import org.lsposed.lsprivilege.plugin.core.v2.ExtensionPointCardinalityModel
import org.lsposed.lsprivilege.plugin.ui.v2.AttackUiProfile
import org.lsposed.lsprivilege.plugin.ui.v2.AttackUiScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.jsonPrimitive

data class AttackRuntimeEntry(val id: String, val exactRef: ExactExtensionRef)

/** Discovers and owns Attack contributions from the already loaded package set. */
class AttackRuntimeHost internal constructor(
    private val runtime: PluginRuntimeSet,
    private val dataRuntime: PluginDataRuntime,
    private val coordinator: PluginRunCoordinator,
    private val hostDomainId: String,
    private val executionDomain: ExecutionDomain,
    private val bindings: OperationBindingPlan,
) : AutoCloseable {
    private val discovered = discover()
    private val openHandles = LinkedHashSet<AttackRuntimeHandle<*, *>>()

    fun entries(): List<AttackRuntimeEntry> = discovered.map { it.entry }

    fun open(exactRef: ExactExtensionRef): AttackRuntimeHandle<*, *> {
        val contribution = discovered.singleOrNull { it.entry.exactRef == exactRef }
            ?: error("Attack contribution is not active: $exactRef")
        val activationDomain = OperationActivationDomain(contribution.entry.exactRef, hostDomainId)
        val caller = contribution.operationCaller
        val activation = OperationActivationScope(
            caller,
            activationDomain,
            runtime.operations.contracts,
            dataRuntime.operationRoute(caller, activationDomain, executionDomain),
            bindings,
        )
        dataRuntime.activate(activation)
        val context = runtime.contextForAttack(contribution.module, activation)
        @Suppress("UNCHECKED_CAST")
        val attackPoint = ExtensionPointName(ATTACK_POINT, AttackDefinition::class.java as Class<AttackDefinition<Any, Any>>)
        val definition = context.extensions.extensions(attackPoint).singleOrNull { it.id == contribution.entry.id }
            ?: error("exact Attack contribution is not active in this domain: $exactRef")
        require(
            definition.operation.contractId == contribution.operationContractId &&
                definition.operation.dispatchKey in contribution.operationDispatchKeys,
        ) { "Attack operation reference is not declared by its manifest operation surface" }
        @Suppress("UNCHECKED_CAST")
        val uiPoint = ExtensionPointName(UI_POINT, AttackUiProfile::class.java as Class<AttackUiProfile<Any, Any>>)
        val profile = context.extensions.extensions(uiPoint).singleOrNull { it.attackId == contribution.entry.id }
            ?: error("exact Attack UI contribution is not active in this domain: $exactRef")
        val session = definition.open(context)
        val providers = definition.providerPoints.associate { point ->
            point.name to context.extensions.extensions(point).map { provider ->
                provider.resourceType to provider.open(context)
            }
        }
        val container = coordinator.attackContainer(caller, activationDomain, executionDomain, bindings)
        return AttackRuntimeHandle(
            contribution.entry,
            session,
            profile,
            container,
            providers,
            context.resourceLibrary,
        ) { handle -> synchronized(openHandles) { openHandles.remove(handle) } }
            .also { handle -> synchronized(openHandles) { openHandles += handle } }
    }

    /** Builds the only unambiguous first-install binding for this exact Attack. */
    internal fun defaultActivationRecord(
        exactRef: ExactExtensionRef,
        hostDomainId: String,
        executionDomain: ExecutionDomain,
    ): PluginActivationRecord {
        val attack = discovered.singleOrNull { it.entry.exactRef == exactRef }
            ?: error("selected Attack is not active: $exactRef")
        val enabled = runtime.pluginSet.plugins.mapTo(linkedSetOf()) { it.installed.identity }
        val operationSelection = OperationBindingSelection(
            caller = attack.operationCaller,
            contractId = attack.operationContractId,
            implementation = attack.operationCaller,
        )
        val attackAndUi = extensionSelectionsForAttack(attack)
        val bindings = OperationBindingPlan(
            selections = listOf(operationSelection),
            domainEnabledInstallations = enabled,
            extensionSelections = attackAndUi,
        )
        return PluginActivationRecord(
            hostDomainId = hostDomainId,
            executionDomain = executionDomain,
            domainEnabledInstallations = enabled,
            attack = exactRef,
            operationSelections = bindings.selections,
            extensionSelections = bindings.extensionSelections,
        )
    }

    override fun close() {
        val handles = synchronized(openHandles) { openHandles.toList() }
        handles.forEach(AttackRuntimeHandle<*, *>::close)
    }

    private fun discover(): List<LoadedAttack> = runtime.modules.loaders.entries.flatMap { (module, loader) ->
        if (module.plugin !in bindings.domainEnabledInstallations) return@flatMap emptyList()
        val loadedModule = runtime.pluginSet.moduleOrder.single { it.runtimeId() == module }
        val attackPointModel = loadedModule.module.extensionPoints.singleOrNull { it.id == ATTACK_POINT }
            ?: return@flatMap emptyList()
        require(attackPointModel.interfaceClass == AttackDefinition::class.java.name) {
            "Attack point must declare the API AttackDefinition interface"
        }
        val attackPoint = ExtensionPointName(ATTACK_POINT, AttackDefinition::class.java)
        loadedModule.module.extensions.filter { it.point == ATTACK_POINT }.map { extension ->
            requireNotNull(extension.implementationClass) { "Attack contribution requires an implementation class" }
            val attackClass = loader.loadClass(extension.implementationClass)
            require(AttackDefinition::class.java.isAssignableFrom(attackClass)) {
                "Attack contribution class does not implement AttackDefinition"
            }
            val operationContractId = extension.properties["operationContractId"]?.jsonPrimitive?.content
                ?: error("Attack manifest contribution has no operationContractId")
            val declaredSurface = loadedModule.plugin.admitted.operationSurfaces.singleOrNull {
                it.contractId == operationContractId
            } ?: error("Attack manifest operation contract $operationContractId has no admitted manifest surface")
            val operation = runtime.operations.contracts.singleOrNull {
                it.contractId == operationContractId && loader.loadClass(it.contractClass.name) === it.contractClass
            } ?: error(
                "Attack manifest operation contract $operationContractId is not owned by $module; " +
                    "available=${runtime.operations.contracts.map { it.contractId to it.contractClass.name }}",
            )
            val operationCaller = runtime.extensions.coreContributions("lsprivilege.operationSurface")
                .singleOrNull { contribution ->
                    contribution.owner.runtimeId() == module &&
                        (contribution.properties as? OperationSurfaceBeanModel)?.contractId == operation.contractId
                }?.exactRef() ?: error(
                    "Attack root has no exact generated operation contribution; operation surfaces=" +
                        runtime.extensions.coreContributions("lsprivilege.operationSurface").map {
                            it.owner.runtimeId() to it.properties
                        },
                )
            val root = ExactExtensionRef(
                module.plugin.toApiIdentity(),
                module.moduleId,
                ATTACK_POINT,
                extension.id,
            )
            LoadedAttack(
                AttackRuntimeEntry(extension.id, root),
                module,
                operationCaller,
                operationContractId,
                declaredSurface.operations.mapTo(linkedSetOf()) { it.dispatchKey },
            )
        }
    }

    private fun extensionSelectionsForAttack(attack: LoadedAttack): List<ExtensionBindingSelection> {
        val caller = attack.operationCaller
        val entries = runtime.pluginSet.moduleOrder
        fun ref(module: LoadedPluginModule, point: String, id: String) = ExactExtensionRef(
            module.plugin.toApiIdentity(), module.module.id, point, id,
        )

        val attackRef = attack.entry.exactRef
        val selected = mutableListOf(
            ExtensionBindingSelection(caller, ATTACK_POINT, listOf(attackRef)),
        )

        val uiMatches = entries.flatMap { loaded ->
            loaded.module.extensions.filter { extension ->
                extension.point == UI_POINT &&
                    extension.id == attack.entry.id &&
                    loaded.plugin.toApiIdentity() == attack.entry.exactRef.plugin &&
                    loaded.module.id == attack.entry.exactRef.moduleId
            }.map { extension -> ref(loaded, UI_POINT, extension.id) }
        }
        require(uiMatches.size == 1) {
            "first-install Attack binding requires exactly one UI profile for ${attack.entry.id}"
        }
        selected += ExtensionBindingSelection(caller, UI_POINT, uiMatches)

        val attackModule = runtime.pluginSet.moduleOrder.single { it.runtimeId() == attack.module }
        attackModule.module.extensionPoints
            .filter { it.cardinality == ExtensionPointCardinalityModel.ONE }
            .forEach { point ->
                val matches = entries.flatMap { loaded ->
                    loaded.module.extensions.filter { it.point == point.id }.map { extension ->
                        ref(loaded, point.id, extension.id)
                    }
                }
                if (matches.isNotEmpty()) {
                    require(matches.size == 1) {
                        "first-install Attack binding is ambiguous for SINGLE point ${point.id}"
                    }
                    selected += ExtensionBindingSelection(caller, point.id, matches)
                }
            }
        return selected
    }

    companion object {
        private const val ATTACK_POINT = "lsprivilege.attack"
        private const val UI_POINT = "lsprivilege.attackUiProfile"
    }

    private data class LoadedAttack(
        val entry: AttackRuntimeEntry,
        val module: RuntimeModuleId,
        val operationCaller: ExactExtensionRef,
        val operationContractId: String,
        val operationDispatchKeys: Set<String>,
    )
}

class AttackRuntimeHandle<Q : Any, R : Any> internal constructor(
    val entry: AttackRuntimeEntry,
    override val session: AttackSession<Q, R>,
    val profile: AttackUiProfile<Q, R>,
    private val container: org.lsposed.lsprivilege.plugin.api.v2.Container,
    private val providers: Map<String, List<Pair<org.lsposed.lsprivilege.plugin.api.v2.ResourceType<*>, ResourceProvider<*>>>>,
    private val resourceLibrary: ResourceLibrary,
    private val onClose: (AttackRuntimeHandle<Q, R>) -> Unit,
) : AttackUiScope<Q, R>, AutoCloseable {
    override val outcomeState = mutableStateOf<OperationOutcome<R>?>(null)
    override val infrastructureFailureState = mutableStateOf<RunInfrastructureFailure?>(null)
    override val inputFailureState = mutableStateOf<AttackInputException?>(null)
    override val outcome: OperationOutcome<R>? get() = outcomeState.value
    override val infrastructureFailure: RunInfrastructureFailure? get() = infrastructureFailureState.value
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running = false
    private var executed = false
    private var closed = false
    private var job: Job? = null

    suspend fun execute() {
        synchronized(this) {
            check(!closed) { "Attack session is closed" }
            check(!executed) { "Attack session already executed" }
            check(!running) { "Attack session already owns a run" }
            running = true
            executed = true
        }
        try {
            val result = session.execute(container)
            session.onResult(result)
            outcomeState.value = result
        } catch (failure: RunInfrastructureFailure) {
            infrastructureFailureState.value = failure
        } catch (failure: AttackInputException) {
            inputFailureState.value = failure
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            infrastructureFailureState.value = RunInfrastructureFailure(
                "Attack session failed before Host could publish its outcome",
                failure,
            )
        } finally {
            synchronized(this) { running = false }
        }
    }

    override fun requestRun() {
        synchronized(this) {
            check(!closed) { "Attack session is closed" }
            check(job == null || job?.isCompleted == true) { "Attack run is already requested" }
            job = scope.launch { execute() }
        }
    }

    override suspend fun prepareProvider(pointId: String) {
        synchronized(this) { check(!closed && !running) { "provider preparation requires an idle Attack" } }
        val (resourceType, provider) = providers[pointId]?.singleOrNull()
            ?: throw IllegalStateException("provider point is not active or is ambiguous: $pointId")
        val publisher = PendingResourcePublisher<Any>()
        @Suppress("UNCHECKED_CAST")
        (provider as ResourceProvider<Any>).prepare(publisher)
        val value = requireNotNull(publisher.value) { "provider completed without publishing a resource" }
        val ref = commitErased(resourceLibrary, resourceType, value)
        session.onResourceSelected(ref)
    }

    @Composable
    fun Preparation() = profile.Preparation(this)

    @Composable
    fun Runtime() = profile.Runtime(this)

    override fun close() {
        val active = synchronized(this) {
            if (closed) return
            closed = true
            job
        }
        runBlocking { active?.cancelAndJoin() }
        scope.coroutineContext[Job]?.cancel()
        (container as? AutoCloseable)?.close()
        onClose(this)
    }
}

private class PendingResourcePublisher<T : Any> : org.lsposed.lsprivilege.plugin.api.v2.ResourceProviderScope<T> {
    var value: T? = null
        private set
    override fun publish(value: T) {
        check(this.value == null) { "provider published more than one resource" }
        this.value = value
    }
}

@Suppress("UNCHECKED_CAST")
private suspend fun commitErased(library: ResourceLibrary, type: org.lsposed.lsprivilege.plugin.api.v2.ResourceType<*>, value: Any): ResourceRef<*> =
    library.commit(type as org.lsposed.lsprivilege.plugin.api.v2.ResourceType<Any>, value).ref
