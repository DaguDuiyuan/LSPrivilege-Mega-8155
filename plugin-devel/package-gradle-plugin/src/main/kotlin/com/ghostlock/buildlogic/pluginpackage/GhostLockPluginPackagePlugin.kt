package com.ghostlock.buildlogic.pluginpackage

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.json.JsonMapper
import com.google.devtools.ksp.gradle.KspAATask
import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Named
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.TaskProvider
import javax.inject.Inject

abstract class GhostLockPluginPackageExtension @Inject constructor(
    private val project: Project,
) {
    abstract val sourceManifest: RegularFileProperty
    abstract val schemaFile: RegularFileProperty
    val targets: NamedDomainObjectContainer<PluginTargetSpec> = project.container(PluginTargetSpec::class.java) { name ->
        project.objects.newInstance(PluginTargetSpec::class.java, name, project)
    }

    fun targets(action: NamedDomainObjectContainer<PluginTargetSpec>.() -> Unit) = targets.action()
}

abstract class PluginTargetSpec @Inject constructor(
    private val targetName: String,
    private val project: Project,
) : Named {
    override fun getName(): String = targetName
    abstract val platform: Property<String>
    abstract val architecture: Property<String>
    abstract val minPlatform: Property<Int>
    val operationOutputs: ConfigurableFileCollection = project.objects.fileCollection()
    val artifacts: NamedDomainObjectContainer<PluginArtifactBinding> = project.container(PluginArtifactBinding::class.java) { name ->
        project.objects.newInstance(PluginArtifactBinding::class.java, name, project)
    }

    fun artifacts(action: NamedDomainObjectContainer<PluginArtifactBinding>.() -> Unit) = artifacts.action()
}

abstract class PluginArtifactBinding @Inject constructor(
    private val bindingName: String,
    private val project: Project,
) : Named {
    override fun getName(): String = bindingName
    abstract val moduleId: Property<String>
    abstract val role: Property<String>
    abstract val logicalName: Property<String>
    abstract val resourceId: Property<String>
    abstract val i18nNamespace: Property<String>
    abstract val i18nLocale: Property<String>
    val files: ConfigurableFileCollection = project.objects.fileCollection()

    fun from(vararg sources: Any) = files.from(*sources)
}

class GhostLockPluginPackagePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        with(project) {
        val extension = extensions.create("ghostlockPluginPackage", GhostLockPluginPackageExtension::class.java, project)
        extension.schemaFile.convention(rootProject.layout.projectDirectory.file(
            "tools/engineering/openspec/changes/plugin-sdk-v2-exact-design/schemas/plugin-package-v2.schema.json",
        ))
        val sourcePluginId = providers.fileContents(extension.sourceManifest).asText.map { text ->
            JsonMapper.builder().build().readTree(text)?.path("plugin")?.path("id")?.textValue()
                ?: throw org.gradle.api.GradleException("source manifest must declare plugin.id")
        }
        val operationModuleByService = providers.fileContents(extension.sourceManifest).asText.map { text ->
            val root = JsonMapper.builder().build().readTree(text)
                ?: throw org.gradle.api.GradleException("source manifest must be JSON")
            val owners = linkedMapOf<String, String>()
            val modules = buildList {
                root.path("main").takeIf { it.isObject }?.let(::add)
                root.path("content").takeIf { it.isArray }?.forEach(::add)
            }
            modules.forEach { module ->
                val moduleId = module.path("id").textValue()
                    ?: throw org.gradle.api.GradleException("source module must declare id")
                module.path("services").takeIf { it.isArray }?.forEach { service ->
                    val serviceInterface = service.path("interfaceClass").textValue()
                        ?: throw org.gradle.api.GradleException("source service must declare interfaceClass")
                    val previousOwner = owners.putIfAbsent(serviceInterface, moduleId)
                    require(previousOwner == null || previousOwner == moduleId) {
                        "service interface is declared by multiple source modules: $serviceInterface"
                    }
                }
            }
            owners.entries.sortedBy { it.key }
                .joinToString("\n") { (serviceInterface, moduleId) -> "$serviceInterface=$moduleId" }
        }

