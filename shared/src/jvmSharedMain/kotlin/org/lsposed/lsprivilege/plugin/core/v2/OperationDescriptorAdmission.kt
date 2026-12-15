package org.lsposed.lsprivilege.plugin.core.v2

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.serialization.json.JsonObject

internal object OperationDescriptorAdmission {
    fun validate(
        manifest: PluginPackageManifestV2,
        resource: (moduleId: String, resourcePath: String) -> ByteArray?,
        includedModuleIds: Set<String> = manifest.modules.mapTo(linkedSetOf(), ModuleModel::id),
    ): List<OperationSurfaceDeclarationModel> {
        val admitted = linkedMapOf<String, OperationSurfaceDeclarationModel>()
        manifest.modules.filter { it.id in includedModuleIds }.forEach { module ->
            module.extensions.forEach { extension ->
                val bean = extension.coreProperties as? OperationSurfaceBeanModel ?: return@forEach
                val expectedName = resourceName(manifest.plugin.coordinate.pluginId, module.id, bean.contractId)
                require(bean.descriptorResource == "$DESCRIPTOR_PREFIX$expectedName") {
                    "operation descriptor resource does not match plugin/module/contract identity"
                }
                val bytes = requireNotNull(resource(module.id, bean.descriptorResource)) {
                    "missing operation descriptor resource ${bean.descriptorResource} in module ${module.id}"
                }
                val descriptor = parseDescriptor(decodeUtf8(bytes), manifest, module)
                require(descriptor.contractId == bean.contractId && descriptor.contributionClass == bean.contributionClass) {
                    "operation descriptor contract/contribution differs from extension bean"
                }
                val previous = admitted.putIfAbsent(descriptor.contractId, descriptor)
                require(previous == null || previous.shape == descriptor.shape) {
                    "operation contract ${descriptor.contractId} has conflicting shapes"
                }
            }
        }

        manifest.modules.filter { it.id in includedModuleIds }.flatMap(ModuleModel::extensions).forEach { extension ->
            val consumer = extension.coreProperties as? ConsumerExtensionBeanModel ?: return@forEach
            val root = consumer.rootOperation
            val surface = admitted[root.contractId]
            if (surface != null) {
                val operation = surface.operations.singleOrNull { it.dispatchKey == root.dispatchKey }
                requireNotNull(operation) { "consumer root operation does not exist in its contract descriptor" }
                require(operation.requestType is OperationTypeModel.PluginDto && !operation.requestType.nullable) {
                    "consumer root operation request must be a non-null PluginDto"
                }
                require(consumer.operationContracts.contains(root.contractId)) {
                    "consumer root contract must be listed in operationContracts"
                }
            } else {
                require(consumer.operationContracts.contains(root.contractId)) {
                    "consumer root contract must be listed in operationContracts"
                }
            }
        }
        return admitted.values.toList()
    }

    private fun parseDescriptor(
        source: String,
        manifest: PluginPackageManifestV2,
        module: ModuleModel,
    ): OperationSurfaceDeclarationModel {
        val root = PluginMetadataCodecV2.parseJsonObject(source, "operation descriptor")
        val reader = root.reader(
            "operationDescriptor",
            setOf("contractId", "shape", "displayNameKey", "contributionClass", "operations"),
        )
        val contractId = requireId(reader.string("contractId"))
        val shape = reader.string("shape").also { require(it.isNotBlank()) }
        val displayNameKey = requireId(reader.string("displayNameKey"))
        val contributionClass = requireClassName(reader.string("contributionClass"))
        val operations = reader.array("operations").objects("operationDescriptor.operations")
            .map { operation(it, manifest, module) }
        require(operations.isNotEmpty()) { "operation contract must contain at least one operation" }
        require(operations.map(OperationDeclarationModel::dispatchKey).toSet().size == operations.size) {
            "operation dispatch keys must be unique within a contract"
        }
        return OperationSurfaceDeclarationModel(contractId, shape, displayNameKey, contributionClass, operations)
    }

