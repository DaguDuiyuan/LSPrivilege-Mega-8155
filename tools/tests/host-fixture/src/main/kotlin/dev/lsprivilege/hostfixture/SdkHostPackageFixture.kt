package dev.lsprivilege.hostfixture

import androidx.compose.runtime.Composable
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationCommitResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationCreate
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationDeleteResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationDocument
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationEncodingResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationExportResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationExportSink
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationImportResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationImportSource
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationIssue
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationPreferenceResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationPreferenceUpdate
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationQuery
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecord
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecordId
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecordState
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRepository
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRepositoryContext
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRepositoryFactory
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRunDecodeContext
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRunDecoder
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationSelectionRequest
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationSelectionResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationStorageResult
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationTypeId
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationUpdate
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationVerification
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationOrigin
import org.lsposed.lsprivilege.plugin.api.v2.HostConfigurationAttribution
import org.lsposed.lsprivilege.plugin.api.v2.FrozenConfigurationSnapshot
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome.Completed
import org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.v2.PluginContext
import org.lsposed.lsprivilege.plugin.api.v2.RequestSlot
import org.lsposed.lsprivilege.plugin.api.v2.RunDocument
import org.lsposed.lsprivilege.plugin.api.v2.*
import org.lsposed.lsprivilege.plugin.ui.v2.ConsumerOptionsSession
import org.lsposed.lsprivilege.plugin.ui.v2.ConsumerUiContext
import org.lsposed.lsprivilege.plugin.ui.v2.ConsumerUiFactory
import org.lsposed.lsprivilege.plugin.ui.v2.InteractiveConfigurationSource
import org.lsposed.lsprivilege.plugin.ui.v2.InteractiveConfigurationSourceFactory
import kotlin.reflect.KClass
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val PLUGIN_ID = "dev.lsprivilege.hostfixture"

@Serializable
data class HostFixtureProfile(val value: String) : ConfigurationDocument

@Serializable
data class HostFixtureRequest(
    @RequestSlot("profile") val profile: ConfigurationRef<HostFixtureProfile>,
    @RunDocument(fromRef = "profile") val document: HostFixtureProfile?,
)

@Operation(id = "attack", displayNameKey = "fixture.attack")
interface HostFixtureOperations {
    @Operation(id = "run", displayNameKey = "fixture.run", domains = [org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain.APP_UID])
    suspend fun run(request: HostFixtureRequest): OperationOutcome<String>
}

@Contribution
class HostFixtureRunService(private val plugin: PluginContext) :
    HostFixtureOperations,
    RunSessionStopHandler,
    AutoCloseable {
    private val logger = plugin.logger("$PLUGIN_ID.run")
    @Volatile
    private var stopGate: CountDownLatch? = null
    @Volatile
    private var stopFailure = false
    @Volatile
    private var activeRunId = "unknown"

    override suspend fun run(request: HostFixtureRequest): OperationOutcome<String> {
        val profile = requireNotNull(request.document) { "run request was not hydrated" }
        val mode = profile.value.substringBefore(':')
        activeRunId = profile.value.substringAfter(':', "unknown")
        if (mode in setOf("cooperative-stop", "gated-stop-handler", "stop-handler-failure")) {
            val gate = CountDownLatch(1)
            stopGate = gate
            stopFailure = mode == "stop-handler-failure"
            logger.info("FIXTURE_RUN_WAITING $mode")
            androidMarker("FIXTURE_RUN_WAITING", activeRunId)
            gate.await()
        }
        logger.info("FIXTURE_RUN $mode")
        return Completed("ran:$mode", ExternalEffectState.NONE)
    }

    override fun requestStop() {
        logger.info("FIXTURE_STOP_REQUESTED")
        logger.info("STOP_HANDLER_ENTERED $activeRunId")
        androidMarker("STOP_HANDLER_ENTERED", activeRunId)
        (System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] as? CountDownLatch)?.countDown()
        (System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] as? CountDownLatch)?.await()
        stopGate?.countDown()
        if (stopFailure) error("fixture stop handler failure")
    }

    override fun close() {
        logger.info("FIXTURE_RUN_CLOSED closed")
        androidMarker("RUN_SERVICE_CLOSED", activeRunId)
    }

    private companion object {
        const val STOP_HANDLER_ENTERED_PROPERTY = "lsprivilege.host.fixture.stop.entered"
        const val STOP_HANDLER_RELEASE_PROPERTY = "lsprivilege.host.fixture.stop.release"
    }
}

