package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint;
import org.lsposed.lsprivilege.run.RunExecutionPreparation;

/** One-shot typed RunHost lifecycle contract shared by App and Shizuku transports. */
interface IRunHost {
    int requestClose(String runId, long generation) = 6;
    IRunHostKrpcEndpoint openKrpcEndpoint(String runId, long generation, IRunHostKrpcEndpoint appEndpoint) = 7;
    int prepareExecution(in RunExecutionPreparation preparation) = 8;
    void destroy() = 16777114;
}
