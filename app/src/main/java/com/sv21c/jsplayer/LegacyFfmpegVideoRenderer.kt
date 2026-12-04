package com.sv21c.jsplayer

import android.os.Handler
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.MediaClock
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.decoder.ffmpeg.ExperimentalFfmpegVideoRenderer
import androidx.media3.exoplayer.Renderer

/**
 * ExperimentalFfmpegVideoRenderer의 supportsFormat() 한계를 우회하는 위임(Delegation) 렌더러.
 *
 * 문제: Jellyfin AAR의 FfmpegLibrary.getCodecName()이 video/mp4v-es(DivX/Xvid)를 매핑하지 않아
 *       ExperimentalFfmpegVideoRenderer.supportsFormat()이 항상 UNSUPPORTED를 반환.
 *
 * 해결: getCapabilities()를 오버라이드하여 video/mp4v-es → mpeg4 매핑을 추가,
 *       ffmpegHasDecoder JNI를 직접 리플렉션 호출로 지원 여부 판단.
 *       실제 디코딩은 ExperimentalFfmpegVideoRenderer(delegate)에 위임.
 */
@OptIn(UnstableApi::class)
class LegacyFfmpegVideoRenderer(
    allowedJoiningTimeMs: Long,
    eventHandler: Handler,
    eventListener: VideoRendererEventListener,
    maxDroppedFrameCount: Int
) : Renderer {

    companion object {
        private const val TAG = "ExoPlayer_Debug"

        /** video/mp4v-es MIME → FFmpeg 코덱 이름 매핑 (FfmpegLibrary에 없는 레거시 코덱) */
        private val LEGACY_MIME_TO_CODEC: Map<String, String> = mapOf(
            "video/mp4v-es"      to "mpeg4",       // DivX, Xvid, MPEG-4 Part 2
            "video/mp42"         to "msmpeg4v2",   // MS MPEG-4 v2
            "video/mp43"         to "msmpeg4v3",   // MS MPEG-4 v3 (DivX 3)
            "video/x-ms-wmv"     to "wmv3",        // WMV3
            "video/x-vnd.on2.vp6" to "vp6f",      // VP6
            "video/3gpp"         to "h263",        // H.263
        )

        /**
         * FFmpeg 라이브러리가 해당 코덱을 지원하는지 JNI를 통해 직접 확인.
         * FfmpegLibrary.ffmpegHasDecoder(String)을 리플렉션으로 호출.
         */
        fun ffmpegSupportsLegacyMime(mimeType: String): Boolean {
            val codecName = LEGACY_MIME_TO_CODEC[mimeType.lowercase()] ?: return false
            return try {
                val clazz = Class.forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
                val method = clazz.getDeclaredMethod("ffmpegHasDecoder", String::class.java)
                method.isAccessible = true
                val result = method.invoke(null, codecName) as Boolean
                Log.i(TAG, "🔍 ffmpegHasDecoder($codecName) for $mimeType = $result")
                result
            } catch (e: Exception) {
                Log.w(TAG, "⚠️ ffmpegHasDecoder 리플렉션 실패: ${e.message}")
                false
            }
        }
    }

    private val delegate: ExperimentalFfmpegVideoRenderer = ExperimentalFfmpegVideoRenderer(
        allowedJoiningTimeMs, eventHandler, eventListener, maxDroppedFrameCount
    )

    // ── RendererCapabilities 오버라이드 ─────────────────────────────────

    override fun getCapabilities(): RendererCapabilities {
        val delegateCaps = delegate.capabilities
        return object : RendererCapabilities {
            override fun getName() = "LegacyFfmpegVideoRenderer"
            override fun getTrackType() = C.TRACK_TYPE_VIDEO

            override fun supportsFormat(format: Format): Int {
                // 1) delegate 먼저 시도
                val delegateResult = delegateCaps.supportsFormat(format)
                val mimeType = format.sampleMimeType?.lowercase() ?: return delegateResult

                // 2) delegate가 지원하면 그대로
                if (delegateResult != RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE) &&
                    delegateResult != RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)) {
                    return delegateResult
                }

                // 3) 레거시 MIME → 직접 ffmpegHasDecoder 확인
                if (mimeType in LEGACY_MIME_TO_CODEC && ffmpegSupportsLegacyMime(mimeType)) {
                    Log.i(TAG, "✅ LegacyFfmpegVideoRenderer: $mimeType 지원 (FFmpeg 직접 확인)")
                    return RendererCapabilities.create(C.FORMAT_HANDLED)
                }

                return delegateResult
            }

            override fun supportsMixedMimeTypeAdaptation() =
                delegateCaps.supportsMixedMimeTypeAdaptation()
        }
    }

    // ── Renderer 인터페이스 구현 (모두 delegate에 위임) ─────────────────

    override fun getName(): String = "LegacyFfmpegVideoRenderer"
    override fun getTrackType(): Int = C.TRACK_TYPE_VIDEO

    override fun init(
        index: Int, playerId: PlayerId, clock: Clock
    ) = delegate.init(index, playerId, clock)

    override fun getMediaClock(): MediaClock? = delegate.mediaClock
    override fun getState(): Int = delegate.state

    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<out Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId
    ) = delegate.enable(
        configuration, formats, stream, positionUs, joining,
        mayRenderStartOfStream, startPositionUs, offsetUs, mediaPeriodId
    )

    override fun start() = delegate.start()

    override fun replaceStream(
        formats: Array<out Format>,
        stream: SampleStream,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId
    ) = delegate.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)

    override fun getStream(): SampleStream? = delegate.stream
    override fun hasReadStreamToEnd(): Boolean = delegate.hasReadStreamToEnd()
    override fun getReadingPositionUs(): Long = delegate.readingPositionUs
    override fun setCurrentStreamFinal() = delegate.setCurrentStreamFinal()
    override fun isCurrentStreamFinal(): Boolean = delegate.isCurrentStreamFinal()
    override fun maybeThrowStreamError() = delegate.maybeThrowStreamError()
    override fun resetPosition(positionUs: Long, joining: Boolean) = delegate.resetPosition(positionUs, joining)
    override fun setTimeline(timeline: Timeline) = delegate.setTimeline(timeline)

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) =
        delegate.render(positionUs, elapsedRealtimeUs)

    override fun isReady(): Boolean = delegate.isReady()
    override fun isEnded(): Boolean = delegate.isEnded()
    override fun stop() = delegate.stop()
    override fun disable() = delegate.disable()
    override fun reset() = delegate.reset()

    override fun setPlaybackSpeed(currentPlaybackSpeed: Float, targetPlaybackSpeed: Float) =
        delegate.setPlaybackSpeed(currentPlaybackSpeed, targetPlaybackSpeed)

    override fun handleMessage(messageType: Int, message: Any?) =
        delegate.handleMessage(messageType, message)
}
