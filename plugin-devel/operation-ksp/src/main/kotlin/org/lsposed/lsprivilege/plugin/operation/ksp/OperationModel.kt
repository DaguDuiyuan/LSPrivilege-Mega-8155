package org.lsposed.lsprivilege.plugin.operation.ksp

internal data class TypeOwner(
    val groupId: String,
    val pluginId: String,
    val moduleId: String,
    val className: String,
)

internal sealed interface TypeNode {
    val nullable: Boolean
    val sourceType: String

    data class Builtin(
        val kind: String,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class ListNode(
        val element: TypeNode,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class StringMap(
        val value: TypeNode,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class Dto(
        val owner: TypeOwner,
        val fields: List<DtoField>,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class ConfigurationRefNode(
        val valueOwner: TypeOwner,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class ResourceRefNode(
        val valueOwner: TypeOwner,
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode

    data class ArtifactRefNode(
        override val nullable: Boolean,
        override val sourceType: String,
    ) : TypeNode
}

internal data class DtoField(
    val name: String,
    val type: TypeNode,
    val runDocumentFromRef: String? = null,
)

internal data class OperationModel(
    val methodName: String,
    val suspend: Boolean,
    val dispatchKey: String,
    val shapeEntry: String,
    val displayNameKey: String,
    val domains: List<String>,
    val request: TypeNode,
    val requestSlots: List<RequestSlotModel>,
    val result: TypeNode,
)

internal data class OperationParameterModel(
    val name: String,
    val sourceType: String,
    val vararg: Boolean,
)

internal data class CallableModel(
    val methodName: String,
    val suspend: Boolean,
    val dispatchKey: String,
    val shapeEntry: String,
    val displayNameKey: String,
    val domains: List<String>,
    val parameters: List<OperationParameterModel>,
    val extensionReceiverType: String?,
    val returnType: String,
    val sourceCall: String?,
    val sourceInstanceMember: Boolean,
)

internal enum class ContributionBindingKind { CLASS, FACTORY, STATIC_CALL }

internal data class RequestSlotModel(
    val id: String,
    val fieldName: String,
    val required: Boolean,
    val kind: String,
    val type: TypeNode,
)

internal data class SurfaceModel(
    val packageName: String,
    val interfaceName: String,
    val qualifiedInterfaceName: String,
    val generatedStem: String,
    val groupId: String,
    val pluginId: String,
    val moduleId: String,
    val localId: String,
    val displayNameKey: String,
    val operations: List<OperationModel>,
    val callables: List<CallableModel>,
    val bindingKind: ContributionBindingKind = ContributionBindingKind.CLASS,
    val implementationExpression: String? = null,
    val implementationUsesPluginContext: Boolean = false,
    val implementationClassName: String = "",
    val syntheticContract: Boolean = false,
    val contractIsClass: Boolean = false,
    val implementationIsObject: Boolean = false,
)

internal class ProcessingFailure(message: String) : IllegalArgumentException(message)
