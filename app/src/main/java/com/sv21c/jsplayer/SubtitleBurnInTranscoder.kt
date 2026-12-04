package com.sv21c.jsplayer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Creates a cached MP4 copy with a prepared external SRT/ASS/SMI subtitle burned into its frames.
 * Work is deliberately done before casting starts; the TV receives a regular video and does not
 * need to implement any UPnP subtitle extensions.
 */
object SubtitleBurnInTranscoder {
    private const val TAG = "SubtitleBurnIn"
    private const val MIN_FREE_BYTES = 512L * 1024L * 1024L
    private const val MAX_WAIT_HOURS = 6L

    /** Blocks the calling worker thread until Media3 finishes. Never call this from the main thread. */
    fun transcode(
        context: Context,
        inputHttpUrl: String,
        subtitleFile: File,
        subtitleOffsetMs: Long,
        outputFile: File,
        onProgress: (Int?) -> Unit = {}
    ): File {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "Subtitle burn-in must run on a background thread"
        }
        if (!subtitleFile.isFile || subtitleFile.length() <= 0L) {
            throw IOException("외장 자막 파일을 읽을 수 없습니다: ${subtitleFile.absolutePath}")
        }
        if (!inputHttpUrl.startsWith("http://") && !inputHttpUrl.startsWith("https://")) {
            throw IOException("변환 입력이 로컬 HTTP 프록시 URL이 아닙니다")
        }
        outputFile.parentFile?.mkdirs()
        pruneOldOutputs(outputFile.parentFile ?: context.cacheDir)
        val freeBytes = outputFile.parentFile?.usableSpace ?: context.cacheDir.usableSpace
        if (freeBytes < MIN_FREE_BYTES) {
            throw IOException("저장공간이 부족합니다 (최소 512MB 필요)")
        }

        val subtitleText = subtitleFile.readText(Charsets.UTF_8)
        val srtText = when (subtitleFile.extension.lowercase()) {
            "ass", "ssa" -> convertAssToSrt(subtitleText)
            "smi", "sami" -> convertSmiToSrt(subtitleText)
            else -> subtitleText
        }
        val cues = parseSrtFile(srtText)
            .filter { it.endTimeMs > it.startTimeMs && it.text.isNotBlank() }
            .sortedBy { it.startTimeMs }
            .mapNotNull { cue ->
                val start = (cue.startTimeMs + subtitleOffsetMs).coerceAtLeast(0L)
                val end = (cue.endTimeMs + subtitleOffsetMs).coerceAtLeast(0L)
                cue.copy(startTimeMs = start, endTimeMs = end).takeIf { end > start }
            }
        if (cues.isEmpty()) throw IOException("외장 자막에서 표시할 SRT 대사를 찾지 못했습니다")