private fun androidMarker(name: String, runId: String) {
    try {
        val process = Class.forName("android.os.Process")
        val pid = process.getMethod("myPid").invoke(null) as Int
        Class.forName("android.util.Log").getMethod(
            "i", String::class.java, String::class.java,
        ).invoke(null, "LSPrivilegeHostFixture", "$name runId=$runId pid=$pid")
    } catch (_: ClassNotFoundException) {
        // Host fixture remains usable by JVM-only package/runtime tests.
    }
}

data class HostFixtureOptions(val marker: String) : ConsumerOptions

class HostFixtureConsumerAssembler(private val plugin: PluginContext) : ConsumerInputAssembler<HostFixtureRequest> {
    private val logger = plugin.logger("$PLUGIN_ID.consumer")

    override fun build(
        sources: Map<org.lsposed.lsprivilege.plugin.api.v2.RequestSlotId, org.lsposed.lsprivilege.plugin.api.v2.SelectedSourceInput>,
        options: ConsumerOptions,
    ): HostFixtureRequest {
        require(options is HostFixtureOptions)
        logger.debug("FIXTURE_ASSEMBLED ${options.marker}")
        val input = sources.getValue(org.lsposed.lsprivilege.plugin.api.v2.RequestSlotId("profile"))
            as org.lsposed.lsprivilege.plugin.api.v2.SelectedSourceInput.Configuration
        @Suppress("UNCHECKED_CAST")
        return HostFixtureRequest(input.ref as ConfigurationRef<HostFixtureProfile>, document = null)
    }
}

class HostFixtureConsumerUiFactory(private val plugin: PluginContext) : ConsumerUiFactory {
    private val logger = plugin.logger("$PLUGIN_ID.consumer-ui")

    override fun create(context: ConsumerUiContext): ConsumerOptionsSession = object : ConsumerOptionsSession {
        @Composable
        override fun Content() = Unit
        override fun options(): ConsumerOptions = HostFixtureOptions("integration")
        override fun close() {
            logger.info("FIXTURE_CONSUMER_UI_CLOSED closed")
        }
    }
}

class HostFixtureSourceFactory(private val plugin: PluginContext) :
    InteractiveConfigurationSourceFactory<HostFixtureProfile> {
    override val outputClass: KClass<HostFixtureProfile> = HostFixtureProfile::class
    private val logger = plugin.logger("$PLUGIN_ID.source")

    override fun open(input: SourceOpenInput, context: SourceContext): InteractiveConfigurationSource<HostFixtureProfile> =
        object : InteractiveConfigurationSource<HostFixtureProfile> {
            @Composable
            override fun Content() = Unit
            override suspend fun produce(): SourceResult<HostFixtureProfile> =
                SourceResult.Complete(
                    HostFixtureProfile(System.getProperty("lsprivilege.host.fixture.profile", "loaded-profile")),
                    emptyList(),
                )
            override fun close() {
                logger.info("FIXTURE_SOURCE_CLOSED ${input.slot.id}")
            }
        }
}

class HostFixtureRepositoryFactory(private val plugin: PluginContext) :
    ConfigurationRepositoryFactory<HostFixtureProfile> {
    override val typeId = ConfigurationTypeId(PluginCoordinate("dev.lsprivilege.hostfixture", PLUGIN_ID), "profile")
    override val documentClass: KClass<HostFixtureProfile> = HostFixtureProfile::class
    private val logger = plugin.logger("$PLUGIN_ID.repository")

    override fun createRepository(context: ConfigurationRepositoryContext): ConfigurationRepository<HostFixtureProfile> =
        HostFixtureRepository(context, plugin, typeId)

    override fun createRunDecoder(context: ConfigurationRunDecodeContext): ConfigurationRunDecoder<HostFixtureProfile> =
        object : ConfigurationRunDecoder<HostFixtureProfile> {
            override val typeId = this@HostFixtureRepositoryFactory.typeId
            override val documentClass = this@HostFixtureRepositoryFactory.documentClass
            override fun decode(snapshot: FrozenConfigurationSnapshot): HostFixtureProfile {
                logger.info("FIXTURE_RUN_DECODED ${snapshot.ref.recordId.value}")
                return Json.decodeFromString(snapshot.bytes.decodeToString())
            }
            override fun close() {
                logger.info("FIXTURE_DECODER_CLOSED closed")
            }
        }
}

