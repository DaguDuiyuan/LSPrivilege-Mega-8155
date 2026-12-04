package com.ghostlock.app.data.runhost

import android.content.Context
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.core.runhost.RunHostEventSink
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostRequestModel
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.core.runhost.RunHostController
import com.ghostlock.app.data.run.AndroidRunWorkspace
import com.ghostlock.app.data.runhost.host.AndroidRunHostEnvironment
import com.ghostlock.app.data.runhost.host.AndroidRunHostPreparationAdapter
import com.ghostlock.app.data.runhost.host.RunHostRole
import com.ghostlock.app.domain.run.LogDraft

/** Narrow callback contract for one host session. */
interface RunHostEvents {
    fun onLog(identity: RunHostIdentity, sequence: Long, draft: LogDraft): Boolean

    fun onTerminal(snapshot: RunHostSnapshotModel): Boolean
}

/** Immutable snapshot result with the stable OK/non-null invariant. */
data class RunHostSessionSnapshotReply(
    val code: RunHostCode,
    val snapshot: RunHostSnapshotModel?,
) {
    init {
        require((code == RunHostCode.OK) == (snapshot != null)) {
            "snapshot must exist exactly for an OK result"
        }
    }
}

/** Public host-process boundary; controller, materializer and role-specific details remain internal. */
interface RunHostSession {
    fun setCallback(identity: RunHostIdentity, events: RunHostEvents): RunHostCode

    fun prepare(
        model: RunHostRequestModel,
        duplicateDescriptors: () -> OwnedRunHostRequestDescriptors,
    ): RunHostCode

    fun start(identity: RunHostIdentity): RunHostCode

    fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply

    fun cancel(identity: RunHostIdentity): RunHostCode

    fun requestClose(identity: RunHostIdentity): RunHostCode

    fun frameworkDestroyAuthorized(): Boolean

    companion object {
        /** Creates the app-UID session and resolves Context/UID at each preparation. */
        fun forApp(contextProvider: () -> Context?): RunHostSession =
            AndroidRunHostSession(RunHostRole.APP, contextProvider)

        /** Creates the Shizuku shell-UID session and resolves Context/UID at each preparation. */
        fun forShizukuShell(contextProvider: () -> Context?): RunHostSession =
            AndroidRunHostSession(RunHostRole.SHIZUKU_SHELL, contextProvider)
    }
}

/** One internal implementation owns controller and Android preparation adapter together. */
private class AndroidRunHostSession(
    role: RunHostRole,
    contextProvider: () -> Context?,
) : RunHostSession {
    private val controller = RunHostController()
    private val preparation = AndroidRunHostPreparationAdapter(
        role = role,
        hostEnvironment = {
            contextProvider()?.let { context ->
                AndroidRunHostEnvironment(
                    applicationUid = context.applicationInfo.uid,
                    createWorkspace = { identity, backendKey ->
                        when (role) {
                            RunHostRole.APP -> AndroidRunWorkspace.createApp(context, identity, backendKey)
                            RunHostRole.SHIZUKU_SHELL -> AndroidRunWorkspace.createShizukuShell(
                                context.packageName,
                                identity,
                                backendKey,
                            )
                        }
                    },
                )
            }
        },
    )

    override fun setCallback(identity: RunHostIdentity, events: RunHostEvents): RunHostCode =
        controller.setCallback(identity, object : RunHostEventSink {
            override fun publishLog(
                identity: RunHostIdentity,
                sequence: Long,
                draft: LogDraft,
            ): Boolean = events.onLog(identity, sequence, draft)

            override fun publishTerminal(snapshot: RunHostSnapshotModel): Boolean =
                events.onTerminal(snapshot)
        })

    override fun prepare(
        model: RunHostRequestModel,
        duplicateDescriptors: () -> OwnedRunHostRequestDescriptors,
    ): RunHostCode = controller.prepare(model) { normalized, identity ->
        preparation.materialize(normalized, identity, duplicateDescriptors)
    }

    override fun start(identity: RunHostIdentity): RunHostCode = controller.start(identity)

    override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply =
        controller.snapshot(identity).let { RunHostSessionSnapshotReply(it.code, it.snapshot) }

    override fun cancel(identity: RunHostIdentity): RunHostCode = controller.cancel(identity)

    override fun requestClose(identity: RunHostIdentity): RunHostCode = controller.requestClose(identity)

    override fun frameworkDestroyAuthorized(): Boolean = controller.frameworkDestroyAuthorized()
}
