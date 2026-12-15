package org.lsposed.lsprivilege.run;

import android.os.ParcelFileDescriptor;

/** One physical input capability keyed by the descriptor's stable file id. */
parcelable RunExecutionInputParcel {
    String fileId;
    long byteCount;
    String sha256;
    ParcelFileDescriptor fd;
}
