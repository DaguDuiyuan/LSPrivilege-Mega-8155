package org.lsposed.lsprivilege

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Locks the exact main-process owner predicate used before any DataStore is constructed. */
class LSPrivilegeProcessOwnerTest {
    @Test
    fun onlyExactPackageProcessOwnsUiContainer() {
        assertTrue(LSPrivilegeApp.isMainApplicationProcess("org.lsposed.lsprivilege", "org.lsposed.lsprivilege"))
        assertFalse(LSPrivilegeApp.isMainApplicationProcess("org.lsposed.lsprivilege:flowhost", "org.lsposed.lsprivilege"))
        assertFalse(LSPrivilegeApp.isMainApplicationProcess(null, "org.lsposed.lsprivilege"))
    }
}
