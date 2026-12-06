package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.PluginContext
import java.nio.file.Path
import java.util.Collections

data class RuntimeModuleId(
    val pluginId: String,
    val moduleId: String,
)

data class ModuleCodeSource(
    val id: RuntimeModuleId,
    val codeRoots: List<Path>,
    val nativeLibrarySearchPath: List<Path> = emptyList(),
)

interface ModuleRuntimeClassLoader : AutoCloseable {
    val classLoader: ClassLoader
    val ownedClassNames: Set<String>
    val visibleClassNames: Set<String>
}

interface ModuleClassLoaderFactory {
    fun open(
        source: ModuleCodeSource,
        dependencies: List<ModuleRuntimeClassLoader>,
        platformLoader: ClassLoader,
    ): ModuleRuntimeClassLoader
}

class PluginModuleRuntime private constructor(
    private val runtimeLoaders: Map<RuntimeModuleId, ModuleRuntimeClassLoader>,
    private val closeOrder: List<ModuleRuntimeClassLoader>,
) : AutoCloseable {
    val loaders: Map<RuntimeModuleId, ClassLoader> = Collections.unmodifiableMap(
        runtimeLoaders.mapValues { it.value.classLoader },
    )
    private var closed = false

    fun loader(pluginId: String, moduleId: String): ClassLoader =
        requireNotNull(loaders[RuntimeModuleId(pluginId, moduleId)]) {
            "module is not loaded: $pluginId/$moduleId"
        }

    fun requireOwnedClass(moduleId: RuntimeModuleId, className: String): Class<*> {
        val runtime = requireNotNull(runtimeLoaders[moduleId]) { "module is not loaded: $moduleId" }
        require(className in runtime.ownedClassNames) { "class $className is not owned by declaring module $moduleId" }
        return runtime.classLoader.loadClass(className).also { loaded ->
            require(loaded.classLoader === runtime.classLoader) {
                "class $className resolved outside declaring module $moduleId"
            }
        }
    }

    internal fun ownerOf(type: Class<*>): RuntimeModuleId {
        val matches = runtimeLoaders.filter { (_, runtime) ->
            type.name in runtime.ownedClassNames &&
                runCatching { runtime.classLoader.loadClass(type.name) }.getOrNull() === type
        }.keys
        require(matches.size == 1) { "class ${type.name} does not have one exact runtime owner" }
        return matches.single()
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        val failures = ArrayList<Throwable>()
        closeOrder.asReversed().forEach { loader ->
            try {
                loader.close()
            } catch (error: Throwable) {
                failures += error
            }
        }
        if (failures.isNotEmpty()) {
            throw PluginRuntimeCloseException("one or more module class loaders failed to close", failures)
        }
    }

    companion object {
        fun open(
            pluginSet: PluginSet,
            factory: ModuleClassLoaderFactory,
            platformLoader: ClassLoader = requireNotNull(PluginContext::class.java.classLoader),
            nativeLibrarySearchPathByModule: Map<RuntimeModuleId, List<Path>> = emptyMap(),
        ): PluginModuleRuntime {
            val loaded = pluginSet.moduleOrder.associateBy {
                RuntimeModuleId(it.plugin.identity.pluginId, it.module.id)
            }
            val loaders = linkedMapOf<RuntimeModuleId, ModuleRuntimeClassLoader>()
            try {
                pluginSet.moduleOrder.forEach { loadedModule ->
                    val id = RuntimeModuleId(loadedModule.plugin.identity.pluginId, loadedModule.module.id)
                    val dependencies = loadedModule.module.dependencies.map { dependency ->
                        val dependencyPlugin = pluginSet.plugins.singleOrNull {
                            it.installed.identity.pluginId == dependency.pluginId
                        } ?: error("resolved PluginSet is missing dependency ${dependency.pluginId}")
                        val dependencyModuleId = dependency.moduleId ?: dependencyPlugin.installed.admitted.manifest.main.id
                        val dependencyId = RuntimeModuleId(dependency.pluginId, dependencyModuleId)
                        requireNotNull(loaders[dependencyId]) {
                            "module loader order is not dependency-first for $dependencyId"
                        }
                    }
                    val source = ModuleCodeSource(
                        id,
                        loadedModule.module.codeRoots.map(loadedModule.plugin.directory::resolve),
                        moduleNativeSearchPath(
                            id,
                            pluginSet.moduleOrder.associate { module ->
                                RuntimeModuleId(module.plugin.identity.pluginId, module.module.id) to
                                    module.module.dependencies.map { dependency ->
                                        val dependencyPlugin = requireNotNull(pluginSet.plugins.singleOrNull {
                                            it.installed.identity.pluginId == dependency.pluginId
                                        }) { "resolved PluginSet is missing dependency ${dependency.pluginId}" }
                                        RuntimeModuleId(
                                            dependency.pluginId,
                                            dependency.moduleId ?: dependencyPlugin.installed.admitted.manifest.main.id,
                                        )
                                    }
                            },
                            pluginSet.moduleOrder.map { RuntimeModuleId(it.plugin.identity.pluginId, it.module.id) },
                            nativeLibrarySearchPathByModule,
                        ),
                    )
                    val runtimeLoader = factory.open(source, dependencies, platformLoader)
                    try {
                        val inheritedNames = dependencies.flatMapTo(hashSetOf()) { it.visibleClassNames }
                        val duplicate = runtimeLoader.ownedClassNames.firstOrNull { it in inheritedNames }
                        require(duplicate == null) {
                            "module $id duplicates dependency-owned class $duplicate"
                        }
                        val protected = runtimeLoader.ownedClassNames.firstOrNull(::isPlatformClass)
                        require(protected == null) { "module $id packages protected platform class $protected" }
                        loaders[id] = runtimeLoader
                    } catch (error: Throwable) {
                        try {
                            runtimeLoader.close()
                        } catch (closeError: Throwable) {
                            error.addSuppressed(closeError)
                        }
                        throw error
                    }
                }
                check(loaders.keys == loaded.keys) { "module loader graph differs from PluginSet" }
                return PluginModuleRuntime(loaders, loaders.values.toList())
            } catch (error: Throwable) {
                loaders.values.toList().asReversed().forEach { loader ->
                    try {
                        loader.close()
                    } catch (closeError: Throwable) {
                        error.addSuppressed(closeError)
                    }
                }
                throw error
            }
        }

    }
}

