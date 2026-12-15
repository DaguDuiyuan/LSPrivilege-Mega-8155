package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.ItemResultParcel;
import org.lsposed.lsprivilege.run.StageResultParcel;

/** Immutable RunHost lifecycle and six-layer result snapshot. */
parcelable RunHostSnapshot {
    String runId;
    long generation;
    int state;
    int lastCode;
    int runCapability;
    int diagnosticOutcome;
    StageResultParcel backendPrimitive;
    StageResultParcel scriptDispatch;
    List<ItemResultParcel> payloadItems;
    StageResultParcel payloadOverall;
    List<ItemResultParcel> finishItems;
    StageResultParcel finishOverall;
    StageResultParcel backendCleanup;
    int terminal;
}