        if (outputFile.exists() && !outputFile.delete()) {
            throw IOException("기존 임시 영상 파일을 정리하지 못했습니다")
        }
        val finished = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val transformerRef = AtomicReference<Transformer?>(null)
        val mainHandler = Handler(Looper.getMainLooper())
        val progressPoll = object : Runnable {
            override fun run() {
                if (finished.count == 0L) return
                val transformer = transformerRef.get() ?: return
                val holder = ProgressHolder()
                val progress = try {
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        holder.progress.coerceIn(0, 100)
                    } else null
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "변환 진행률을 읽지 못했습니다: ${e.message}")
                    null
                }
                onProgress(progress)
                if (finished.count > 0L) mainHandler.postDelayed(this, 1000L)
            }
        }

        mainHandler.post {
            try {
                val overlay = SrtCanvasOverlay(cues)
                val effects = Effects(
                    /* audioProcessors = */ emptyList(),
                    /* videoEffects = */ listOf(OverlayEffect(listOf(overlay)))
                )
                val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(inputHttpUrl))
                    .setEffects(effects)
                    .build()
                val transformer = Transformer.Builder(context.applicationContext)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            Log.i(TAG, "자막 입히기 완료: ${outputFile.length()} bytes")
                            onProgress(100)
                            finished.countDown()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            failure.set(exportException)
                            Log.e(TAG, "영상 변환 실패", exportException)
                            finished.countDown()
                        }
                    })
                    .build()
                transformerRef.set(transformer)
                Log.i(TAG, "외장 자막 영상 변환 시작: ${subtitleFile.name} (sync=${subtitleOffsetMs}ms)")
                transformer.start(editedMediaItem, outputFile.absolutePath)
                mainHandler.post(progressPoll)
            } catch (t: Throwable) {
                failure.set(t)
                finished.countDown()
            }
        }

        val completed = try {
            finished.await(MAX_WAIT_HOURS, TimeUnit.HOURS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            mainHandler.post { transformerRef.get()?.cancel() }
            outputFile.delete()
            throw IOException("영상 변환이 중단되었습니다", e)
        }
        if (!completed) {
            mainHandler.post { transformerRef.get()?.cancel() }
            outputFile.delete()
            throw IOException("영상 변환 시간이 초과되었습니다")
        }
        failure.get()?.let {
            outputFile.delete()
            throw IOException("영상/코덱 형식이 변환을 지원하지 않습니다: ${it.message}", it)
        }
        if (!outputFile.isFile || outputFile.length() < 1024L) {
            outputFile.delete()
            throw IOException("변환 결과 영상이 비어 있습니다")
        }
        return outputFile
    }

    private fun pruneOldOutputs(cacheDir: File) {
        val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
        cacheDir.listFiles()?.filter {
            it.isFile && it.name.startsWith("cast_burned_") && it.lastModified() < cutoff
        }?.forEach { oldFile ->
            if (oldFile.delete()) Log.d(TAG, "만료된 변환 캐시 삭제: ${oldFile.name}")
        }
    }

    private class SrtCanvasOverlay(private val cues: List<SubtitleCue>) : CanvasOverlay(true) {
        private val activeCues = mutableListOf<SubtitleCue>()
        private var nextCueIndex = 0
        private var lastTimeMs = -1L
        private var cachedCanvasWidth = 0
        private var cachedCanvasHeight = 0
        private var wrappedCueLines: Map<SubtitleCue, List<String>> = emptyMap()

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = android.graphics.Color.BLACK
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }

        @Synchronized
        override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
            canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            val timeMs = presentationTimeUs / 1000L
            if (timeMs < lastTimeMs) {
                nextCueIndex = 0
                activeCues.clear()
            }
            lastTimeMs = timeMs
            while (nextCueIndex < cues.size && cues[nextCueIndex].startTimeMs <= timeMs) {
                activeCues += cues[nextCueIndex++]
            }
            activeCues.removeAll { it.endTimeMs < timeMs }
            if (activeCues.isEmpty()) return

            val width = canvas.width.toFloat()
            val height = canvas.height.toFloat()
            if (cachedCanvasWidth != canvas.width || cachedCanvasHeight != canvas.height) {
                cachedCanvasWidth = canvas.width
                cachedCanvasHeight = canvas.height
                val textSize = (height * 0.045f).coerceIn(20f, 64f)
                textPaint.textSize = textSize
                outlinePaint.textSize = textSize
                outlinePaint.strokeWidth = (textSize * 0.12f).coerceAtLeast(2f)
                val maxWidth = width * 0.9f
                wrappedCueLines = cues.associateWith { cue ->
                    cue.text.lines().flatMap { wrapLine(it, textPaint, maxWidth) }
                }
            }
            val lines = activeCues.flatMap { cue -> wrappedCueLines[cue].orEmpty() }.takeLast(5)
            if (lines.isEmpty()) return

            val fontMetrics = textPaint.fontMetrics
            val lineHeight = (fontMetrics.descent - fontMetrics.ascent) * 1.05f
            val bottomMargin = height * 0.06f
            var baseline = height - bottomMargin - fontMetrics.descent
            for (line in lines.asReversed()) {
                canvas.drawText(line, width / 2f, baseline, outlinePaint)
                canvas.drawText(line, width / 2f, baseline, textPaint)
                baseline -= lineHeight
            }
        }

        private fun wrapLine(raw: String, paint: Paint, maxWidth: Float): List<String> {
            val plain = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
                .replace('\u00A0', ' ')
                .trim()
            if (plain.isEmpty()) return emptyList()
            val words = plain.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val lines = mutableListOf<String>()
            var line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                    lines += line.toString()
                    line = StringBuilder(word)
                } else {
                    line = StringBuilder(candidate)
                }
            }
            if (line.isNotEmpty()) lines += line.toString()
            return lines
        }
    }
}
