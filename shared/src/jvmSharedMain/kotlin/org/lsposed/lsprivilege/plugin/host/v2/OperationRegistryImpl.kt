package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.v2.OperationCall
import org.lsposed.lsprivilege.plugin.api.v2.OperationCallResult
import org.lsposed.lsprivilege.plugin.api.v2.OperationDispatcher
import org.lsposed.lsprivilege.plugin.api.v2.OperationFact
import org.lsposed.lsprivilege.plugin.api.v2.RunResources
import org.lsposed.lsprivilege.plugin.api.v2.RunSessionStopHandler
import org.lsposed.lsprivilege.plugin.api.v2.OperationInvocationId
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationRegistry
import org.lsposed.lsprivilege.plugin.api.v2.OperationSurfaceDescriptor
import org.lsposed.lsprivilege.plugin.api.v2.OperationType
import org.lsposed.lsprivilege.plugin.api.v2.OperationTerminal
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.GeneratedOperationRoute
import kotlinx.coroutines.runBlocking
import java.lang.reflect.InvocationTargetException
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException

class OperationRegistryImpl internal constructor(
    private val admission: OperationRuntimeAdmission,
    private val contexts: PluginRuntimeContextFactory,
    private val activationDomain: OperationActivationDomain,
    private val bindingPlan: OperationBindingPlan,
) : OperationRegistry, AutoCloseable {
    private val dispatchers = LinkedHashMap<ExactExtensionRef, OperationDispatcher>()
    private val operationInstances = LinkedHashMap<ExactExtensionRef, Any>()
    private val activatedBindings = LinkedHashMap<ActivatedOperationBindingKey, ActivatedOperationBindings>()
    private val contributionInstances = ArrayList<Any>()
    private val recordedFacts = ArrayList<OperationFact>()
    private var nextInvocation = 1L
    private var accepting = true
    private var stopHandlersRequested = false
    private var closed = false
    private lateinit var resources: RunResources

    internal fun bindResources(value: RunResources) {
        check(!this::resources.isInitialized) { "operation registry resources are already bound" }
        resources = value
    }

    override fun surfaces(): List<OperationSurfaceDescriptor> = admission.surfaces

    override suspend fun invoke(call: OperationCall): OperationCallResult {
        return invokeRoot(call, activationDomain.attackRoot)
    }

    internal suspend fun invokeRoot(call: OperationCall, caller: ExactExtensionRef): OperationCallResult {
        val invocation = synchronized(this) {
            check(accepting && !closed) { "operation registry is not accepting invocations" }
            val runtime = runCatching {
                bindingsFor(caller, activationDomain, call.ref.contractId).runtime(call.ref)
            }.getOrElse { return OperationOutcome.Refused(
                "operation.binding.unavailable",
                it.message ?: "operation binding is unavailable",
            ) }
            val descriptor = runtime.descriptor.operations.singleOrNull { it.ref == call.ref }
                ?: return OperationOutcome.Refused(
                    "operation.not-admitted",
                    "operation is not admitted",
                )
            if (resources.executionDomain !in descriptor.domains) {
                return OperationOutcome.Refused(
                    "operation.domain.mismatch",
                    "operation is unavailable in this execution domain",
                )
            }
            val dispatcher = dispatchers.getOrPut(runtime.caller) { construct(runtime) }
            PendingInvocation(OperationInvocationId(nextInvocation++), dispatcher, descriptor.successValueType)
        }
        val outcome = try {
            invocation.dispatcher.invoke(call)
        } catch (failure: org.lsposed.lsprivilege.plugin.api.v2.RunInfrastructureFailure) {
            throw failure
        } catch (_: CancellationException) {
            OperationOutcome.Unknown(
                "operation.cancelled-uncertain",
                "operation cancellation escaped the generated dispatcher",
                ExternalEffectState.UNKNOWN,
            )
        } catch (_: Throwable) {
            OperationOutcome.Unknown(
                "operation.runtime-failure",
                "operation invocation escaped the generated dispatcher",
                ExternalEffectState.UNKNOWN,
            )
        }
        val validated = if (outcome is OperationOutcome.Completed &&
            !operationValueMatches(invocation.successValueType, outcome.value)
        ) {
            OperationOutcome.Unknown(
                "operation.result.invalid",
                "operation result differs from the admitted success type",
                ExternalEffectState.UNKNOWN,
            )
        } else {
            outcome
        }
        synchronized(this) {
            recordedFacts += validated.toFact(invocation.id, call.ref)
        }
        return validated
    }

    @Synchronized
    override fun facts(): List<OperationFact> = Collections.unmodifiableList(recordedFacts.toList())

    @Synchronized
    internal fun stopAccepting() {
        accepting = false
    }

    internal fun requestStopHandlers(): List<Throwable> {
        val handlers = synchronized(this) {
            if (stopHandlersRequested || closed) return emptyList()
            stopHandlersRequested = true
            val seen = Collections.newSetFromMap(IdentityHashMap<RunSessionStopHandler, Boolean>())
            contributionInstances.filterIsInstance<RunSessionStopHandler>().filter(seen::add)
        }
        return handlers.mapNotNull { handler ->
            runCatching(handler::requestStop).exceptionOrNull()
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        accepting = false
        closed = true
        val failures = ArrayList<Throwable>()
        dispatchers.values.toList().asReversed().forEach { dispatcher ->
            if (dispatcher is AutoCloseable) {
                try {
                    dispatcher.close()
                } catch (error: Throwable) {
                    failures += error
                }
            }
        }
        val closedContributions = Collections.newSetFromMap(
            IdentityHashMap<AutoCloseable, Boolean>(),
        )
        contributionInstances.asReversed().forEach { contribution ->
            if (contribution is AutoCloseable && closedContributions.add(contribution)) {
                try {
                    contribution.close()
                } catch (error: Throwable) {
                    failures += error
                }
            }
        }
        dispatchers.clear()
        operationInstances.clear()
        activatedBindings.clear()
        contributionInstances.clear()
        if (failures.isNotEmpty()) throw PluginRuntimeCloseException("operation registry cleanup failed", failures)
    }

    private fun construct(runtime: AdmittedOperationSurfaceRuntime): OperationDispatcher {
        val route = routeFor(runtime.caller, activationDomain)
        val implementation = contributionInstance(runtime, activationDomain, route)
        return try {
            runtime.dispatcherConstructor.newInstance(resources, implementation) as OperationDispatcher
        } catch (error: Throwable) {
            operationInstances.remove(runtime.caller)
            contributionInstances.remove(implementation)
            throw (error as? InvocationTargetException)?.targetException ?: error
        }
    }

    private fun contributionInstance(
        runtime: AdmittedOperationSurfaceRuntime,
        domain: OperationActivationDomain,
        route: GeneratedOperationRoute,
    ): Any = synchronized(this) {
        operationInstances[runtime.caller]?.let { return@synchronized it }
        val activation = OperationActivationScope(
            caller = runtime.caller,
            domain = domain,
            contracts = admission.contracts,
            route = route,
            bindingPlan = bindingPlan,
        )
        val pluginContext = contexts.context(runtime.owner, activation)
        val implementation = runtime.contributionFactory.create(pluginContext)
        contributionInstances += implementation
        operationInstances[runtime.caller] = implementation
        implementation
    }

    internal fun routeFor(
        caller: ExactExtensionRef,
        domain: OperationActivationDomain,
    ): GeneratedOperationRoute = object : GeneratedOperationRoute {
        override suspend fun invoke(ref: OperationRef<*, *>, arguments: List<Any?>): Any? {
            val (runtime, implementation) = localBinding(caller, domain, ref)
            return runtime.factory.localDispatcher.invoke(ref, implementation, arguments)
        }

        override fun invokeBlocking(ref: OperationRef<*, *>, arguments: List<Any?>): Any? {
            val (runtime, implementation) = localBinding(caller, domain, ref)
            return runtime.factory.localDispatcher.invokeBlocking(ref, implementation, arguments)
        }
    }

    private fun localBinding(
        caller: ExactExtensionRef,
        domain: OperationActivationDomain,
        ref: OperationRef<*, *>,
    ): Pair<AdmittedLocalOperationContribution, Any> {
        require(domain == activationDomain) { "operation call belongs to another activation domain" }
        require(caller.plugin.coordinate.pluginId.isNotBlank() && caller.extensionId.isNotBlank()) {
            "operation caller identity is invalid"
        }
        val runtime = admission.localBinding(domain, caller, bindingPlan, ref)
        val implementation = synchronized(this) {
            operationInstances[runtime.identity] ?: run {
                val activation = OperationActivationScope(
                    caller = runtime.identity,
                    domain = domain,
                    contracts = admission.contracts,
                    route = routeFor(runtime.identity, domain),
                    bindingPlan = bindingPlan,
                )
                val created = runtime.factory.create(contexts.context(runtime.owner, activation))
                operationInstances[runtime.identity] = created
                contributionInstances += created
                created
            }
        }
        return runtime to implementation
    }

    private fun bindingsFor(
        caller: ExactExtensionRef,
        domain: OperationActivationDomain,
        contractId: String,
    ): ActivatedOperationBindings = synchronized(this) {
        require(domain == activationDomain) { "operation call belongs to another activation domain" }
        val key = ActivatedOperationBindingKey(domain, caller, contractId)
        activatedBindings.getOrPut(key) { admission.activate(domain, caller, bindingPlan) }
    }
}

private data class PendingInvocation(
    val id: OperationInvocationId,
    val dispatcher: OperationDispatcher,
    val successValueType: OperationType,
)

internal fun operationValueMatches(type: OperationType, value: OperationValue): Boolean {
    if (value === OperationValue.Null) return type.nullable
    return when (type) {
        is OperationType.Builtin -> when (type.kind) {
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.UNIT ->
                value is OperationValue.ObjectValue && value.value.isEmpty()
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.BOOLEAN -> value is OperationValue.BooleanValue
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.INT8 ->
                (value as? OperationValue.SignedIntegerValue)?.canonicalDecimal?.toLongOrNull()
                    ?.let { it in Byte.MIN_VALUE.toLong()..Byte.MAX_VALUE.toLong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.INT16 ->
                (value as? OperationValue.SignedIntegerValue)?.canonicalDecimal?.toLongOrNull()
                    ?.let { it in Short.MIN_VALUE.toLong()..Short.MAX_VALUE.toLong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.INT32 ->
                (value as? OperationValue.SignedIntegerValue)?.canonicalDecimal?.toLongOrNull()
                    ?.let { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.INT64 -> value is OperationValue.SignedIntegerValue
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.UINT8 ->
                (value as? OperationValue.UnsignedIntegerValue)?.canonicalDecimal?.toULongOrNull()
                    ?.let { it <= UByte.MAX_VALUE.toULong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.UINT16 ->
                (value as? OperationValue.UnsignedIntegerValue)?.canonicalDecimal?.toULongOrNull()
                    ?.let { it <= UShort.MAX_VALUE.toULong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.UINT32 ->
                (value as? OperationValue.UnsignedIntegerValue)?.canonicalDecimal?.toULongOrNull()
                    ?.let { it <= UInt.MAX_VALUE.toULong() } == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.UINT64 -> value is OperationValue.UnsignedIntegerValue
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.FLOAT32 ->
                (value as? OperationValue.DecimalValue)?.canonicalDecimal?.toFloatOrNull()?.isFinite() == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.FLOAT64 ->
                (value as? OperationValue.DecimalValue)?.canonicalDecimal?.toDoubleOrNull()?.isFinite() == true
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.DECIMAL -> value is OperationValue.DecimalValue
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.STRING -> value is OperationValue.StringValue
            org.lsposed.lsprivilege.plugin.api.v2.BuiltinOperationType.BYTES -> value is OperationValue.BytesValue
        }
        is OperationType.ListType -> value is OperationValue.ListValue &&
            value.value.all { operationValueMatches(type.element, it) }
        is OperationType.StringMapType -> value is OperationValue.ObjectValue &&
            value.value.values.all { operationValueMatches(type.value, it) }
        is OperationType.PluginDto -> value is OperationValue.ObjectValue
        is OperationType.ConfigurationRefType -> value.exactConfigurationRefObject()
        is OperationType.ResourceRefType -> value.exactResourceRefObject()
        is OperationType.ArtifactRefType -> value.exactStringObject("id", "kind", "digest")
    }
}

private fun OperationValue.exactStringObject(vararg fields: String): Boolean =
    this is OperationValue.ObjectValue && value.keys == fields.toSet() &&
        value.values.all { it is OperationValue.StringValue }

private fun OperationValue.exactConfigurationRefObject(): Boolean {
    val fields = (this as? OperationValue.ObjectValue)?.value ?: return false
    return fields.keys == setOf("recordId", "ownerGroupId", "ownerPluginId", "typeLocalId", "payloadDigest", "revision") &&
        fields.filterKeys { it != "revision" }.values.all { it is OperationValue.StringValue } &&
        (fields["revision"] as? OperationValue.SignedIntegerValue)?.canonicalDecimal?.toLongOrNull()?.let { it > 0 } == true
}

private fun OperationValue.exactResourceRefObject(): Boolean {
    val fields = (this as? OperationValue.ObjectValue)?.value ?: return false
    return fields.keys == setOf("id", "revision", "typeId") &&
        (fields["id"] as? OperationValue.StringValue)?.value?.isNotBlank() == true &&
        (fields["typeId"] as? OperationValue.StringValue)?.value?.isNotBlank() == true &&
        (fields["revision"] as? OperationValue.SignedIntegerValue)?.canonicalDecimal?.toLongOrNull()?.let { it > 0 } == true
}

    private fun OperationCallResult.toFact(id: OperationInvocationId, ref: OperationRef<*, *>): OperationFact = when (this) {
    is OperationOutcome.Completed -> OperationFact(id, ref, OperationTerminal.COMPLETED, effect, null)
    is OperationOutcome.Refused -> OperationFact(id, ref, OperationTerminal.REFUSED, ExternalEffectState.NONE, code)
    is OperationOutcome.Failed -> OperationFact(id, ref, OperationTerminal.FAILED, effect, code)
    is OperationOutcome.Cancelled -> OperationFact(id, ref, OperationTerminal.CANCELLED, effect, null)
    is OperationOutcome.Unknown -> OperationFact(id, ref, OperationTerminal.UNKNOWN, effect, code)
}
