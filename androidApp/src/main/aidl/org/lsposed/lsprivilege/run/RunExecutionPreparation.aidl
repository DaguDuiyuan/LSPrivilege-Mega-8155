package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.RunExecutionInputParcel;

/** Physical-only H5 preparation request; operation invocation Q travels only over execution kRPC. */
parcelable RunExecutionPreparation {
    String runId;
    long generation;
    byte[] descriptor;
    List<RunExecutionInputParcel> inputs;
}
