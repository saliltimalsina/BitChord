package com.music.bitchord.ui.prism

/**
 * Whether this is the Prism build (the glass redesign). The app module sets it
 * from BuildConfig.PRISM at startup; shared screens read it to rearrange
 * themselves. False everywhere else, including the desktop.
 */
object PrismMode {
    @Volatile
    var enabled: Boolean = false
}
