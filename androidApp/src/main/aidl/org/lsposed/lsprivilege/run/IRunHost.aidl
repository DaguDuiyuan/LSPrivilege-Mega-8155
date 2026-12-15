package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.IRunHostCallback;
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint;
import org.lsposed.lsprivilege.run.RunHostRequest;
import org.lsposed.lsprivilege.run.RunHostSnapshotReply;
import org.lsposed.lsprivilege.run.RunExecutionPreparation;

/** One-shot typed RunHost lifecycle contract shared by App and Shizuku transports. */
interface IRunHost {
    int setCallback(String runId, long generation, IRunHostCallback callback) = 1;
    int prepare(in RunHostRequest request) = 2;
    int start(String runId, long generation) = 3;
    RunHostSnapshotReply getSnapshot(String runId, long generation) = 4;
    int cancel(String runId, long generation) = 5;
    int requestClose(String runId, long generation) = 6;
    IRunHostKrpcEndpoint openKrpcEndpoint(String runId, long generation, IRunHostKrpcEndpoint appEndpoint) = 7;
    int prepareExecution(in RunExecutionPreparation preparation) = 8;
    void destroy() = 16777114;
}
