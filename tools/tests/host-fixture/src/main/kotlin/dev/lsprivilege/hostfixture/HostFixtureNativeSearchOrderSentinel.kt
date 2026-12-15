package dev.lsprivilege.hostfixture

/** Initialized from the isolated module loader to observe worker native-path setup ordering. */
class HostFixtureNativeSearchOrderSentinel {
    companion object {
        @JvmField
        val registrationObserved: Boolean =
            System.getProperty("lsprivilege.test.native.search.path")?.startsWith("registered:") == true
    }
}
