package com.sv21c.jsplayer

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.SurfaceView
import kotlinx.coroutines.*
import org.videolan.libvlc.interfaces.IVLCVout
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

/**
 * VLC LibVLC(LGPL 2.1) 기반 레거시 비디오 플레이어 래퍼.
 *
 * 사용 대상:
 *  - AVI 컨테이너 + Xvid/DivX (video/mp4v-es) 포맷
 *  - Jellyfin FFmpeg(오디오 전용)와 Android 기본 디코더가 모두 실패하는 레거시 파일
 */
class VlcPlayerWrapper(private val context: Context) {
    var isAssSubtitleActive: Boolean = false
    @Volatile var isEmbeddedSubtitleActive: Boolean = false

    companion object {
        private const val TAG = "ExoPlayer_Debug"
        // Family name embedded in assets/fonts/NanumGothic.otf.  ASS font
        // names are normalized to this family so libass can select the
        // standalone Hangul face directly instead of falling back to TCL's
        // NotoSansCJK TTC face 0.
        private const val LIBASS_HANGUL_FONT_FAMILY = "NanumGothicOTF"
    }

    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isInitialized = false
    private var pendingUri: Uri? = null
    private var pendingPositionMs: Long = 0L
    private var pendingSubtitleUri: Uri? = null
    @Volatile private var pendingSubtitleDelayMs: Long = 0L
    private var hasStartedPlayback = false

    // ── 위치 캐시: release 후에도 마지막 위치/재생시간 유지 ──
    private var cachedPosition: Long = 0L
    private var cachedDuration: Long = 0L
    private var pendingSpeed: Float = 1.0f

    // ── Surface 참조 캐싱 (prepare/surfaceChanged 타이밍 경합 방지) ──
    private var lastSurfaceView: SurfaceView? = null
    private var lastSurfaceWidth: Int = 0
    private var lastSurfaceHeight: Int = 0

    var onPlayingChanged: ((Boolean) -> Unit)? = null
    var onPlaybackEnded: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    /** LibVLC 초기화 (lazy — 실제로 재생할 때만 호출됨) */
    fun initialize() {
        if (isInitialized) return
        
        val fontPath = prepareFontFile()
        val baseOptions = arrayListOf(
            "--network-caching=1500",
            "--file-caching=500",
            "--verbose=2",
            "--no-drop-late-frames",
            "--no-skip-frames",
            "--no-sub-autodetect-file"
        )
        
        // 1차 시도: 폰트 설정 포함해서 시도
        val optionsWithFont = ArrayList(baseOptions)
        if (fontPath != null) {
            optionsWithFont.add("--freetype-font=$fontPath")
            // libass does not use --freetype-font as its ASS font database.
            // Register the directory so Android's libass can discover the
            // copied Hangul-capable font through ssa-fontsdir.
            val fontDir = java.io.File(fontPath).parentFile?.absolutePath
            if (!fontDir.isNullOrEmpty()) {
                optionsWithFont.add("--ssa-fontsdir=$fontDir")
            }
        }
        
        try {
            Log.i(TAG, "VLC LibVLC 1차 초기화 시도 (옵션 개수: ${optionsWithFont.size})")
            libVLC = LibVLC(context, optionsWithFont)
            isInitialized = true
            Log.i(TAG, "✅ VLC LibVLC 1차 초기화 성공 (LGPL 2.1)")
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ VLC LibVLC 1차 초기화 실패 (폰트 제외하고 2차 시도): ${e.message}")
            try {
                Log.i(TAG, "VLC LibVLC 2차 초기화 시도 (폰트 옵션 제외)")
                libVLC = LibVLC(context, baseOptions)
                isInitialized = true
                Log.i(TAG, "✅ VLC LibVLC 2차 초기화 성공 (LGPL 2.1)")
            } catch (e2: Exception) {
                // 3차 시도: 아예 옵션 없이 기본값으로 시도
                try {
                    Log.i(TAG, "VLC LibVLC 3차 초기화 시도 (옵션 없음)")
                    libVLC = LibVLC(context)
                    isInitialized = true
                    Log.i(TAG, "✅ VLC LibVLC 3차 초기화 성공 (LGPL 2.1)")
                } catch (e3: Exception) {
                    Log.e(TAG, "❌ VLC LibVLC 최종 초기화 실패: ${e3.message}")
                    onError?.invoke("VLC 초기화 실패: ${e3.message}")
                }
            }
        }
    }


