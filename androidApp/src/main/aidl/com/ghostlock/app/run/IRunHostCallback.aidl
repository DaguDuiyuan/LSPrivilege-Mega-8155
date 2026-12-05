package com.ghostlock.app.run;

import com.ghostlock.app.run.RunHostSnapshot;

/** Typed terminal notification; run logs use the dedicated KRPC call. */
oneway interface IRunHostCallback {
    void onTerminal(in RunHostSnapshot snapshot) = 1;
}