    private fun operation(
        value: JsonObject,
        manifest: PluginPackageManifestV2,
        module: ModuleModel,
    ): OperationDeclarationModel {
        val reader = value.reader(
            "operation",
            setOf("dispatchKey", "displayNameKey", "domains", "requestType", "successValueType"),
            setOf("dispatchKey", "displayNameKey", "domains", "requestType", "successValueType", "requestSlots"),
        )
        val dispatchKey = requireStableCode(reader.string("dispatchKey"))
        val displayNameKey = requireId(reader.string("displayNameKey"))
        val domains = reader.array("domains").strings("operation.domains")
            .map { enumValue<OperationDomainModel>(it, "operation domain") }
        require(domains.isNotEmpty()) { "operation domains must not be empty" }
        require(domains.size == domains.toSet().size) { "operation domains must be unique" }
        val target = module.target ?: manifest.target
        domains.forEach { domain ->
            require(domainCompatible(target.platform, domain)) {
                "operation domain $domain is incompatible with module target ${target.platform}"
            }
        }
        val requestType = operationType(reader.obj("requestType"), manifest, module)
        val successValueType = operationType(reader.obj("successValueType"), manifest, module)
        val slotArray = value["requestSlots"]?.let {
            it as? kotlinx.serialization.json.JsonArray ?: fail("operation.requestSlots must be an array")
        } ?: kotlinx.serialization.json.JsonArray(emptyList())
        val slots = slotArray.objects("operation.requestSlots")
            .map { slot ->
                val slotReader = slot.reader("operation.requestSlot", setOf("id", "required", "type", "artifactKind"))
                val slotType = operationType(slotReader.obj("type"), manifest, module)
                val artifactKind = slotReader.string("artifactKind")
                when (slotType) {
                    is OperationTypeModel.ConfigurationRefType -> {
                        require(artifactKind.isEmpty()) { "configuration request slot must not declare artifactKind" }
                        require(!slotReader.boolean("required") || !slotType.nullable) { "required request slot must be non-null" }
                    }
                    is OperationTypeModel.ResourceRefType -> {
                        require(artifactKind.isEmpty()) { "resource request slot must not declare artifactKind" }
                        require(!slotReader.boolean("required") || !slotType.nullable) { "required request slot must be non-null" }
                    }
                    is OperationTypeModel.ArtifactRefType -> {
                        requireId(artifactKind)
                        require(!slotReader.boolean("required") || !slotType.nullable) { "required request slot must be non-null" }
                    }
                    else -> fail("request slot type must be CONFIGURATION_REF or ARTIFACT_REF")
                }
                OperationRequestSlotModel(
                    id = requireId(slotReader.string("id")),
                    required = slotReader.boolean("required"),
                    type = slotType,
                    artifactKind = artifactKind,
                )
            }
        require(slots.map(OperationRequestSlotModel::id).toSet().size == slots.size) {
            "request slot ids must be unique"
        }
        return OperationDeclarationModel(
            dispatchKey = dispatchKey,
            displayNameKey = displayNameKey,
            domains = domains.toSet(),
            requestType = requestType,
            successValueType = successValueType,
            requestSlots = slots,
        )
    }

