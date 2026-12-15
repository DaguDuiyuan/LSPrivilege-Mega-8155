package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.RunHostSnapshot;

/** Synchronous snapshot response; snapshot exists only when code is OK. */
parcelable RunHostSnapshotReply {
    int code;
    @nullable RunHostSnapshot snapshot;
}
