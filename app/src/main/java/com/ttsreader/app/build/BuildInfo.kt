package com.ttsreader.app.build

import com.ttsreader.app.BuildConfig

/** What this APK was built with; shown in Settings so a signing problem is visible on the phone. */
object BuildInfo {
    val version: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val signing: String =
        if (BuildConfig.SHARED_SIGNING_KEY) "Signed with your key: updates keep the voice"
        else "Signed with a debug key: see README before updating"
}
