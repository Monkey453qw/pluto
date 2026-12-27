package com.nuvio.app.core.ui

import com.nuvio.app.currentNuvioActivity

actual fun returnToYouTubeApp() {
    currentNuvioActivity?.finish()
}
