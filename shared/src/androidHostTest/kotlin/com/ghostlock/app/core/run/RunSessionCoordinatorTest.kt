package com.ghostlock.app.core.run

import com.ghostlock.app.core.log.RunSessionProjection
import com.ghostlock.app.domain.run.RunSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies execution state projection remains synchronous and independent of output workers. */
class RunSessionCoordinatorTest {
    @Test
    fun executionTerminalProjectsWithoutWaitingForLogOutputs() {
        val projection = RunSessionProjection()

        projection.projectExecution(RunSessionPhase.Done, null)

        assertEquals(RunSessionPhase.Done, projection.state.value.phase)
    }
}
