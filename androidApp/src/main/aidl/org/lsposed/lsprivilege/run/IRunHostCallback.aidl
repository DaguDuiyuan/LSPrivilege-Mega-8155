package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.RunHostSnapshot;

/** Typed terminal notification; run logs use the dedicated KRPC call. */
oneway interface IRunHostCallback {
    void onTerminal(in RunHostSnapshot snapshot) = 1;
}
