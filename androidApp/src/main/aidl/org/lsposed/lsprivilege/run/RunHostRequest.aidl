package org.lsposed.lsprivilege.run;

import android.os.ParcelFileDescriptor;
import org.lsposed.lsprivilege.run.FinishItemParcel;
import org.lsposed.lsprivilege.run.PayloadItemParcel;
import org.lsposed.lsprivilege.run.RunInputArtifactParcel;

/** Complete bounded typed request; capability is resolved from the authenticated catalog object. */
parcelable RunHostRequest {
    String runId;
    long generation;
    String backendKey;
    ParcelFileDescriptor pluginArchiveFd;
    String profileArtifactId;
    List<PayloadItemParcel> payloadItems;
    List<FinishItemParcel> finishItems;
    List<RunInputArtifactParcel> artifacts;
}
