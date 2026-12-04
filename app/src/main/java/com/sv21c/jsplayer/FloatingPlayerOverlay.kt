package com.sv21c.jsplayer

import android.content.Context
import android.graphics.Color
import android.graphics.Point
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.media3.ui.PlayerView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/** User-consented, app-owned floating video window with a touch-seekable progress bar. */
internal class FloatingPlayerOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var videoFrame: FrameLayout? = null
    private var playerView: PlayerView? = null
    private var vlcSurfaceView: SurfaceView? = null
    private var seekBar: SeekBar? = null
    private var positionView: TextView? = null
    private var durationView: TextView? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var screenWidthPx = 0
    private var screenHeightPx = 0
    private var safeLeftInsetPx = 0
    private var safeTopInsetPx = 0
    private var safeRightInsetPx = 0
    private var safeBottomInsetPx = 0
    private var baseWindowWidthPx = 0
    private var maxWindowWidthPx = 0
    private var maxVideoHeightPx = 0
    private var resizeScale = 1f
    private var isDraggingSeek = false
    private var useVlc = false
    private var seekIntervalMs = 10_000L
    private var videoWidth = 16
    private var videoHeight = 9
    private var onOpenApp: (() -> Unit)? = null
    private var onClosePlayer: (() -> Unit)? = null

    val isShowing: Boolean get() = rootView != null

    private val updateProgress = object : Runnable {
        override fun run() {
            val duration = currentDuration()
            val position = currentPosition().coerceIn(0L, duration.takeIf { it > 0L } ?: Long.MAX_VALUE)
            if (!isDraggingSeek) {
                seekBar?.let { bar ->
                    bar.isEnabled = duration > 0L
                    bar.progress = if (duration > 0L) ((position * bar.max) / duration).toInt() else 0
                }
                positionView?.text = formatTime(position)
            }
            durationView?.text = formatTime(duration)
            mainHandler.postDelayed(this, 400L)
        }
    }

    fun show(
        useVlc: Boolean,
        title: String,
        seekSeconds: Int,
        videoWidth: Int,
        videoHeight: Int,
        onOpenApp: () -> Unit,
        onClosePlayer: () -> Unit
    ): Boolean {
        if (rootView != null) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Settings.canDrawOverlays(context)) return false
        if (PlayerSingleton.player == null || (useVlc && PlayerSingleton.vlcPlayer == null)) return false

        this.useVlc = useVlc
        this.seekIntervalMs = seekSeconds.coerceIn(1, 30) * 1_000L
        this.videoWidth = videoWidth.takeIf { it > 0 } ?: 16
        this.videoHeight = videoHeight.takeIf { it > 0 } ?: 9
        this.onOpenApp = onOpenApp
        this.onClosePlayer = onClosePlayer

        return try {
            val density = context.resources.displayMetrics.density
            fun dp(value: Int) = (value * density).toInt()
            // 오버레이의 x/y와 MotionEvent.rawX/rawY는 현재 화면 회전 기준 좌표를 사용합니다.
            // 서비스에서 maximumWindowMetrics를 쓰면 회전 전 가로 크기가 반환될 수 있어
            // 세로 화면에서 이동 가능 범위가 잘립니다. 실제 디스플레이 크기를 사용합니다.
            refreshScreenBounds()
            val availableWidth = (screenWidthPx - dp(24)).coerceAtLeast(dp(240))
            val minimumWidthPx = dp(168)
            baseWindowWidthPx = min((availableWidth * 0.476f).toInt(), dp(238))
                .coerceAtLeast(minimumWidthPx)
                .coerceAtMost(availableWidth)
            maxWindowWidthPx = min(availableWidth, dp(500)).coerceAtLeast(minimumWidthPx)
            maxVideoHeightPx = (screenHeightPx * 0.75f).toInt().coerceAtLeast(dp(200))
            val videoRatio = this.videoWidth.toFloat() / this.videoHeight
            val width = (baseWindowWidthPx * resizeScale).toInt()
                .coerceIn(minimumWidthPx, maxWindowWidthPx)
            val maxWidthForVideoHeight = (maxVideoHeightPx * videoRatio).toInt()
            val videoWidthPx = min(width, maxWidthForVideoHeight).coerceAtLeast(1)
            val videoHeightPx = min((videoWidthPx / videoRatio).toInt(), maxVideoHeightPx).coerceAtLeast(1)

            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBackground(0xF0191922.toInt(), 0)
                clipToOutline = true
                elevation = dp(12).toFloat()
                isFocusable = true
                isFocusableInTouchMode = true
            }

            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(3), dp(3), dp(3))
                background = roundedBackground(0xFF272733.toInt(), 0)
            }
            val titleView = TextView(context).apply {
                text = title.ifBlank { "플로팅 플레이어" }
                setTextColor(Color.WHITE)
                textSize = 14f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f)
            }
            val dragHandle = actionText("⠿", dp(30), dp(32)).apply {
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(32)).apply {
                    leftMargin = dp(1)
                    rightMargin = dp(1)
                }
                contentDescription = "플로팅 창 이동"
            }
            val appButton = actionText("앱", dp(30), dp(32)).apply {
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(32)).apply {
                    leftMargin = dp(1)
                    rightMargin = dp(1)
                }
                contentDescription = "앱으로 돌아가기"
                setOnClickListener { this@FloatingPlayerOverlay.onOpenApp?.invoke() }
            }
            val closeButton = actionText("×", dp(30), dp(32)).apply {
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(32)).apply {
                    leftMargin = dp(1)
                    rightMargin = dp(1)
                }
                contentDescription = "플로팅 플레이어 닫기"
                setOnClickListener { this@FloatingPlayerOverlay.onClosePlayer?.invoke() }
            }
            header.addView(titleView)
            header.addView(dragHandle)
            header.addView(appButton)
            header.addView(closeButton)
            root.addView(header, LinearLayout.LayoutParams(-1, dp(38)))
            titleView.setOnTouchListener(createWindowDragListener())

            val videoFrameView = FrameLayout(context).apply {
                setBackgroundColor(Color.BLACK)
                layoutParams = LinearLayout.LayoutParams(videoWidthPx, videoHeightPx)
            }
            if (useVlc) {
                val surface = SurfaceView(context)
                surface.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        PlayerSingleton.vlcPlayer?.onSurfaceReady(surface, width, height)
                    }
                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                })
                vlcSurfaceView = surface
                videoFrameView.addView(surface, FrameLayout.LayoutParams(-1, -1))
            } else {
                val mediaPlayerView = PlayerView(context).apply {
                    useController = false
                    keepScreenOn = true
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = PlayerSingleton.player
                    subtitleView?.let { subtitleView ->
                        // 작은 플로팅 창에서도 읽히도록 2배 크게 표시합니다.
                        val normalSizePx = videoHeightPx *
                            androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION *
                            SettingsStore.getSubtitleScale(context)
                        subtitleView.setFixedTextSize(
                            TypedValue.COMPLEX_UNIT_PX,
                            ((normalSizePx + 2f) * 2f).coerceAtLeast(16f)
                        )
                    }
                }
                playerView = mediaPlayerView
                videoFrameView.addView(mediaPlayerView, FrameLayout.LayoutParams(-1, -1))
            }
            // 재생 영상 위 어디서나 창을 끌 수 있게 합니다. 영상 자체에는 별도 터치 제어가
            // 없고, 우하단 리사이즈 핸들은 이 레이어 뒤가 아니라 위에 배치됩니다.
            val videoDragSurface = View(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setOnTouchListener(createWindowDragListener())
            }
            videoFrameView.addView(videoDragSurface, FrameLayout.LayoutParams(-1, -1))
            val resizeHandle = FrameLayout(context).apply {
                contentDescription = "플로팅 창 크기 조절"
                // 보이는 삼각형 배경은 16dp로 절반 축소하고, 바깥 32dp 영역은 그대로 터치 가능하게 둡니다.
                setOnTouchListener(createWindowResizeListener(videoRatio))
                addView(
                    TextView(context).apply {
                        text = "◢"
                        setTextColor(Color.WHITE)
                        textSize = 8f
                        gravity = Gravity.CENTER
                        background = roundedBackground(0xAA272733.toInt(), 0)
                    },
                    FrameLayout.LayoutParams(dp(16), dp(16), Gravity.BOTTOM or Gravity.END)
                )
            }
            videoFrameView.addView(
                resizeHandle,
                FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END)
            )
            videoFrame = videoFrameView
            root.addView(videoFrameView)

            val progressRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(1), dp(6), dp(1))
                layoutParams = LinearLayout.LayoutParams(-1, dp(26))
            }
            positionView = TextView(context).apply {
                text = "00:00"
                setTextColor(Color.WHITE)
                textSize = 14f
                isSingleLine = true
                maxLines = 1
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    leftMargin = dp(2)
                    rightMargin = dp(4)
                }
            }
            val bar = SeekBar(context).apply {
                max = 10_000
                progressTintList = android.content.res.ColorStateList.valueOf(0xFFB876FF.toInt())
                thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x66888888)
                layoutParams = LinearLayout.LayoutParams(0, dp(20), 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(seekBar: SeekBar) { isDraggingSeek = true }
                    override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                        if (fromUser) {
                            val duration = currentDuration()
                            positionView?.text = formatTime(duration * progress / seekBar.max.coerceAtLeast(1))
                        }
                    }
                    override fun onStopTrackingTouch(seekBar: SeekBar) {
                        val duration = currentDuration()
                        if (duration > 0L) seekTo(duration * seekBar.progress / seekBar.max.coerceAtLeast(1))
                        isDraggingSeek = false
                    }
                })
            }
            durationView = TextView(context).apply {
                text = "00:00"
                setTextColor(Color.WHITE)
                textSize = 14f
                isSingleLine = true
                maxLines = 1
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    leftMargin = dp(4)
                    rightMargin = dp(2)
                }
            }
            progressRow.addView(positionView)
            seekBar = bar
            progressRow.addView(bar)
            progressRow.addView(durationView)
            root.addView(progressRow)

            val controls = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, dp(8), dp(4))
                layoutParams = LinearLayout.LayoutParams(-1, dp(26))
            }
            fun weightedControl(label: String): TextView = actionText(label, 0, 20).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(20), 1f).apply {
                    val margin = dp(3)
                    leftMargin = margin
                    rightMargin = margin
                }
            }
            val back = weightedControl("−${seekSeconds}s")
            val playPause = weightedControl(if (isPlaying()) "Ⅱ" else "▶")
            val forward = weightedControl("+${seekSeconds}s")
            back.setOnClickListener { seekTo((currentPosition() - this.seekIntervalMs).coerceAtLeast(0L)) }
            playPause.setOnClickListener {
                togglePlayback()
                playPause.text = if (isPlaying()) "Ⅱ" else "▶"
            }
            forward.setOnClickListener {
                val duration = currentDuration()
                val target = currentPosition() + this.seekIntervalMs
                seekTo(if (duration > 0L) min(target, duration) else target)
            }
            controls.addView(back)
            controls.addView(playPause)
            controls.addView(forward)
            root.addView(controls)

            val params = WindowManager.LayoutParams(
                videoWidthPx,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                val margin = dp(12)
                x = (screenWidthPx - videoWidthPx - safeRightInsetPx - margin).coerceAtLeast(safeLeftInsetPx)
                val expectedHeight = videoHeightPx + dp(38 + 22 + 26)
                y = (screenHeightPx - expectedHeight - safeBottomInsetPx - margin).coerceAtLeast(safeTopInsetPx)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) setTitle("SVC Player PIP 재생")
            }
            windowParams = params
            rootView = root
            val initialPositionListener = object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    view: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int
                ) {
                    root.removeOnLayoutChangeListener(this)
                    refreshScreenBounds(root)
                    windowParams?.let { currentParams ->
                        val margin = dp(12)
                        currentParams.x = (screenWidthPx - root.width - safeRightInsetPx - margin).coerceAtLeast(safeLeftInsetPx)
                        currentParams.y = (screenHeightPx - root.height - safeBottomInsetPx - margin).coerceAtLeast(safeTopInsetPx)
                        clampWindowPosition(currentParams)
                        try { windowManager.updateViewLayout(root, currentParams) } catch (_: Exception) {}
                        Log.i(TAG, "플로팅 플레이어 최초 위치: x=${currentParams.x}, y=${currentParams.y}, 화면=${screenWidthPx}x${screenHeightPx}, 하단안전영역=${safeBottomInsetPx}, 창=${root.width}x${root.height}")
                    }
                }
            }
            root.addOnLayoutChangeListener(initialPositionListener)
            windowManager.addView(root, params)
            // 제목, 상단 빈 영역, 이동 아이콘 모두에서 같은 이동 동작을 제공합니다.
            header.setOnTouchListener(createWindowDragListener())
            dragHandle.setOnTouchListener(createWindowDragListener())
            mainHandler.removeCallbacks(updateProgress)
            mainHandler.post(updateProgress)
            Log.i(TAG, "플로팅 플레이어 표시: ${videoWidthPx}x${videoHeightPx}, VLC=$useVlc")
            true
        } catch (e: Exception) {
            Log.e(TAG, "플로팅 플레이어 창 표시 실패", e)
            hide(restoreActivitySurface = false)
            false
        }
    }

    fun hide(restoreActivitySurface: Boolean) {
        mainHandler.removeCallbacks(updateProgress)
        rootView?.let { view ->
            try { windowManager.removeView(view) } catch (_: Exception) {}
        }
        rootView = null
        if (playerView != null) {
            playerView?.player = null
            playerView = null
        }
        videoFrame = null
        vlcSurfaceView = null
        seekBar = null
        positionView = null
        durationView = null
        windowParams = null
        if (restoreActivitySurface) restoreActivityVideoOutput()
        PlayerSingleton.isFloatingPlayerActive = false
    }

    /**
     * 오버레이 위치와 터치 좌표가 사용하는, 현재 회전 방향의 실제 화면 크기를 갱신합니다.
     * 서비스 컨텍스트의 maximumWindowMetrics는 일부 기기에서 자연 방향 크기를 반환합니다.
     */
    private fun refreshScreenBounds(view: View? = rootView) {
        val realSize = Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealSize(realSize)
        val isPortrait = context.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        // 일부 제조사/서비스 컨텍스트는 getRealSize도 자연 방향 크기를 돌려줍니다.
        // 현재 리소스 구성의 방향과 대조해 창 좌표계와 터치 좌표계를 반드시 맞춥니다.
        val isNaturalDirection = realSize.x >= realSize.y
        screenWidthPx = when {
            isPortrait && isNaturalDirection -> realSize.y
            !isPortrait && !isNaturalDirection -> realSize.y
            else -> realSize.x
        }
        screenHeightPx = when {
            isPortrait && isNaturalDirection -> realSize.x
            !isPortrait && !isNaturalDirection -> realSize.x
            else -> realSize.y
        }

        safeLeftInsetPx = 0
        safeTopInsetPx = 0
        safeRightInsetPx = 0
        safeBottomInsetPx = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view?.rootWindowInsets?.let { insets ->
                val safeInsets = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                safeLeftInsetPx = safeInsets.left
                safeTopInsetPx = safeInsets.top
                safeRightInsetPx = safeInsets.right
                safeBottomInsetPx = safeInsets.bottom
            }
        }
        Log.d(TAG, "플로팅 화면 좌표계: ${screenWidthPx}x${screenHeightPx}, portrait=$isPortrait")
    }

    private fun restoreActivityVideoOutput() {
        if (useVlc) {
            val surface = PlayerSingleton.activityVlcSurface
            val width = PlayerSingleton.activityVlcSurfaceWidth
            val height = PlayerSingleton.activityVlcSurfaceHeight
            if (surface != null && surface.holder.surface?.isValid == true && width > 0 && height > 0) {
                PlayerSingleton.vlcPlayer?.onSurfaceReady(surface, width, height)
            }
        } else {
            val player = PlayerSingleton.player
            PlayerSingleton.activityPlayerView?.let { view ->
                view.player = null
                view.player = player
            }
        }
    }

    private fun createWindowDragListener(): View.OnTouchListener {
        var startRawX = 0f
        var startRawY = 0f
        var startX = 0
        var startY = 0
        return View.OnTouchListener { _, event ->
            val params = windowParams ?: return@OnTouchListener false
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    refreshScreenBounds(rootView)
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    Log.d(TAG, "플로팅 플레이어 이동 시작: x=$startX, y=$startY, 터치=${startRawX.toInt()},${startRawY.toInt()}")
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - startRawX).toInt()
                    params.y = startY + (event.rawY - startRawY).toInt()
                    clampWindowPosition(params)
                    val root = rootView ?: return@OnTouchListener false
                    try {
                        windowManager.updateViewLayout(root, params)
                    } catch (e: Exception) {
                        Log.e(TAG, "플로팅 플레이어 이동 실패: x=${params.x}, y=${params.y}, 화면=${screenWidthPx}x${screenHeightPx}", e)
                    }
                    true
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    val maxY = (screenHeightPx - safeBottomInsetPx - (rootView?.height ?: 0)).coerceAtLeast(safeTopInsetPx)
                    val maxX = (screenWidthPx - safeRightInsetPx - (rootView?.width ?: 0)).coerceAtLeast(safeLeftInsetPx)
                    Log.i(TAG, "플로팅 플레이어 이동 완료: x=${params.x}, y=${params.y}, 최대X=$maxX, 최대Y=$maxY, 화면=${screenWidthPx}x${screenHeightPx}, 하단안전영역=${safeBottomInsetPx}, 창=${rootView?.width}x${rootView?.height}")
                    true
                }
                else -> true
            }
        }
    }

    private fun createWindowResizeListener(videoRatio: Float): View.OnTouchListener {
        var startRawX = 0f
        var startRawY = 0f
        var startWidth = 0
        return View.OnTouchListener { _, event ->
            val params = windowParams ?: return@OnTouchListener false
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startWidth = videoFrame?.width?.takeIf { it > 0 } ?: params.width
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val density = context.resources.displayMetrics.density
                    val minimumWidthPx = (168 * density).toInt()
                    val deltaX = event.rawX - startRawX
                    val deltaYAsWidth = (event.rawY - startRawY) * videoRatio
                    val touchSlop = 8 * density
                    val widthDelta = when {
                        abs(deltaX) < touchSlop -> deltaYAsWidth
                        abs(deltaYAsWidth) < touchSlop -> deltaX
                        else -> (deltaX + deltaYAsWidth) / 2f
                    }
                    val requestedWidth = startWidth + widthDelta.toInt()
                    val maxWidthForHeight = (maxVideoHeightPx * videoRatio).toInt()
                    val allowedMaximum = min(maxWindowWidthPx, maxWidthForHeight).coerceAtLeast(minimumWidthPx)
                    val allowedMinimum = min(minimumWidthPx, allowedMaximum)
                    val newWidth = requestedWidth.coerceIn(allowedMinimum, allowedMaximum)
                    val newHeight = (newWidth / videoRatio).toInt().coerceAtLeast(1)

                    val frame = videoFrame ?: return@OnTouchListener false
                    frame.layoutParams = (frame.layoutParams as LinearLayout.LayoutParams).apply {
                        width = newWidth
                        height = newHeight
                    }
                    params.width = newWidth
                    baseWindowWidthPx = baseWindowWidthPx.coerceAtLeast(1)
                    resizeScale = newWidth.toFloat() / baseWindowWidthPx
                    clampWindowPosition(params)
                    try { windowManager.updateViewLayout(rootView, params) } catch (_: Exception) {}
                    true
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    rootView?.post {
                        windowParams?.let { currentParams ->
                            clampWindowPosition(currentParams)
                            try { windowManager.updateViewLayout(rootView, currentParams) } catch (_: Exception) {}
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }

    private fun clampWindowPosition(params: WindowManager.LayoutParams) {
        val view = rootView
        val width = view?.width?.takeIf { it > 0 } ?: params.width
        val height = view?.height?.takeIf { it > 0 } ?: (screenHeightPx / 2)
        val maxX = (screenWidthPx - safeRightInsetPx - width).coerceAtLeast(safeLeftInsetPx)
        val maxY = (screenHeightPx - safeBottomInsetPx - height).coerceAtLeast(safeTopInsetPx)
        params.x = params.x.coerceIn(safeLeftInsetPx, maxX)
        params.y = params.y.coerceIn(safeTopInsetPx, maxY)
    }

    private fun currentPosition(): Long = if (useVlc) {
        PlayerSingleton.vlcPlayer?.getCurrentPosition()?.coerceAtLeast(0L) ?: 0L
    } else {
        PlayerSingleton.player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    }

    private fun currentDuration(): Long = if (useVlc) {
        PlayerSingleton.vlcPlayer?.getDuration()?.coerceAtLeast(0L) ?: 0L
    } else {
        PlayerSingleton.player?.duration?.takeIf { it > 0L } ?: 0L
    }

    private fun seekTo(positionMs: Long) {
        if (useVlc) PlayerSingleton.vlcPlayer?.seekTo(positionMs)
        else PlayerSingleton.player?.seekTo(positionMs)
    }

    private fun isPlaying(): Boolean = if (useVlc) {
        PlayerSingleton.vlcPlayer?.isPlaying() == true
    } else {
        PlayerSingleton.player?.isPlaying == true
    }

    private fun togglePlayback() {
        if (useVlc) {
            val vlc = PlayerSingleton.vlcPlayer ?: return
            if (vlc.isPlaying()) vlc.pause() else vlc.resume()
        } else {
            val player = PlayerSingleton.player ?: return
            if (player.isPlaying) player.pause() else player.play()
        }
    }

    private fun actionText(text: String, width: Int, height: Int): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 12f
        gravity = Gravity.CENTER
        background = roundedBackground(0xFF383844.toInt(), (height / 2).coerceAtLeast(12))
        isFocusable = true
        isClickable = true
        layoutParams = LinearLayout.LayoutParams(width, height).apply {
            val margin = (context.resources.displayMetrics.density * 4).toInt()
            leftMargin = margin
            rightMargin = margin
        }
    }

    private fun roundedBackground(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.resources.displayMetrics.density * radiusDp
    }

    private fun formatTime(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1_000L).coerceAtLeast(0L)
        val seconds = totalSeconds % 60
        val minutes = totalSeconds / 60 % 60
        val hours = totalSeconds / 3_600
        return if (hours > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        else String.format(Locale.getDefault(), "%02d:%02d", totalSeconds / 60, seconds)
    }

    companion object {
        private const val TAG = "FloatingPlayer"
    }
}
