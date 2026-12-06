package com.ghostlock.app.run;

import com.ghostlock.app.run.RunExecutionInputParcel;

/** Physical-only H5 preparation request; operation invocation Q travels only over execution kRPC. */
parcelable RunExecutionPreparation {
    String runId;
    long generation;
    byte[] descriptor;
    List<RunExecutionInputParcel> inputs;
}