private class HostFixtureRepository(
    private val context: ConfigurationRepositoryContext,
    private val plugin: PluginContext,
    override val typeId: ConfigurationTypeId,
) : ConfigurationRepository<HostFixtureProfile> {
    override val documentClass: KClass<HostFixtureProfile> = HostFixtureProfile::class
    private val records = MutableStateFlow<List<ConfigurationRecord<HostFixtureProfile>>>(emptyList())

    override fun observe(query: ConfigurationQuery): Flow<List<ConfigurationRecord<HostFixtureProfile>>> =
        records.asStateFlow()

    override suspend fun read(ref: ConfigurationRef<HostFixtureProfile>): HostFixtureProfile =
        decode(requireNotNull(context.storage.read(ref)) { "fixture record missing" })

    override suspend fun create(
        request: ConfigurationCreate<HostFixtureProfile>,
        attribution: HostConfigurationAttribution,
    ): ConfigurationCommitResult<HostFixtureProfile> {
        plugin.logger("$PLUGIN_ID.repository").info(
            "FIXTURE_REPOSITORY_CREATE origin=${attribution.origin};target=${request.target};state=${request.state}",
        )
        val bytes = Json.encodeToString(request.document).encodeToByteArray()
        val stage = context.storage.stage(typeId, null)
        return try {
            stage.sink.write(bytes, 0, bytes.size)
            when (val committed = stage.commit(
                ConfigurationPublication(
                    previous = null,
                    displayName = request.displayName,
                    target = request.target,
                    state = request.state,
                    origin = attribution.origin,
                    available = true,
                    verification = ConfigurationVerification.UNVERIFIED,
                    repositoryMetadata = null,
                ),
            )) {
                is ConfigurationStorageResult.Published -> {
                    @Suppress("UNCHECKED_CAST")
                    val ref = committed.ref as ConfigurationRef<HostFixtureProfile>
                    records.value = listOf(
                        ConfigurationRecord(
                            ref = ref,
                            origin = attribution.origin,
                            displayName = request.displayName,
                            available = true,
                            state = request.state,
                            target = request.target,
                        ),
                    )
                    ConfigurationCommitResult.Committed(ref, emptyList())
                }
                is ConfigurationStorageResult.Conflict -> ConfigurationCommitResult.Failed("CONFLICT", "unexpected create conflict")
                is ConfigurationStorageResult.Failed -> ConfigurationCommitResult.Failed(committed.code, "fixture storage failed")
            }
        } catch (error: Throwable) {
            ConfigurationCommitResult.Failed("FIXTURE_COMMIT", error.message ?: "fixture failure")
        } finally {
            stage.close()
        }
    }

    override suspend fun update(
        request: ConfigurationUpdate<HostFixtureProfile>,
        attribution: HostConfigurationAttribution,
    ): ConfigurationCommitResult<HostFixtureProfile> =
        ConfigurationCommitResult.Failed("UNUSED", "fixture update is outside this scenario")

    override suspend fun fork(
        ref: ConfigurationRef<HostFixtureProfile>,
        attribution: HostConfigurationAttribution,
    ): ConfigurationCommitResult<HostFixtureProfile> =
        ConfigurationCommitResult.Failed("UNUSED", "fixture fork is outside this scenario")

    override suspend fun delete(ref: ConfigurationRef<HostFixtureProfile>): ConfigurationDeleteResult =
        ConfigurationDeleteResult.Missing(ref)

    override suspend fun import(
        source: ConfigurationImportSource,
        attribution: HostConfigurationAttribution,
    ): ConfigurationImportResult<HostFixtureProfile> =
        ConfigurationImportResult.Failed("UNUSED", "fixture import is outside this scenario")

    override suspend fun export(
        ref: ConfigurationRef<HostFixtureProfile>,
        sink: ConfigurationExportSink,
    ): ConfigurationExportResult = ConfigurationExportResult.Failed("UNUSED", "fixture export is outside this scenario")

    override suspend fun resolve(request: ConfigurationSelectionRequest): ConfigurationSelectionResult<HostFixtureProfile> =
        when (request) {
            is ConfigurationSelectionRequest.Pinned -> records.value.singleOrNull { it.ref == request.ref }
                ?.let { ConfigurationSelectionResult.Selected(it.ref) }
                ?: ConfigurationSelectionResult.Blocked("FIXTURE_MISSING", "fixture reference is unavailable")
            is ConfigurationSelectionRequest.Auto -> ConfigurationSelectionResult.NoCandidate
        }

    override suspend fun setPreferred(
        request: ConfigurationPreferenceUpdate<HostFixtureProfile>,
    ): ConfigurationPreferenceResult<HostFixtureProfile> = ConfigurationPreferenceResult.Updated(request.expectedRevision + 1)

    override fun decode(snapshot: FrozenConfigurationSnapshot): HostFixtureProfile =
        Json.decodeFromString(snapshot.bytes.decodeToString())

    override fun encode(document: HostFixtureProfile, sink: ConfigurationBytesSink): ConfigurationEncodingResult {
        val bytes = Json.encodeToString(document).encodeToByteArray()
        sink.write(bytes, 0, bytes.size)
        return ConfigurationEncodingResult.Encoded
    }

    override fun close() {
        plugin.logger("$PLUGIN_ID.repository").info("FIXTURE_REPOSITORY_CLOSED closed")
    }
}