    /**
     * 재생 준비. 실제 재생은 onSurfaceReady()에서 시작됨.
     */
    fun prepare(uri: Uri, positionMs: Long = 0L) {
        if (pendingUri != uri) {
            cachedPosition = 0L
            cachedDuration = 0L
            pendingSubtitleDelayMs = 0L
        }
        pendingUri = uri
        pendingPositionMs = positionMs
        hasStartedPlayback = false
        // Surface가 이미 준비된 경우 즉시 재생 시작 (타이밍 경합 방지)
        val sv = lastSurfaceView
        if (sv != null && lastSurfaceWidth > 0 && lastSurfaceHeight > 0) {
            Log.i(TAG, "🔄 prepare() 호출 시 Surface 이미 준비됨 → 즉시 재생 시작")
            onSurfaceReady(sv, lastSurfaceWidth, lastSurfaceHeight)
        }
    }

    /**
     * 자막 추가 (미디어가 시작된 후 혹은 시작 전에 호출 가능)
     */
    fun setSubtitle(uri: Uri) {
        // Some Aegisub-derived files put override tags in the style field itself,
        // for example: `Style: Title {\blur1}`, and then repeat that value in
        // Dialogue's Style column.  That is not a standard libass override-tag
        // location, so normalize it into the Dialogue text before handing the
        // ASS file to VLC.  Standard inline tags are left untouched.
        val preparedUri = normalizeAssForLibass(uri)
        pendingSubtitleUri = preparedUri
        val mp = mediaPlayer
        if (mp != null && hasStartedPlayback) {
            try {
                // 로컬 파일 경로(file://)인 경우 안전하게 Local File 객체를 거쳐 URI 바인딩 진행
                val finalUri = if (preparedUri.scheme == "file") {
                    val filePath = preparedUri.path ?: preparedUri.toString().removePrefix("file://")
                    Uri.fromFile(java.io.File(filePath))
                } else {
                    preparedUri
                }
                val result = mp.addSlave(IMedia.Slave.Type.Subtitle, finalUri, true)
                Log.i(TAG, "➕ VLC 자막 추가 완료 (결과: $result): $finalUri")
                selectSubtitleTrackDelayed()
            } catch (e: Exception) {
                Log.e(TAG, "❌ VLC 자막 추가 실패: ${e.message}", e)
            }
        }
    }

