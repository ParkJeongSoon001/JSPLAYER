package com.sv21c.jsplayer

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import java.lang.ref.WeakReference

object PlayerSingleton {
    var player: ExoPlayer? = null
    var mediaSession: MediaSession? = null
    var vlcPlayer: VlcPlayerWrapper? = null
    var isVlcActive: Boolean = false
    @Volatile var isFloatingPlayerActive: Boolean = false

    // Activity renderer references are held weakly so a destroyed Activity/View tree can never leak
    // while the floating player service remains alive in the background.
    private var activityPlayerViewRef: WeakReference<androidx.media3.ui.PlayerView>? = null
    private var activityVlcSurfaceRef: WeakReference<android.view.SurfaceView>? = null

    var activityPlayerView: androidx.media3.ui.PlayerView?
        get() = activityPlayerViewRef?.get()
        set(value) {
            activityPlayerViewRef = value?.let { WeakReference(it) }
        }

    var activityVlcSurface: android.view.SurfaceView?
        get() = activityVlcSurfaceRef?.get()
        set(value) {
            activityVlcSurfaceRef = value?.let { WeakReference(it) }
        }

    var activityVlcSurfaceWidth: Int = 0
    var activityVlcSurfaceHeight: Int = 0

    fun clearActivityViews() {
        activityPlayerViewRef = null
        activityVlcSurfaceRef = null
        activityVlcSurfaceWidth = 0
        activityVlcSurfaceHeight = 0
    }
}