        val operationProcessor = configurations.create("ghostlockOperationProcessor") {
            isCanBeConsumed = false
            isCanBeResolved = true
            defaultDependencies {
                rootProject.findProject(":plugin-devel:operation-ksp")?.let { processorProject ->
                    add(project.dependencies.project(mapOf("path" to processorProject.path)))
                }
            }
        }
        var kspApplied = false
        fun activateKsp() {
            if (kspApplied) return
            kspApplied = true
            pluginManager.apply("com.google.devtools.ksp")
            extensions.configure(KspExtension::class.java) {
                arg("ghostlock.pluginId", sourcePluginId)
                arg("ghostlock.operationModuleByService", operationModuleByService)
            }
        }
        listOf(
            "org.jetbrains.kotlin.jvm",
            "org.jetbrains.kotlin.multiplatform",
            "com.android.application",
            "com.android.library",
            "com.android.kotlin.multiplatform.library",
        ).forEach { pluginId -> pluginManager.withPlugin(pluginId) { activateKsp() } }

        gradle.projectsEvaluated {
        extension.targets.forEach { target ->
            val targetName = target.name
            val capitalized = targetName.replaceFirstChar(Char::uppercase)
            val merge = tasks.register("merge${capitalized}GhostLockOperationFragments", MergeOperationFragmentsTask::class.java) {
                group = "build"
                description = "Validate generated Operation facts for target $targetName."
                sourceManifestFile.set(extension.sourceManifest)
                operationFragments.from(target.operationOutputs.asFileTree.matching {
                    include("**/META-INF/ghostlock/operations/*.json")
                })
                operationDescriptors.from(target.operationOutputs.asFileTree.matching {
                    include("**/META-INF/ghostlock/operation-descriptors/*.json")
                })
                generatedOperationsFile.set(layout.buildDirectory.file("generated/ghostlock/$targetName/operations.json"))
            }
            target.operationOutputs.buildDependencies.getDependencies(merge.get())
                .filterIsInstance<KspAATask>()
                .forEach { it.kspConfig.processorClasspath.from(operationProcessor) }
            val packageTask = tasks.register("package${capitalized}GlPlugin", PackageGlPluginV2Task::class.java) {
                group = "build"
                description = "Derive and atomically publish the $targetName .glplugin.zip from current target outputs."
                sourceManifestFile.set(extension.sourceManifest)
                schemaFile.set(extension.schemaFile)
                targetPlatform.set(target.platform)
                targetArchitecture.set(target.architecture)
                targetMinPlatform.set(target.minPlatform)
                bindingsJson.set(providers.provider {
                    val writer = JsonMapper.builder().build()
                    writer.writeValueAsString(target.artifacts.map { binding ->
                        mapOf(
                            "moduleId" to binding.moduleId.get(),
                            "role" to binding.role.get(),
                            "logicalName" to binding.logicalName.orNull,
                            "resourceId" to binding.resourceId.orNull,
                            "i18nNamespace" to binding.i18nNamespace.orNull,
                            "i18nLocale" to binding.i18nLocale.orNull,
                            "files" to binding.files.files.map { it.absolutePath },
                        )
                    })
                })
                target.artifacts.all { binding -> bindingFiles.from(binding.files); true }
                operationsFile.set(merge.flatMap(MergeOperationFragmentsTask::generatedOperationsFile))
                operationFiles.from(target.operationOutputs)
                stagingDirectory.set(layout.buildDirectory.dir("intermediates/glplugin/$targetName/staging"))
                archiveFile.set(layout.buildDirectory.file("outputs/glplugin/$targetName/${project.name}.glplugin.zip"))
            }
            val elements = configurations.create("glPluginElements$capitalized") {
                isCanBeConsumed = true
                isCanBeResolved = false
                attributes {
                    attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, "ghostlock-glplugin"))
                    attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, Category.DOCUMENTATION))
                    attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements::class.java, "glplugin-zip"))
                    attribute(Attribute.of("com.ghostlock.plugin.platform", String::class.java), target.platform.get())
                    attribute(Attribute.of("com.ghostlock.plugin.architecture", String::class.java), target.architecture.get())
                }
            }
            project.artifacts.add(elements.name, packageTask.flatMap(PackageGlPluginV2Task::archiveFile)) {
                builtBy(packageTask)
                type = "glplugin.zip"
            }
            tasks.register("verify${capitalized}GlPluginPackage") {
                group = "verification"
                dependsOn(packageTask)
            }
            packageTask.configure { dependsOn(merge) }
        }
        }
        }
    }
}