internal fun moduleNativeSearchPath(
    root: RuntimeModuleId,
    dependencies: Map<RuntimeModuleId, List<RuntimeModuleId>>,
    moduleOrder: List<RuntimeModuleId>,
    ownPaths: Map<RuntimeModuleId, List<Path>>,
): List<Path> {
    val included = linkedSetOf<RuntimeModuleId>()
    fun include(id: RuntimeModuleId) {
        if (!included.add(id)) return
        val moduleDependencies = requireNotNull(dependencies[id]) {
            "native search path dependency is not loaded: $id"
        }
        moduleDependencies.forEach(::include)
    }
    include(root)
    val dependencyPaths = moduleOrder.asSequence()
        .filter { it in included && it != root }
        .flatMap { ownPaths[it].orEmpty().asSequence() }
        .toList()
    return (ownPaths[root].orEmpty() + dependencyPaths).distinct()
}

internal fun isPlatformClass(name: String): Boolean = PLATFORM_PREFIXES.any(name::startsWith)

private val PLATFORM_PREFIXES = listOf(
    "java.",
    "javax.",
    "jdk.",
    "kotlin.",
    "kotlinx.",
    "android.",
    "androidx.",
    "org.apache.logging.log4j.",
    "com.ghostlock.plugin.api.",
    "com.ghostlock.plugin.ui.",
)

class PluginRuntimeCloseException(
    message: String,
    failures: List<Throwable>,
) : IllegalStateException(message) {
    val failures: List<Throwable> = Collections.unmodifiableList(failures.toList())

    init {
        this.failures.forEach(::addSuppressed)
    }
}
