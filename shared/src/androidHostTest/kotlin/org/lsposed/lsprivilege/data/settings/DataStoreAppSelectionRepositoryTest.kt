package org.lsposed.lsprivilege.data.settings

import androidx.datastore.core.DataStoreFactory
import org.lsposed.lsprivilege.domain.privilege.AttackExecutorKind
import org.lsposed.lsprivilege.domain.settings.AppSelection
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Ensures the combined selection aggregate preserves independent fields. */
class DataStoreAppSelectionRepositoryTest {
    @get:Rule
    val temporary = TemporaryFolder()

    /** The executor remains durable after backend selection was removed from this aggregate. */
    @Test
    fun independentFieldsPreserveEachOther() = runTest {
        val file = File(temporary.root, "selection.json")
        val fixture = fixture(file)
        fixture.repository.awaitInitial()
        val executor = fixture.repository.submit { it.copy(selectedExecutor = AttackExecutorKind.SHIZUKU) }
        executor.await()
        val result = fixture.repository.snapshot().await()
        assertEquals(AttackExecutorKind.SHIZUKU, result.selectedExecutor)
        fixture.close()

        val reopened = fixture(file)
        val persisted = reopened.repository.awaitInitial()
        assertEquals(AttackExecutorKind.SHIZUKU, persisted.selectedExecutor)
        reopened.close()
    }

    /** Existing app-selection files may contain retired backend fields; only executor is retained. */
    @Test
    fun retiredBackendFieldsAreIgnored() = runTest {
        val serializer = AppSelectionSerializer(AppSelection())
        val selection = serializer.readFrom(
            ByteArrayInputStream(
                """{"selectedExecutor":"APP","selectedBackendKey":"DIAGNOSE"}""".encodeToByteArray(),
            ),
        )
        assertEquals(AppSelection(AttackExecutorKind.APP), selection)
    }

    /** Creates one isolated selection store whose actor lifetime is explicit in the test. */
    private fun fixture(file: File): Fixture {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = DataStoreFactory.create(
            serializer = AppSelectionSerializer(AppSelection()),
            scope = scope,
            produceFile = { file },
        )
        return Fixture(DataStoreAppSelectionRepository(store, scope), scope)
    }

    /** Repository plus the application-like scope that owns its DataStore actor. */
    private data class Fixture(
        val repository: DataStoreAppSelectionRepository,
        val scope: CoroutineScope,
    ) {
        suspend fun close() {
            scope.cancel()
            scope.coroutineContext[Job]?.join()
        }
    }
}
