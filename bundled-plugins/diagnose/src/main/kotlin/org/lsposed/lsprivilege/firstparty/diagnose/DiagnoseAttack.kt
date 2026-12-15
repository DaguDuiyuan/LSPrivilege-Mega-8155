package org.lsposed.lsprivilege.firstparty.diagnose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import org.lsposed.lsprivilege.plugin.api.v2.AttackDefinition
import org.lsposed.lsprivilege.plugin.api.v2.AttackSession
import org.lsposed.lsprivilege.plugin.api.v2.AttackInputException
import org.lsposed.lsprivilege.plugin.api.v2.Container
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.PluginContext
import org.lsposed.lsprivilege.plugin.api.v2.ResourceRef
import org.lsposed.lsprivilege.plugin.api.v2.ResourceType
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.ExtensionPointName
import org.lsposed.lsprivilege.plugin.ui.v2.AttackUiProfile
import org.lsposed.lsprivilege.plugin.ui.v2.AttackUiScope
import org.lsposed.lsprivilege.generated.LSPrivilegeGeneratedOperationRefs
import kotlinx.serialization.json.Json
import kotlinx.coroutines.launch

private val planType = ResourceType("org.lsposed.lsprivilege.firstparty.diagnose.plan", DiagnosePlanCodec)

class DiagnoseAttackDefinition(@Suppress("unused") private val pluginContext: PluginContext) : AttackDefinition<DiagnoseRequestV1, DiagnoseReportV1> {
    override val id: String = "org.lsposed.lsprivilege.firstparty.diagnose"
    @Suppress("UNCHECKED_CAST")
    override val providerPoints = listOf(
        ExtensionPointName("diagnose.planProviders", org.lsposed.lsprivilege.plugin.api.v2.ProviderDefinition::class.java)
            as ExtensionPointName<org.lsposed.lsprivilege.plugin.api.v2.ProviderDefinition<*>>,
    )
    @Suppress("UNCHECKED_CAST")
    override val operation: OperationRef<DiagnoseRequestV1, DiagnoseReportV1> =
        LSPrivilegeGeneratedOperationRefs.byContractId.getValue("diagnose.run.v1").single()
            as OperationRef<DiagnoseRequestV1, DiagnoseReportV1>

    override fun open(context: PluginContext): AttackSession<DiagnoseRequestV1, DiagnoseReportV1> =
        DiagnoseSession(context, operation)
}

class DiagnoseSession(
    private val context: PluginContext,
    private val operation: org.lsposed.lsprivilege.plugin.api.v2.OperationRef<DiagnoseRequestV1, DiagnoseReportV1>,
) : AttackSession<DiagnoseRequestV1, DiagnoseReportV1> {
    private var selected: ResourceRef<DiagnosePlanDocument>? = null
    private var revision: Long = 0
    var label = mutableStateOf("Diagnose")
    var plan = mutableStateOf(DiagnosePlanDocument.defaultPlan())
        private set
    var report = mutableStateOf<DiagnoseReportV1?>(null)
        private set

    override fun onResourceSelected(ref: ResourceRef<*>) {
        require(ref.typeId == planType.id) { "selected resource has the wrong Diagnose plan type" }
        @Suppress("UNCHECKED_CAST")
        val typed = ref as ResourceRef<DiagnosePlanDocument>
        selected = typed
        revision = typed.revision
    }

    override fun getQ(): DiagnoseRequestV1 {
        val ref = selected ?: throw AttackInputException("Create a plan before running Diagnose")
        return DiagnoseRequestV1(
            ref.copy(revision = revision),
            null,
            label.value.trim(),
            java.util.UUID.randomUUID().toString(),
        )
            .also { if (it.label.isBlank()) throw AttackInputException("Enter a report label") }
    }

    override suspend fun execute(container: Container): OperationOutcome<DiagnoseReportV1> =
        container.execute(operation, getQ())

    override fun onResult(outcome: OperationOutcome<DiagnoseReportV1>) {
        report.value = (outcome as? OperationOutcome.Completed)?.value
    }
}

class DiagnoseUiProfile(@Suppress("unused") private val pluginContext: PluginContext) : AttackUiProfile<DiagnoseRequestV1, DiagnoseReportV1> {
    override val attackId: String = "org.lsposed.lsprivilege.firstparty.diagnose"
    @Composable override fun Preparation(scope: AttackUiScope<DiagnoseRequestV1, DiagnoseReportV1>) {
        val session = scope.session as DiagnoseSession
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
        androidx.compose.material3.OutlinedTextField(
            value = session.label.value,
            onValueChange = { session.label.value = it },
            label = { androidx.compose.material3.Text("Report label") },
        )
        androidx.compose.material3.Button(onClick = {
            coroutineScope.launch { scope.prepareProvider(session.providerPointId) }
        }) {
            androidx.compose.material3.Text("Create default plan")
        }
        androidx.compose.material3.Text(session.plan.value.displayName)
    }

    @Composable override fun Runtime(scope: AttackUiScope<DiagnoseRequestV1, DiagnoseReportV1>) {
        val outcome = scope.outcomeState.value
        val failure = scope.infrastructureFailureState.value
        val inputFailure = scope.inputFailureState.value
        androidx.compose.material3.Text(outcome?.toString() ?: failure?.message ?: inputFailure?.message ?: "Waiting")
    }
}

private val DiagnoseSession.providerPointId: String
    get() = "diagnose.planProviders"

/** Generated/default JSON document codec used by the first resource-library route. */
object DiagnosePlanCodec : org.lsposed.lsprivilege.plugin.api.v2.ResourceCodec<DiagnosePlanDocument> {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = false }
    override fun encode(value: DiagnosePlanDocument): ByteArray = json.encodeToString(DiagnosePlanDocument.serializer(), value).encodeToByteArray()
    override fun decode(bytes: ByteArray): DiagnosePlanDocument = json.decodeFromString(DiagnosePlanDocument.serializer(), bytes.decodeToString())
}
