package com.ghostlock.plugin.host.v2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import com.ghostlock.plugin.api.v2.AttackDefinition
import com.ghostlock.plugin.api.v2.AttackInputException
import com.ghostlock.plugin.api.v2.AttackSession
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.OperationOutcome
import com.ghostlock.plugin.api.v2.RunInfrastructureFailure
import com.ghostlock.plugin.api.v2.ProviderDefinition
import com.ghostlock.plugin.api.v2.ResourceProvider
import com.ghostlock.plugin.api.v2.ResourceLibrary
import com.ghostlock.plugin.api.v2.ResourceRef
import com.ghostlock.plugin.api.v2.ExtensionPointName
import com.ghostlock.plugin.core.v2.OperationSurfaceBeanModel
import com.ghostlock.plugin.ui.v2.AttackUiProfile
import com.ghostlock.plugin.ui.v2.AttackUiScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.jsonPrimitive

data class AttackRuntimeEntry(val id: String, val root: ExactExtensionRef)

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

    fun open(id: String): AttackRuntimeHandle<*, *> {
        val contribution = discovered.singleOrNull { it.entry.id == id }
            ?: error("Attack contribution is not active: $id")
        val activationDomain = OperationActivationDomain(contribution.entry.root, hostDomainId)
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
        val definition = context.extensions.extensions(attackPoint).singleOrNull { it.id == id }
            ?: error("exact Attack contribution is not active in this domain: $id")
        require(
            definition.operation.contractId == contribution.operationContractId &&
                definition.operation.dispatchKey in contribution.operationDispatchKeys,
        ) { "Attack operation reference is not declared by its manifest operation surface" }
        @Suppress("UNCHECKED_CAST")
        val uiPoint = ExtensionPointName(UI_POINT, AttackUiProfile::class.java as Class<AttackUiProfile<Any, Any>>)
        val profile = context.extensions.extensions(uiPoint).singleOrNull { it.attackId == id }
            ?: error("exact Attack UI contribution is not active in this domain: $id")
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
            val operationCaller = runtime.extensions.coreContributions("ghostlock.operationSurface")
                .singleOrNull { contribution ->
                    contribution.owner.runtimeId() == module &&
                        (contribution.properties as? OperationSurfaceBeanModel)?.contractId == operation.contractId
                }?.exactRef() ?: error(
                    "Attack root has no exact generated operation contribution; operation surfaces=" +
                        runtime.extensions.coreContributions("ghostlock.operationSurface").map {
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

    companion object {
        private const val ATTACK_POINT = "ghostlock.attack"
        private const val UI_POINT = "ghostlock.attackUiProfile"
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
    private val container: com.ghostlock.plugin.api.v2.Container,
    private val providers: Map<String, List<Pair<com.ghostlock.plugin.api.v2.ResourceType<*>, ResourceProvider<*>>>>,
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

private class PendingResourcePublisher<T : Any> : com.ghostlock.plugin.api.v2.ResourceProviderScope<T> {
    var value: T? = null
        private set
    override fun publish(value: T) {
        check(this.value == null) { "provider published more than one resource" }
        this.value = value
    }
}

@Suppress("UNCHECKED_CAST")
private suspend fun commitErased(library: ResourceLibrary, type: com.ghostlock.plugin.api.v2.ResourceType<*>, value: Any): ResourceRef<*> =
    library.commit(type as com.ghostlock.plugin.api.v2.ResourceType<Any>, value).ref