    /**
     * Converts the non-standard `Style: Name{\tag...}` convention used by a
     * few subtitle sets into standard Dialogue override tags for libass.
     */
    private fun normalizeAssForLibass(uri: Uri): Uri {
        if (uri.scheme != "file") return uri
        val sourcePath = uri.path ?: return uri
        val source = java.io.File(sourcePath)
        if (!source.isFile || !source.canRead()) return uri

        return try {
            val original = source.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            if (!original.contains("[V4+ Styles]", ignoreCase = true) &&
                !original.contains("[V4 Styles]", ignoreCase = true)
            ) {
                return uri
            }

            data class StyleTagRewrite(val baseName: String, val inlineTags: String)
            val rewrites = linkedMapOf<String, StyleTagRewrite>()
            val stylePattern = Regex("""^(Style:\s*)([^,]+?)\s*\{([^{}]*)\}(,.*)$""")
            val lines = original.replace("\r\n", "\n").replace('\r', '\n').split('\n')

            val rewrittenLines = lines.map { line ->
                val styleMatch = stylePattern.matchEntire(line)
                if (styleMatch != null) {
                    val baseName = styleMatch.groupValues[2].trim()
                    val tags = normalizeAssTagArguments(styleMatch.groupValues[3])
                    val styleField = line.substringAfter("Style:", "")
                        .substringBefore(',')
                        .trim()
                    rewrites[normalizeAssStyleKey(styleField)] = StyleTagRewrite(
                        baseName = baseName,
                        inlineTags = "{$tags}"
                    )
                    "${styleMatch.groupValues[1]}$baseName${styleMatch.groupValues[4]}"
                } else {
                    line
                }
            }.toMutableList()

            var dialogueCount = 0
            rewrittenLines.indices.forEach { index ->
                val line = rewrittenLines[index]
                if (!line.startsWith("Dialogue:", ignoreCase = true)) return@forEach
                val fields = line.split(',', limit = 10).toMutableList()
                if (fields.size == 10) {
                    val rewrite = rewrites[normalizeAssStyleKey(fields[3])]
                    if (rewrite != null) {
                        fields[3] = rewrite.baseName
                        fields[9] = rewrite.inlineTags + fields[9]
                        rewrittenLines[index] = fields.joinToString(",")
                        dialogueCount++
                    }
                }
            }

            // libass on this TCL build has no usable fallback provider: after
            // a missing glyph it always returns to NotoSansCJK-Regular.ttc,
            // face 0.  Select the bundled standalone Hangul face by family
            // name instead.  Only the font field is changed; all other ASS
            // tags (colour, position, outline, blur, karaoke, etc.) remain.
            var styleFontCount = 0
            var inlineFontCount = 0
            var colorTagCount = 0
            var styleColorFallbackCount = 0
            val inlineFontPattern = Regex("""\\fn[^\\}]*""")

            // A few TCL libass builds render position/font override tags but
            // ignore inline primary-colour overrides. For the common case of
            // one colour covering the whole dialogue, promote that colour to
            // a generated ASS style. This stays inside libass and preserves
            // all other dialogue tags. Lines containing multiple colours or
            // a colour reset remain inline so their segmentation is intact.
            val primaryColorPattern = Regex("""\\c(&H[0-9A-Fa-f]{6,8}&)""")
            val styleFieldsByName = linkedMapOf<String, MutableList<String>>()
            rewrittenLines.forEach { line ->
                if (!line.startsWith("Style:", ignoreCase = true)) return@forEach
                val fields = line.substringAfter("Style:").split(',').toMutableList()
                if (fields.size >= 4) {
                    styleFieldsByName[normalizeAssStyleKey(fields[0])] = fields
                }
            }
            val generatedStyleNames = linkedMapOf<Pair<String, String>, String>()
            val generatedStyleLines = mutableListOf<String>()
            var generatedStyleIndex = 0
            rewrittenLines.indices.forEach { index ->
                val line = rewrittenLines[index]
                if (!line.startsWith("Dialogue:", ignoreCase = true)) return@forEach
                val fields = line.split(',', limit = 10).toMutableList()
                if (fields.size != 10) return@forEach
                val colors = primaryColorPattern.findAll(fields[9]).toList()
                val firstBlockEnd = fields[9].indexOf('}')
                val colorIsInFirstBlock = fields[9].startsWith("{") &&
                    firstBlockEnd > 0 &&
                    colors.size == 1 &&
                    fields[9].substring(0, firstBlockEnd + 1).contains(colors[0].value)
                if (colors.size != 1 || !colorIsInFirstBlock || fields[9].contains("\\c}")) {
                    return@forEach
                }
                val baseStyle = styleFieldsByName[normalizeAssStyleKey(fields[3])] ?: return@forEach
                val color = colors[0].groupValues[1]
                val styleKey = fields[3] to color.lowercase()
                val generatedName = generatedStyleNames.getOrPut(styleKey) {
                    val name = "__TCL_PrimaryColor_${generatedStyleIndex++}"
                    val generatedFields = baseStyle.toMutableList()
                    generatedFields[0] = name
                    generatedFields[3] = color
                    generatedStyleLines += "Style: ${generatedFields.joinToString(",")}"
                    name
                }
                fields[3] = generatedName
                var text = fields[9].replaceFirst(colors[0].value, "")
                if (text.startsWith("{}")) text = text.removePrefix("{}")
                fields[9] = text
                rewrittenLines[index] = fields.joinToString(",")
                styleColorFallbackCount++
            }
            if (generatedStyleLines.isNotEmpty()) {
                val eventsIndex = rewrittenLines.indexOfFirst { it.trim().equals("[Events]", ignoreCase = true) }
                if (eventsIndex >= 0) {
                    rewrittenLines.addAll(eventsIndex, generatedStyleLines)
                }
            }

            rewrittenLines.indices.forEach { index ->
                val line = rewrittenLines[index]
                when {
                    line.startsWith("Style:", ignoreCase = true) -> {
                        val fields = line.split(',', limit = 3).toMutableList()
                        if (fields.size == 3 &&
                            fields[1].trim() != LIBASS_HANGUL_FONT_FAMILY
                        ) {
                            fields[1] = LIBASS_HANGUL_FONT_FAMILY
                            rewrittenLines[index] = fields.joinToString(",")
                            styleFontCount++
                        }
                    }
                    line.startsWith("Dialogue:", ignoreCase = true) -> {
                        val fontReplaced = line.replace(inlineFontPattern) {
                            inlineFontCount++
                            "\\fn$LIBASS_HANGUL_FONT_FAMILY"
                        }
                        rewrittenLines[index] = normalizeAssColorTags(fontReplaced) {
                            colorTagCount++
                        }
                    }
                }
            }

            if (dialogueCount == 0 && styleFontCount == 0 && inlineFontCount == 0 &&
                colorTagCount == 0 && styleColorFallbackCount == 0
            ) {
                return uri
            }
            val normalized = java.io.File(
                context.cacheDir,
                "libass_normalized_v6_${source.nameWithoutExtension}_${source.length()}_${source.lastModified()}.ass"
            )
            if (!normalized.exists() || normalized.length() == 0L) {
                normalized.writeText(rewrittenLines.joinToString("\n"), Charsets.UTF_8)
            }
            Log.i(
                TAG,
                "🛠️ libass ASS 스타일 태그 정규화: " +
                    "styles=${rewrites.size}, dialogues=$dialogueCount, " +
                    "fontStyles=$styleFontCount, inlineFonts=$inlineFontCount, " +
                    "colorTags=$colorTagCount, styleColors=$styleColorFallbackCount, " +
                    "file=${normalized.absolutePath}"
            )
            Uri.fromFile(normalized)
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ libass ASS 스타일 태그 정규화 실패: ${e.message}")
            uri
        }
    }

