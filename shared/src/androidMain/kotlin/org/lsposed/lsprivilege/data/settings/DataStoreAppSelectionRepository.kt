package org.lsposed.lsprivilege.data.settings

import android.content.Context
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import org.lsposed.lsprivilege.domain.settings.AppSelection
import org.lsposed.lsprivilege.domain.settings.AppSelectionPort
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Main-process typed DataStore owner for the selected executor. */
class DataStoreAppSelectionRepository constructor(
    dataStore: DataStore<AppSelection>,
    scope: CoroutineScope,
) : AppSelectionPort {
    private val mutableSelection = MutableStateFlow(AppSelection())
    private val commits = DataStoreCommitTracker(dataStore, scope) { value ->
        mutableSelection.value = value
    }

    override val selection: StateFlow<AppSelection> = mutableSelection.asStateFlow()

    /** Submits one field-local transform without replacing unrelated selection state. */
    override fun submit(transform: (AppSelection) -> AppSelection): Deferred<AppSelection> =
        commits.submit(transform)

    /** Seeds the committed projection before privilege initialization. */
    override suspend fun awaitInitial(): AppSelection = commits.awaitInitial()

    /** Queues an immutable actor-cutoff snapshot. */
    override fun snapshot(): Deferred<AppSelection> = commits.snapshot()

    companion object {
        private const val FILE_NAME = "app-selection.json"
        private const val TAG = "LSPrivilegeDataStore"

        /** Creates the sole application-selection DataStore. */
        fun create(context: Context, scope: CoroutineScope): DataStoreAppSelectionRepository {
            val defaultValue = AppSelection()
            return DataStoreAppSelectionRepository(
                dataStore = DataStoreFactory.create(
                    serializer = AppSelectionSerializer(defaultValue),
                    corruptionHandler = ReplaceFileCorruptionHandler { problem ->
                        Log4jRuntime.getLogger("lsprivilege.settings.app-selection")
                            .error("application executor selection was corrupt; using defaults", problem)
                        AppSelection()
                    },
                    scope = scope,
                    produceFile = { context.applicationContext.dataStoreFile(FILE_NAME) },
                ),
                scope = scope,
            )
        }
    }
}

/** Reads the executor while accepting and discarding retired backend-selection fields. */
internal class AppSelectionSerializer(
    override val defaultValue: AppSelection,
) : Serializer<AppSelection> {
    override suspend fun readFrom(input: InputStream): AppSelection = try {
        val parsed = JSON.parseToJsonElement(input.readBytes().decodeToString()) as? JsonObject
            ?: throw IllegalArgumentException("application selection must be a JSON object")
        val executorOnly = JsonObject(parsed.filterKeys { it == "selectedExecutor" })
        JSON.decodeFromJsonElement(AppSelection.serializer(), executorOnly)
    } catch (problem: CorruptionException) {
        throw problem
    } catch (problem: SerializationException) {
        throw CorruptionException("application selection JSON is malformed", problem)
    } catch (problem: IllegalArgumentException) {
        throw CorruptionException("application selection violates its domain contract", problem)
    }

    override suspend fun writeTo(t: AppSelection, output: OutputStream) {
        output.write(JSON.encodeToString(AppSelection.serializer(), t).encodeToByteArray())
    }

    private companion object {
        val JSON = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
            explicitNulls = true
            isLenient = false
            allowSpecialFloatingPointValues = false
        }
    }
}
