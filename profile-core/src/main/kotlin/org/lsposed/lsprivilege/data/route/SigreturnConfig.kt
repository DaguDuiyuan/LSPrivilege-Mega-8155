package org.lsposed.lsprivilege.data.route

data class SigreturnConfig(
    val vregsOff: UInt?,
    val stampLen: UInt?,
    val taskWordOff: UInt?,
    val lockWordOff: UInt?,
) : RouteConfig {
    override fun entries(): List<Pair<String, ULong>> = buildList {
        vregsOff?.let { add("vregs_off" to it.toULong()) }
        stampLen?.let { add("stamp_len" to it.toULong()) }
        taskWordOff?.let { add("task_word_off" to it.toULong()) }
        lockWordOff?.let { add("lock_word_off" to it.toULong()) }
    }

    override fun apply(key: String, value: ULong): RouteConfig = when (key) {
        "vregs_off" -> copy(vregsOff = value.toUInt())
        "stamp_len" -> copy(stampLen = value.toUInt())
        "task_word_off" -> copy(taskWordOff = value.toUInt())
        "lock_word_off" -> copy(lockWordOff = value.toUInt())
        else -> this
    }

    companion object {
        val EMPTY = SigreturnConfig(null, null, null, null)

        fun from(value: (String) -> Long?): SigreturnConfig = SigreturnConfig(
            vregsOff = value("sigreturn.vregs_off")?.toUInt(),
            stampLen = value("sigreturn.stamp_len")?.toUInt(),
            taskWordOff = value("sigreturn.task_word_off")?.toUInt(),
            lockWordOff = value("sigreturn.lock_word_off")?.toUInt(),
        )
    }
}