    private fun operationType(
        value: JsonObject,
        manifest: PluginPackageManifestV2,
        module: ModuleModel,
    ): OperationTypeModel {
        val kind = value["kind"]?.asString("operationType.kind")
            ?: fail("operationType.kind is required")
        return when (kind) {
            "BUILTIN" -> value.reader(
                "builtinOperationType",
                setOf("kind", "builtin", "nullable"),
            ).let { reader ->
                OperationTypeModel.Builtin(
                    enumValue(reader.string("builtin"), "builtin operation type"),
                    reader.boolean("nullable"),
                )
            }
            "LIST" -> value.reader(
                "listOperationType",
                setOf("kind", "element", "nullable"),
            ).let { reader ->
                OperationTypeModel.ListType(
                    operationType(reader.obj("element"), manifest, module),
                    reader.boolean("nullable"),
                )
            }
            "STRING_MAP" -> value.reader(
                "stringMapOperationType",
                setOf("kind", "value", "nullable"),
            ).let { reader ->
                OperationTypeModel.StringMapType(
                    operationType(reader.obj("value"), manifest, module),
                    reader.boolean("nullable"),
                )
            }
            "PLUGIN_DTO" -> value.reader(
                "pluginDtoOperationType",
                setOf("kind", "type", "nullable"),
            ).let { reader ->
                OperationTypeModel.PluginDto(
                    pluginType(reader.obj("type"), manifest, module),
                    reader.boolean("nullable"),
                )
            }
            "CONFIGURATION_REF" -> value.reader(
                "configurationRefOperationType",
                setOf("kind", "valueType", "nullable"),
            ).let { reader ->
                OperationTypeModel.ConfigurationRefType(
                    pluginType(reader.obj("valueType"), manifest, module),
                    reader.boolean("nullable"),
                )
            }
            "RESOURCE_REF" -> value.reader(
                "resourceRefOperationType",
                setOf("kind", "valueType", "nullable"),
            ).let { reader ->
                OperationTypeModel.ResourceRefType(
                    pluginType(reader.obj("valueType"), manifest, module),
                    reader.boolean("nullable"),
                )
            }
            "ARTIFACT_REF" -> value.reader(
                "artifactRefOperationType",
                setOf("kind", "nullable"),
            ).let { reader -> OperationTypeModel.ArtifactRefType(reader.boolean("nullable")) }
            else -> fail("operation type kind is not supported: $kind")
        }
    }

    private fun pluginType(
        value: JsonObject,
        manifest: PluginPackageManifestV2,
        module: ModuleModel,
    ): PluginTypeIdModel {
        val reader = value.reader("pluginTypeId", setOf("groupId", "pluginId", "moduleId", "className"))
        val coordinate = org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate(reader.id("groupId"), reader.id("pluginId"))
        val moduleId = reader.id("moduleId")
        val className = requireClassName(reader.string("className"))
        if (coordinate == manifest.plugin.coordinate) {
            require(manifest.modules.any { it.id == moduleId }) {
                "operation type references missing local module $moduleId"
            }
            if (moduleId != module.id) {
                require(module.dependencies.any {
                    it.coordinate == coordinate && it.moduleId == moduleId
                }) {
                    "operation type references local module $moduleId without a module dependency"
                }
            }
        } else {
            require(module.dependencies.any {
                it.coordinate == coordinate && (it.moduleId == null || it.moduleId == moduleId)
            }) {
                "operation type references $coordinate/$moduleId without a module dependency"
            }
        }
        return PluginTypeIdModel(coordinate, moduleId, className)
    }

    private fun domainCompatible(platform: PlatformModel, domain: OperationDomainModel): Boolean =
        when (platform) {
            PlatformModel.ANDROID -> domain == OperationDomainModel.APP_UID ||
                domain == OperationDomainModel.SHIZUKU_SHELL
            PlatformModel.DESKTOP_LINUX,
            PlatformModel.DESKTOP_MACOS,
            PlatformModel.DESKTOP_WINDOWS,
            PlatformModel.UNIVERSAL,
            -> domain == OperationDomainModel.APP_UID
        }

    private fun resourceName(pluginId: String, moduleId: String, contractId: String): String =
        (pluginId + "_" + moduleId + "_" + contractId)
            .replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json"

    private fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (error: Exception) {
        throw IllegalArgumentException("operation descriptor must be valid UTF-8", error)
    }

    private const val DESCRIPTOR_PREFIX = "META-INF/lsprivilege/operation-descriptors/"
}
