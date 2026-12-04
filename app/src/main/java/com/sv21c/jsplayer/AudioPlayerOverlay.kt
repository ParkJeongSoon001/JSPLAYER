package com.sv21c.jsplayer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun decodeSampledBitmapFromByteArray(bytes: ByteArray, reqWidth: Int = 512, reqHeight: Int = 512): android.graphics.Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    } catch (e: Exception) {
        null
    }
}

fun decodeSampledBitmapFromFile(filePath: String, reqWidth: Int = 512, reqHeight: Int = 512): android.graphics.Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, options)
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        BitmapFactory.decodeFile(filePath, options)
    } catch (e: Exception) {
        null
    }
}

private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    val (height: Int, width: Int) = options.outHeight to options.outWidth
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
        val halfHeight: Int = height / 2
        val halfWidth: Int = width / 2
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

@Composable
fun AudioPlayerOverlay(
    modifier: Modifier = Modifier,
    audioUrl: String,
    title: String,
    player: Player?,
    vlcPlayer: VlcPlayerWrapper?,
    useVlcFallback: Boolean
) {
    val context = LocalContext.current
    var albumArtUri by remember(audioUrl) { mutableStateOf<Uri?>(null) }
    var artworkBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var currentTitle by remember(title) { mutableStateOf(title) }
    var currentArtist by remember { mutableStateOf("") }

    // 1. 로컬 앨범 아트 추출 (비동기)
    LaunchedEffect(audioUrl) {
        val uri = ThumbnailExtractor.extractAlbumArtUri(context, audioUrl)
        if (uri != null) {
            albumArtUri = uri
        }
    }

    // 2. ExoPlayer 메타데이터 수신
    DisposableEffect(player, useVlcFallback) {
        if (player == null || useVlcFallback) return@DisposableEffect onDispose {}

        val listener = object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
                // 제목 갱신
                mediaMetadata.title?.toString()?.let {
                    currentTitle = it
                }
                // 아티스트 갱신
                mediaMetadata.artist?.toString()?.let {
                    currentArtist = it
                }
                // 앨범 아트 바이트 배열 파싱 (다운샘플링 적용)
                mediaMetadata.artworkData?.let { bytes ->
                    try {
                        val bmp = decodeSampledBitmapFromByteArray(bytes, 512, 512)
                        if (bmp != null) {
                            artworkBitmap = bmp
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("AudioPlayerOverlay", "Failed to decode artwork bytes: ${e.message}")
                    }
                }
            }
        }
        player.addListener(listener)
        // 현재 메타데이터 초기 주입
        player.mediaMetadata.title?.toString()?.let { currentTitle = it }
        player.mediaMetadata.artist?.toString()?.let { currentArtist = it }
        player.mediaMetadata.artworkData?.let { bytes ->
            artworkBitmap = decodeSampledBitmapFromByteArray(bytes, 512, 512)
        }

        onDispose {
            player.removeListener(listener)
        }
    }

    // 3. VLC 메타데이터 수신 (VLC 폴백인 경우)
    LaunchedEffect(useVlcFallback, vlcPlayer) {
        if (useVlcFallback && vlcPlayer != null) {
            currentArtist = "VLC 무손실 디코더 재생 중"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F0F1A)) // 세련된 어두운 배경색
    ) {
        // 블러처리된 배경 이미지 (글래스모피즘 분위기 연출)
        if (artworkBitmap != null) {
            Image(
                bitmap = artworkBitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(40.dp),
                contentScale = ContentScale.Crop,
                alpha = 0.25f
            )
        } else if (albumArtUri != null) {
            // 로컬 앨범 아트 캐시 파일 로드 (다운샘플링 적용)
            val bitmap = remember(albumArtUri) {
                try {
                    val p = albumArtUri!!.path
                    if (p != null) decodeSampledBitmapFromFile(p, 512, 512) else null
                } catch (e: Exception) { null }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(40.dp),
                    contentScale = ContentScale.Crop,
                    alpha = 0.25f
                )
            }
        }

        // 그라데이션 어두운 오버레이
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF000000).copy(alpha = 0.6f),
                            Color(0xFF000000).copy(alpha = 0.9f)
                        )
                    )
                )
        )

        // 메인 콘텐츠
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 앨범 아트 카드
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.08f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(20.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (artworkBitmap != null) {
                    Image(
                        bitmap = artworkBitmap!!.asImageBitmap(),
                        contentDescription = "Album Art",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (albumArtUri != null) {
                    val bitmap = remember(albumArtUri) {
                        try {
                            val p = albumArtUri!!.path
                            if (p != null) decodeSampledBitmapFromFile(p, 512, 512) else null
                        } catch (e: Exception) { null }
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Album Art",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        DefaultMusicIcon()
                    }
                } else {
                    DefaultMusicIcon()
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // 곡명 및 아티스트
            Text(
                text = currentTitle,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(0.8f)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (currentArtist.isNotEmpty()) currentArtist else "알 수 없는 아티스트",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White.copy(alpha = 0.6f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(0.8f)
            )
        }
    }
}

@Composable
private fun DefaultMusicIcon() {
    Icon(
        imageVector = Icons.Default.MusicNote,
        contentDescription = "Default Music Icon",
        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
        modifier = Modifier.size(96.dp)
    )
}
