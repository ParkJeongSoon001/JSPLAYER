package com.sv21c.jsplayer

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.FileOutputStream

object FontUtils {
    private const val FONT_DIR_NAME = "fonts"

    // SAF로 선택한 Uri의 파일을 내부 저장소로 복사하고, 절대경로를 반환합니다.
    fun copyFontToInternalStorage(context: Context, uri: Uri): String? {
        val contentResolver = context.contentResolver
        val fileName = getFileName(context, uri) ?: "custom_font_${System.currentTimeMillis()}.ttf"
        val fontDir = File(context.filesDir, FONT_DIR_NAME)
        if (!fontDir.exists()) {
            fontDir.mkdirs()
        }
        val targetFile = File(fontDir, fileName)
        
        return try {
            contentResolver.openInputStream(uri)?.use { inputStream ->
                FileOutputStream(targetFile).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            targetFile.absolutePath
        } catch (e: Exception) {
            android.util.Log.e("FontUtils", "Failed to copy font: ${e.message}", e)
            null
        }
    }

    // URI에서 파일명 추출
    private fun getFileName(context: Context, uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            try {
                if (cursor != null && cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        result = cursor.getString(nameIndex)
                    }
                }
            } finally {
                cursor?.close()
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/') ?: -1
            if (cut != -1) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }

    // 복사된 사용자 정의 폰트 목록 반환
    fun getCustomFonts(context: Context): List<File> {
        val fontDir = File(context.filesDir, FONT_DIR_NAME)
        if (!fontDir.exists()) return emptyList()
        return fontDir.listFiles { _, name ->
            val lower = name.lowercase()
            lower.endsWith(".ttf") || lower.endsWith(".otf")
        }?.toList() ?: emptyList()
    }

    // Compose FontFamily를 로드합니다.
    fun getSubtitleFontFamily(fontValue: String?): FontFamily {
        if (fontValue.isNullOrEmpty()) return FontFamily.Default
        
        return when (fontValue) {
            "serif" -> FontFamily.Serif
            "sans-serif" -> FontFamily.SansSerif
            "monospace" -> FontFamily.Monospace
            else -> {
                try {
                    val file = File(fontValue)
                    if (file.exists()) {
                        FontFamily(Font(file))
                    } else {
                        FontFamily.Default
                    }
                } catch (e: Exception) {
                    android.util.Log.e("FontUtils", "Failed to create FontFamily from file: $fontValue", e)
                    FontFamily.Default
                }
            }
        }
    }

    // Native Typeface를 로드합니다.
    fun getSubtitleTypeface(fontValue: String?): Typeface? {
        if (fontValue.isNullOrEmpty()) return null
        
        return when (fontValue) {
            "serif" -> Typeface.SERIF
            "sans-serif" -> Typeface.SANS_SERIF
            "monospace" -> Typeface.MONOSPACE
            else -> {
                try {
                    val file = File(fontValue)
                    if (file.exists()) {
                        Typeface.createFromFile(file)
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    android.util.Log.e("FontUtils", "Failed to create Typeface from file: $fontValue", e)
                    null
                }
            }
        }
    }
}
