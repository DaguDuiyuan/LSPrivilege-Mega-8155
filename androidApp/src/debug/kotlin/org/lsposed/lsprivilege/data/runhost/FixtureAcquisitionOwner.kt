package org.lsposed.lsprivilege.data.runhost

/** Tracks real debug-test acquisition resources until the Host fixture takes ownership. */
internal class FixtureAcquisitionOwner : AutoCloseable {
    internal class Entry(val close: () -> Unit, var released: Boolean = false)
    private val entries = mutableListOf<Entry>()
    private var transferred = false
    private var closed = false

    @Synchronized
    fun own(close: () -> Unit): Lease {
        check(!closed && !transferred)
        val entry = Entry(close)
        entries += entry
        return Lease(this, entry)
    }

    @Synchronized
    fun transfer(): AutoCloseable {
        check(!closed && !transferred)
        transferred = true
        val owned = entries.toList()
        entries.clear()
        return CloseStack(owned)
    }

    override fun close() {
        val pending = synchronized(this) {
            if (closed || transferred) return
            closed = true
            entries.toList().also { entries.clear() }
        }
        closeEntries(pending)
    }

    class Lease internal constructor(private val owner: FixtureAcquisitionOwner, private val entry: Entry) {
        fun release() = owner.release(entry)
        fun detach() = owner.detach(entry)
    }

    @Synchronized
    private fun release(entry: Entry) {
        if (entry.released) return
        entry.released = true
        entry.close()
    }

    @Synchronized
    private fun detach(entry: Entry) {
        if (entry.released) return
        entry.released = true
        entries.remove(entry)
    }

    private class CloseStack(private val entries: List<Entry>) : AutoCloseable {
        private var closed = false
        @Synchronized override fun close() {
            if (closed) return
            closed = true
            closeEntries(entries)
        }
    }

    private companion object {
        fun closeEntries(entries: List<Entry>) {
            var failure: Throwable? = null
            entries.asReversed().filterNot { it.released }.forEach { entry ->
                entry.released = true
                try {
                    entry.close()
                } catch (error: Throwable) {
                    if (failure == null) failure = error else failure?.addSuppressed(error)
                }
            }
            failure?.let { throw it }
        }
    }
}