    private fun normalizeAssStyleKey(value: String): String =
        value.trim().replace(Regex("\\s*\\{"), "{")

    private fun normalizeAssTagArguments(tags: String): String =
        tags.replace(Regex("\\\\fad\\(([^)]*)\\)")) { match ->
            "\\fad(${match.groupValues[1].replace(';', ',')})"
        }

    /**
     * Keep ASS's standard primary-colour tag (`\\c`) and add the explicit
     * equivalent (`\\1c`) as a compatibility fallback. Some TCL libass
     * builds accept one spelling but silently ignore the other. Do not
     * rewrite a bare reset (`\\c}`): a bare `\\1c` is not accepted uniformly
     * by those builds and can make all following colours fall back to white.
     */
    private fun normalizeAssColorTags(
        text: String,
        onRewrite: () -> Unit
    ): String {
        val explicitColorPattern = Regex("""\\c(&H[0-9A-Fa-f]{6,8}&)""")
        return text.replace(explicitColorPattern) { match ->
            onRewrite()
            val color = match.groupValues[1]
            "\\c$color\\1c$color"
        }
    }

    /**
     * Surface가 준비되고 크기가 확정된 후 호출.
     * surfaceChanged 콜백에서 호출해야 올바른 크기로 렌더링됨.
     */
    fun onSurfaceReady(surfaceView: SurfaceView, width: Int, height: Int) {
        // Surface 참조 캐싱 (prepare()가 늦게 호출되는 경우 대비)
        val previousSurfaceView = lastSurfaceView
        lastSurfaceView = surfaceView
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        val uri = pendingUri ?: return

        // 이미 재생 중이면 같은 Surface에서는 크기만 갱신하고, 새 Surface면 출력 대상을 다시 연결합니다.
        if (isInitialized && hasStartedPlayback) {
            val vout = mediaPlayer?.getVLCVout()
            if (vout != null && previousSurfaceView !== surfaceView) {
                try { vout.detachViews() } catch (_: Exception) {}
                vout.setVideoView(surfaceView)
                vout.setWindowSize(width, height)
                vout.attachViews()
                Log.i(TAG, "📐 VLC 새 Surface로 출력 연결: ${width}x${height}")
            } else {
                vout?.setWindowSize(width, height)
                Log.d(TAG, "📐 VLC 화면 크기 업데이트: ${width}x${height}")
            }
            return
        }

        // initialize()와 prepareFontFile()은 무거운 작업이므로 IO 스레드에서 실행 (ANR 방지)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!isInitialized) initialize()
                val vlc = libVLC
                if (vlc == null) {
                    Log.e(TAG, "❌ VLC LibVLC null — 초기화 실패")
                    withContext(Dispatchers.Main) { onError?.invoke("VLC 초기화 실패") }
                    return@launch
                }

                // 미디어 옵션 준비 (IO 스레드에서 폰트 파일 준비)
                val fontPath = prepareFontFile()

                // Surface 연결 및 재생은 메인 스레드에서 수행
                withContext(Dispatchers.Main) {
                    // 코루틴 대기 중 Surface나 pendingUri가 변경되었는지 확인
                    val currentUri = pendingUri ?: return@withContext
                    if (hasStartedPlayback) return@withContext

                    releaseMediaPlayer()

                    try {
                        val mp = MediaPlayer(vlc)
                        mediaPlayer = mp

                        mp.setEventListener { event ->
                            when (event.type) {
                                MediaPlayer.Event.Playing -> {
                                    Log.i(TAG, "📹 VLC 재생 중")
                                    onPlayingChanged?.invoke(true)
                                    applySubtitleDelay(mp, pendingSubtitleDelayMs)
                                    if (pendingSpeed != 1.0f) {
                                        try {
                                            mp.rate = pendingSpeed
                                            Log.i(TAG, "⚡ MediaPlayer.Event.Playing -> 재생 속도 재적용 완료: $pendingSpeed")
                                        } catch (e: Exception) {
                                            Log.e(TAG, "❌ MediaPlayer.Event.Playing -> 재생 속도 재적용 실패: ${e.message}")
                                        }
                                    }
                                    selectSubtitleTrackDelayed()
                                }
                                MediaPlayer.Event.Paused,
                                MediaPlayer.Event.Stopped -> onPlayingChanged?.invoke(false)
                                MediaPlayer.Event.EncounteredError -> {
                                    Log.e(TAG, "❌ VLC 재생 오류")
                                    onError?.invoke("VLC 재생 오류")
                                }
                                MediaPlayer.Event.EndReached -> {
                                    Log.i(TAG, "✅ VLC 재생 완료")
                                    onPlayingChanged?.invoke(false)
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        onPlaybackEnded?.invoke()
                                    }
                                }
                                // 위치/재생시간 캐시 업데이트
                                MediaPlayer.Event.TimeChanged -> {
                                    cachedPosition = mp.time
                                }
                                MediaPlayer.Event.LengthChanged -> {
                                    cachedDuration = mp.length
                                }
                            }
                        }

                        // ── 핵심: Surface 연결 + 크기 설정 ──
                        val vout: IVLCVout = mp.getVLCVout()
                        vout.setVideoView(surfaceView)
                        vout.setWindowSize(width, height)
                        vout.attachViews()
                        lastSurfaceView = surfaceView
                        lastSurfaceWidth = width
                        lastSurfaceHeight = height
                        Log.i(TAG, "📐 VLC Surface 연결: ${width}x${height}")

                        // 미디어 설정
                        val media = Media(vlc, currentUri)
                        media.addOption(":no-sub-autodetect-file")
                        if (fontPath != null) {
                            media.addOption(":freetype-font=$fontPath")
                            val fontDir = java.io.File(fontPath).parentFile?.absolutePath
                            if (!fontDir.isNullOrEmpty()) {
                                media.addOption(":ssa-fontsdir=$fontDir")
                                Log.i(
                                    TAG,
                                    "🎯 ASS font options injected: " +
                                        ":freetype-font=$fontPath, :ssa-fontsdir=$fontDir"
                                )
                            } else {
                                Log.i(TAG, "🎯 Media font option injected: :freetype-font=$fontPath")
                            }
                        }
                        mp.media = media
                        media.release()

                        mp.play()
                        hasStartedPlayback = true

                        val startPosition = if (cachedPosition > 0L) cachedPosition else pendingPositionMs
                        if (startPosition > 0L) {
                            mp.time = startPosition
                        }

                        // 대기 속도 복원
                        if (pendingSpeed != 1.0f) {
                            try {
                                mp.rate = pendingSpeed
                                Log.i(TAG, "⚡ VLC 재생 속도 복원 적용: $pendingSpeed")
                            } catch (e: Exception) {
                                Log.e(TAG, "❌ VLC 재생 속도 복원 실패: ${e.message}")
                            }
                        }

                        // 자막 자동 복원
                        val subUri = pendingSubtitleUri
                        if (subUri != null) {
                            try {
                                val finalSubUri = if (subUri.scheme == "file") {
                                    val filePath = subUri.path ?: subUri.toString().removePrefix("file://")
                                    Uri.fromFile(java.io.File(filePath))
                                } else {
                                    subUri
                                }
                                val result = mp.addSlave(IMedia.Slave.Type.Subtitle, finalSubUri, true)
                                Log.i(TAG, "➕ VLC 재생 시작 시 대기 자막 로드 완료 ($result): $finalSubUri")
                                selectSubtitleTrackDelayed()
                            } catch (e: Exception) {
                                Log.e(TAG, "❌ VLC 재생 시작 시 자막 로딩 실패: ${e.message}", e)
                            }
                        }

                        Log.i(TAG, "📹 VLC 재생 시작: $currentUri (시작위치: ${pendingPositionMs}ms, 화면: ${width}x${height})")

                    } catch (e: Exception) {
                        Log.e(TAG, "❌ VLC play() 실패: ${e.message}")
                        onError?.invoke("VLC 재생 실패: ${e.message}")
                    }
                } // end withContext(Main)
            } catch (e: Exception) {
                Log.e(TAG, "❌ VLC onSurfaceReady 백그라운드 처리 실패: ${e.message}", e)
                withContext(Dispatchers.Main) { onError?.invoke("VLC 초기화 실패: ${e.message}") }
            }
        } // end CoroutineScope.launch
    }

    /**
     * Rebinds an already-playing VLC instance to another SurfaceView without reopening media.
     * Used when moving the picture from the Activity into the optional floating-player window.
     */
    fun attachSurface(surfaceView: SurfaceView, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        lastSurfaceView = surfaceView
        lastSurfaceWidth = width
        lastSurfaceHeight = height

        val player = mediaPlayer ?: return
        try {
            val vout = player.getVLCVout()
            try { vout.detachViews() } catch (_: Exception) {}
            vout.setVideoView(surfaceView)
            vout.setWindowSize(width, height)
            vout.attachViews()
            Log.i(TAG, "📐 VLC Surface 이동 완료: ${width}x${height}")
        } catch (e: Exception) {
            Log.e(TAG, "❌ VLC Surface 이동 실패", e)
        }
    }

    fun pause() { mediaPlayer?.pause() }
    fun resume() { mediaPlayer?.play() }
    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer
        if (mp != null) {
            val dur = getDuration()
            if (dur > 0) {
                val ratio = positionMs.toFloat() / dur.toFloat()
                mp.position = ratio.coerceIn(0f, 1f)
            } else {
                mp.time = positionMs
            }
        }
        cachedPosition = positionMs  // 캐시도 업데이트
    }
    fun isPlaying(): Boolean = mediaPlayer?.isPlaying ?: false

    fun setSpeed(speed: Float) {
        pendingSpeed = speed
        mediaPlayer?.let { mp ->
            try {
                mp.rate = speed
                Log.i(TAG, "⚡ VLC 재생 속도 변경 설정: $speed")
            } catch (e: Exception) {
                Log.e(TAG, "❌ VLC 재생 속도 변경 실패: ${e.message}")
            }
        }
    }

    /** Sets native LibVLC subtitle delay in milliseconds (positive delays, negative advances). */
    fun setSubtitleDelay(delayMs: Long) {
        pendingSubtitleDelayMs = delayMs
        val mp = mediaPlayer
        if (mp != null && hasStartedPlayback) {
            applySubtitleDelay(mp, delayMs)
        }
    }

    private fun applySubtitleDelay(mp: MediaPlayer, delayMs: Long) {
        try {
            // LibVLC's setSpuDelay API accepts microseconds.
            val applied = mp.setSpuDelay(delayMs * 1000L)
            if (applied) {
                Log.i(TAG, "⏱️ Native subtitle delay applied: ${delayMs}ms")
            } else {
                Log.w(TAG, "⚠️ Native subtitle delay failed: ${delayMs}ms")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Native subtitle delay failed: ${e.message}", e)
        }
    }

    /**
     * 현재 재생 위치 (ms).
     * MediaPlayer가 해제된 후에도 캐시된 마지막 값 반환.
     */
    fun getCurrentPosition(): Long {
        val mp = mediaPlayer
        return if (mp != null) {
            val pos = mp.time
            if (pos > 0) { cachedPosition = pos; pos } else cachedPosition
        } else {
            cachedPosition
        }
    }

    /**
     * 총 재생 시간 (ms).
     * MediaPlayer가 해제된 후에도 캐시된 마지막 값 반환.
     */
    fun getDuration(): Long {
        val mp = mediaPlayer
        return if (mp != null) {
            val dur = mp.length
            if (dur > 0) { cachedDuration = dur; dur } else cachedDuration
        } else {
            cachedDuration
        }
    }

    /** MediaPlayer만 해제 (LibVLC 유지, 캐시 유지) */
    fun releaseMediaPlayer() {
        // Surface 참조 초기화
        lastSurfaceView = null
        lastSurfaceWidth = 0
        lastSurfaceHeight = 0
        // 해제 전 위치 캐싱
        mediaPlayer?.let { mp ->
            try {
                val pos = mp.time
                val dur = mp.length
                if (pos > 0) cachedPosition = pos
                if (dur > 0) cachedDuration = dur
            } catch (_: Exception) {}
            try { mp.getVLCVout().detachViews() } catch (_: Exception) {}
            mp.setEventListener(null)
            mp.release()
        }
        mediaPlayer = null
        hasStartedPlayback = false
    }

    /** LibVLC 포함 전체 해제 (캐시는 유지) */
    fun release() {
        releaseMediaPlayer()
        pendingUri = null
        pendingSubtitleUri = null
        libVLC?.release()
        libVLC = null
        isInitialized = false
        Log.d(TAG, "VLC LibVLC 전체 해제 (캐시: pos=${cachedPosition}ms, dur=${cachedDuration}ms)")
    }

    private fun selectSubtitleTrackDelayed() {
        val mp = mediaPlayer ?: return
        CoroutineScope(Dispatchers.Main).launch {
            var attempts = 0
            var lastTrackId = -1
            while (attempts < 50) {
                delay(200)
                val mp = mediaPlayer
                if (mp == null) break
                try {
                    if (!isAssSubtitleActive && !isEmbeddedSubtitleActive) {
                        mp.setSpuTrack(-1)
                        Log.d(TAG, "🚫 VLC subtitle track disable attempt ${attempts + 1}: spuTrack set to -1")
                    } else {
                        val spuTracks = mp.spuTracks
                        var activated = false
                        if (spuTracks != null) {
                            var targetTrackId = -1
                            if (pendingSubtitleUri != null) {
                                // 외부 자막이 추가된 경우, 가장 마지막 트랙이 외부 자막임
                                targetTrackId = spuTracks.lastOrNull { it.id != -1 }?.id ?: -1
                            } else {
                                // 내장 자막만 있는 경우, 첫 번째 유효 트랙 선택
                                targetTrackId = spuTracks.firstOrNull { it.id != -1 }?.id ?: -1
                            }
                            
                            if (targetTrackId != -1) {
                                val result = mp.setSpuTrack(targetTrackId)
                                if (result) {
                                    if (targetTrackId != lastTrackId) {
                                        Log.d(TAG, "✅ VLC ASS subtitle track activated! ID: $targetTrackId (attempt ${attempts + 1})")
                                        lastTrackId = targetTrackId
                                    }
                                    activated = true
                                }
                            }
                        }
                        
                        // 외부 자막(addSlave)은 파싱이 비동기적으로 완료되어 뒤늦게 트랙 목록 끝에 추가될 수 있습니다.
                        // 외부 자막이 있다면 파싱에 충분한 시간(최소 3초 = 15 attempts)을 주고 갱신을 계속 시도합니다.
                        if (activated) {
                            if (pendingSubtitleUri == null || attempts > 15) {
                                break
                            }
                        } else {
                            if (attempts % 5 == 0) {
                                Log.d(TAG, "⏳ Waiting for ASS subtitle track to become available... attempt ${attempts + 1}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "⚠️ Exception setting subtitle track (attempt ${attempts + 1}): ${e.message}")
                }
                attempts++
            }
        }
    }

    private fun prepareFontFile(): String? {
        // libass scans every file in ssa-fontsdir.  Never point it at the app's
        // root cache because that directory also contains ASS files, WebView
        // data and crash reports.  A dedicated directory also prevents stale
        // font candidates from older app versions from being rediscovered.
        val fontDir = java.io.File(context.cacheDir, "vlc_ass_fonts_v5")
        if (!fontDir.exists() && !fontDir.mkdirs()) {
            Log.w(TAG, "⚠️ VLC ASS 폰트 디렉터리 생성 실패: ${fontDir.absolutePath}")
            return null
        }

        // Do not use TTC here.  On the TCL firmware libass opens
        // NotoSansCJK-Regular.ttc at face index 0, which has no Hangul glyphs;
        // use a standalone TTF/OTF face instead.
        val cacheBaseName = "hangul_fallback"
        val supportedExtensions = setOf("ttf", "otf")

        fun isUsableFont(file: java.io.File): Boolean {
            val name = file.name.lowercase()
            return try {
                file.isFile && file.canRead() &&
                    name.substringAfterLast('.', "") in supportedExtensions &&
                    !name.contains("emoji") &&
                    !name.contains("symbol") &&
                    !name.contains("math") &&
                    file.length() in 100_000L..60_000_000L
            } catch (_: Throwable) {
                false
            }
        }

        fun supportsKorean(file: java.io.File): Boolean {
            return try {
                if (!isUsableFont(file)) return false
                val typeface = android.graphics.Typeface.createFromFile(file)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = typeface
                }
                // Check actual Hangul syllables instead of trusting the file
                // name. This rejects Latin-only and non-Korean fallback fonts.
                paint.hasGlyph("가나다한글년만인")
            } catch (_: Throwable) {
                false
            }
        }

        val cachedFont = fontDir.listFiles()?.firstOrNull { file ->
            file.isFile &&
                file.name.startsWith("$cacheBaseName.") &&
                file.extension.lowercase() in supportedExtensions &&
                supportsKorean(file)
        }
        if (cachedFont != null) {
            Log.i(TAG, "✅ VLC ASS 한글 폰트 캐시 사용: ${cachedFont.absolutePath}")
            return cachedFont.absolutePath
        }

        fun copyToFontCache(source: java.io.File, sourceLabel: String): String? {
            if (!isUsableFont(source) || !supportsKorean(source)) return null
            val extension = source.extension.lowercase()
            val target = java.io.File(fontDir, "$cacheBaseName.$extension")
            if (target.exists() && supportsKorean(target)) return target.absolutePath
            target.delete()
            val temporary = java.io.File(fontDir, "$cacheBaseName.$extension.tmp")
            return try {
                source.inputStream().use { input ->
                    temporary.outputStream().use { output -> input.copyTo(output) }
                }
                if (temporary.renameTo(target) && supportsKorean(target)) {
                    Log.i(TAG, "✅ VLC ASS 한글 폰트 선택: $sourceLabel (${target.length()} bytes)")
                    target.absolutePath
                } else {
                    temporary.delete()
                    target.delete()
                    null
                }
            } catch (e: Exception) {
                temporary.delete()
                target.delete()
                Log.w(TAG, "⚠️ VLC 폰트 복사 실패: $sourceLabel (${e.message})")
                null
            }
        }

        fun copyBundledFontToCache(assetPath: String): String? {
            val target = java.io.File(fontDir, "$cacheBaseName.otf")
            // Android TV's Typeface loader can reject a valid CFF/OTF file even
            // though libass/FreeType can render it.  The bundled asset is a
            // known Hangul font, so do not gate it on Typeface.hasGlyph().
            if (target.exists() && target.length() > 100_000L) return target.absolutePath
            target.delete()
            val temporary = java.io.File(fontDir, "$cacheBaseName.otf.tmp")
            return try {
                context.assets.open(assetPath).use { input ->
                    temporary.outputStream().use { output -> input.copyTo(output) }
                }
                if (temporary.renameTo(target) && target.length() > 100_000L) {
                    Log.i(TAG, "✅ VLC ASS 내장 한글 폰트 사용: $assetPath (${target.length()} bytes)")
                    target.absolutePath
                } else {
                    temporary.delete()
                    target.delete()
                    null
                }
            } catch (e: Exception) {
                temporary.delete()
                target.delete()
                Log.w(TAG, "⚠️ VLC 내장 폰트 준비 실패: $assetPath (${e.message})")
                null
            }
        }

        fun chooseFont(files: List<java.io.File>): java.io.File? {
            val fontKeywords = listOf(
                "notosanskr", "nanum", "oneuisanskr", "droidsansfallback",
                "gothic", "hangul", "kr"
            )
            val koreanFiles = files
                .filter(::isUsableFont)
                .filter(::supportsKorean)
                .distinctBy { it.absolutePath }
            return fontKeywords.asSequence()
                .mapNotNull { keyword -> koreanFiles.firstOrNull { it.name.lowercase().contains(keyword) } }
                .firstOrNull()
                ?: koreanFiles.firstOrNull()
        }

        // Ship one deterministic standalone Hangul font. This avoids relying
        // on the TCL firmware's TTC face ordering and preserves ASS tags,
        // positioning and colors while serving as libass fallback only.
        copyBundledFontToCache("fonts/NanumGothic.otf")?.let { return it }

        // Prefer standalone Korean fonts exposed by the TV. TTC files are
        // intentionally excluded because the failing face-0 behavior is
        // firmware/libass dependent.
        val knownKoreanFontPaths = listOf(
            "/system/fonts/NotoSansKR-Regular.otf",
            "/system/fonts/NotoSansKR-VF.otf",
            "/system/fonts/OneUISansKR-VF.ttf",
            "/system/fonts/DroidSansFallback.ttf",
            "/system/fonts/NanumGothic.ttf",
            "/system/fonts/NotoSansCJK-Regular.otf"
        )
        for (path in knownKoreanFontPaths) {
            copyToFontCache(java.io.File(path), path)?.let { return it }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            try {
                val files = android.graphics.fonts.SystemFonts.getAvailableFonts().mapNotNull { font ->
                    try { font.file } catch (_: Throwable) { null }
                }
                chooseFont(files)?.let { selected ->
                    copyToFontCache(selected, selected.absolutePath)?.let { return it }
                }
            } catch (e: Exception) {
                Log.w(TAG, "⚠️ SystemFonts 폰트 검색 실패: ${e.message}")
            }
        }

        try {
            val systemFontDir = java.io.File("/system/fonts")
            if (systemFontDir.isDirectory) {
                chooseFont(systemFontDir.listFiles()?.toList() ?: emptyList())?.let { selected ->
                    copyToFontCache(selected, selected.absolutePath)?.let { return it }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ /system/fonts 검색 실패: ${e.message}")
        }

        Log.e(TAG, "❌ TCL에서 standalone 한글 폰트를 찾지 못했습니다")
        return null
    }
}
