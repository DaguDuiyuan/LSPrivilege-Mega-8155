package org.lsposed.lsprivilege.plugin.host.v2

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** One Host-owned exclusion boundary for package mutation, recovery, inventory and PluginSet retain. */
internal object PluginStoreTransactionLock {
    private val locks = ConcurrentHashMap<Path, ReentrantLock>()

    fun <T> withLock(root: Path, block: () -> T): T {
        val normalizedRoot = root.toAbsolutePath().normalize()
        val lock = locks.computeIfAbsent(normalizedRoot) { ReentrantLock() }
        return lock.withLock {
            Files.createDirectories(normalizedRoot)
            if (lock.holdCount > 1) {
                block()
            } else {
                FileChannel.open(
                    normalizedRoot.resolve("plugin-store.lock"),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                ).use { channel -> channel.lock().use { block() } }
            }
        }
    }
}
