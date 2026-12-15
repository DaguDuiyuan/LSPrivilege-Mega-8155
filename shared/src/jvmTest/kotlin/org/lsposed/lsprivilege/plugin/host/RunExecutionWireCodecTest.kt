package org.lsposed.lsprivilege.plugin.host

import org.lsposed.lsprivilege.plugin.api.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.OperationFact
import org.lsposed.lsprivilege.plugin.api.OperationInvocationId
import org.lsposed.lsprivilege.plugin.api.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.OperationRef
import org.lsposed.lsprivilege.plugin.api.OperationTerminal
import org.lsposed.lsprivilege.plugin.api.OperationValue
import org.lsposed.lsprivilege.plugin.api.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.PluginCoordinate
import org.lsposed.lsprivilege.plugin.api.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.host.rpc.ExternalEffectStateWire
import org.lsposed.lsprivilege.plugin.host.rpc.ObjectEntryWire
import org.lsposed.lsprivilege.plugin.host.rpc.OperationCallerWire
import org.lsposed.lsprivilege.plugin.host.rpc.OperationRefWire
import org.lsposed.lsprivilege.plugin.host.rpc.OperationValueWire
import org.lsposed.lsprivilege.plugin.host.rpc.OperationTerminalWire
import org.lsposed.lsprivilege.plugin.host.rpc.PluginRunTerminalWire
import org.lsposed.lsprivilege.plugin.host.rpc.RunExecutionWireCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RunExecutionWireCodecTest {
    @Test
    fun `operation values preserve all canonical values through wire conversion`() {
        val values = listOf(
            OperationValue.Null,
            OperationValue.BooleanValue(true),
            OperationValue.SignedIntegerValue("-9223372036854775808"),
            OperationValue.UnsignedIntegerValue("18446744073709551615"),
            OperationValue.DecimalValue("-12.5"),
            OperationValue.StringValue("request"),
            OperationValue.BytesValue(byteArrayOf(0, 1, -1)),
            OperationValue.ListValue(listOf(OperationValue.Null, OperationValue.StringValue("item"))),
            OperationValue.ObjectValue(linkedMapOf(
                "alpha" to OperationValue.BooleanValue(false),
                "beta" to OperationValue.DecimalValue("0.01"),
            )),
        )

        values.forEach { value ->
            assertEquals(value, RunExecutionWireCodec.operationValue(RunExecutionWireCodec.operationValue(value)))
        }
    }

    @Test
    fun `operation wire rejects noncanonical numbers and duplicate object keys`() {
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(OperationValueWire.SignedIntegerValue("+1"))
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(OperationValueWire.DecimalValue("1.0"))
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(
                OperationValueWire.ObjectValue(listOf(
                    ObjectEntryWire("same", OperationValueWire.Null),
                    ObjectEntryWire("same", OperationValueWire.BooleanValue(true)),
                )),
            )
        }
    }

    @Test
    fun `caller and terminal preserve exact identity outcome and operation facts`() {
        val caller = ExactExtensionRef(
            PluginIdentity(
                PluginCoordinate("dev.example", "caller"),
                42,
                PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 35),
            ),
            "main",
            "lsprivilege.attack",
            "attack-v2",
        )
        val callerWire = RunExecutionWireCodec.caller(caller)
        assertEquals(
            OperationCallerWire("dev.example", "caller", 42, "ANDROID", "ARM64", 35,
                "main", "lsprivilege.attack", "attack-v2"),
            callerWire,
        )
        assertEquals(caller, RunExecutionWireCodec.caller(callerWire))

        val operation = OperationRef<Any, Any>("contract.v2", "dispatch-v2")
        val terminal = PluginRunTerminal(
            "wire-run",
            OperationOutcome.Completed(OperationValue.StringValue("done"), ExternalEffectState.NONE),
            listOf(OperationFact(OperationInvocationId(8), operation, OperationTerminal.COMPLETED,
                ExternalEffectState.NONE, "operation.done")),
            runtimeFailure = null,
        )
        val wire = RunExecutionWireCodec.terminal(terminal)
        assertEquals("wire-run", wire.runId)
        assertEquals(ExternalEffectStateWire.NONE,
            (wire.primaryOutcome as org.lsposed.lsprivilege.plugin.host.rpc.OperationOutcomeWire.Completed).effect)
        assertEquals(OperationTerminalWire.COMPLETED, wire.facts.single().terminal)
        assertEquals(8, wire.facts.single().invocationSequence)
        assertEquals("operation.done", wire.facts.single().reasonCode)
        val decoded = RunExecutionWireCodec.terminal(wire)
        assertEquals(terminal.runId, decoded.runId)
        assertEquals(terminal.primaryOutcome, decoded.primaryOutcome)
        assertEquals(terminal.facts, decoded.facts)
        assertEquals(terminal.runtimeFailure, decoded.runtimeFailure)
    }

    @Test
    fun `terminal wire rejects impossible terminal fact values`() {
        val invalid = PluginRunTerminalWire(
            "wire-run",
            null,
            listOf(org.lsposed.lsprivilege.plugin.host.rpc.OperationFactWire(
                1,
                OperationRefWire("contract", "dispatch"),
                OperationTerminalWire.COMPLETED,
                ExternalEffectStateWire.UNKNOWN,
                null,
            )),
            null,
        )

        assertFailsWith<IllegalArgumentException> { RunExecutionWireCodec.terminal(invalid) }
    }
}
