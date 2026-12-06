package dev.ghostlock.hostfixture

/** Initialized from the isolated module loader to observe worker native-path setup ordering. */
class HostFixtureNativeSearchOrderSentinel {
    companion object {
        @JvmField
        val registrationObserved: Boolean =
            System.getProperty("ghostlock.test.native.search.path")?.startsWith("registered:") == true
    }
}
