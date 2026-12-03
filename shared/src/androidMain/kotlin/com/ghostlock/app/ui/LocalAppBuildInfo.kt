package com.ghostlock.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.ghostlock.app.AppBuildInfo

/** APK identity supplied at the Android UI entry and shared with presentation adapters. */
val LocalAppBuildInfo = staticCompositionLocalOf<AppBuildInfo> {
    error("LocalAppBuildInfo was not provided by the application UI entry")
}
