package com.sv21c.jsplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import com.sv21c.jsplayer.R
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.ui.PlayerView
import com.sv21c.jsplayer.ui.theme.JSPLAYERTheme
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import org.jupnp.model.meta.Device
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.media.MediaScannerConnection
import android.widget.Toast
import android.app.RecoverableSecurityException
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jupnp.support.model.DIDLObject
import org.jupnp.support.model.container.Container
import org.jupnp.support.model.item.Item
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import android.content.pm.ActivityInfo
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import android.app.AppOpsManager
import android.content.Context
import kotlin.math.roundToInt

sealed class ScreenState {
    object Home : ScreenState()
    object ServerList : ScreenState()
    object LicensePolicy : ScreenState()
    object Support : ScreenState()
    object Settings : ScreenState()
    data class Browsing(
        val device: Device<*, *, *>,
        val currentContainerId: String,
        val containerName: String
    ) : ScreenState()
    object LocalBrowsing : ScreenState()
    object Favorites : ScreenState()
    // ── SMB / WebDAV ──────────────────────────────────────────────
    data class SmbServerList(val dummy: Unit = Unit) : ScreenState()
    data class WebDavServerList(val dummy: Unit = Unit) : ScreenState()
    data class FtpSftpServerList(val dummy: Unit = Unit) : ScreenState()
    data class NetworkBrowsing(
        val credentials: ServerCredentials,
        val currentPath: String,
        val currentPathName: String
    ) : ScreenState()
    // ─────────────────────────────────────────────────────────────
    data class Playing(
        val videoUrl: String,
        val title: String,
        val subtitleUrl: String? = null,
        val subtitleExtension: String? = null,
        val playlist: List<PlaylistItem> = emptyList(),
        val currentIndex: Int = -1,
        val ftpEncoding: String = "AUTO",
        val httpHeaders: Map<String, String> = emptyMap(),
        val isAudio: Boolean = false
    ) : ScreenState()
}

enum class LocalViewMode {
    ALL_VIDEOS,
    FOLDERS
}

data class NavHistoryItem(val containerId: String, val containerName: String)

data class LocalVideoItem(
    val id: Long,
    val uri: android.net.Uri,
    val title: String,
    val duration: Long,
    val size: Long,
    val path: String?
)

data class PlaylistItem(
    val videoUrl: String,
    val title: String,
    val subtitleUrl: String? = null,
    val subtitleExtension: String? = null,
    val isAudio: Boolean = false
)

private data class NumberedVideoFileName(
    val prefix: String,
    val digits: String,
    val suffix: String,
    val extension: String
)

private data class NumberedVideoMatch(
    val index: Int,
    val expectedFileName: String
)

private val numberedVideoDigitsRegex = Regex("\\d+")
private val bracketedFileTagRegex = Regex("""\[[^\]]*\]""")

private fun parseNumberedVideoFileNames(
    value: String,
    fallbackExtension: String? = null
): List<NumberedVideoFileName> {
    val fileName = value.trim()
        .substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .let { android.net.Uri.decode(it) }
    val extensionStart = fileName.lastIndexOf('.')
    val hasFileExtension = extensionStart > 0 && extensionStart < fileName.lastIndex
    val extension = if (hasFileExtension) fileName.substring(extensionStart) else fallbackExtension ?: return emptyList()

    // Bracketed tags can differ between adjacent episodes (for example [afdaf] vs [fdsafds]).
    val stem = (if (hasFileExtension) fileName.substring(0, extensionStart) else fileName)
        .replace(bracketedFileTagRegex, "")
        .trim()
    return numberedVideoDigitsRegex.findAll(stem).map { match ->
        NumberedVideoFileName(
            prefix = stem.substring(0, match.range.first),
            digits = match.value,
            suffix = stem.substring(match.range.last + 1),
            extension = extension
        )
    }.toList()
}

private fun numberedVideoFileNamesFor(title: String, videoUrl: String): List<NumberedVideoFileName> {
    val urlPath = android.net.Uri.parse(videoUrl).path.orEmpty()
    val urlFileName = urlPath.substringAfterLast('/')
    val urlExtensionStart = urlFileName.lastIndexOf('.')
    val urlExtension = if (urlExtensionStart > 0 && urlExtensionStart < urlFileName.lastIndex) {
        urlFileName.substring(urlExtensionStart)
    } else {
        null
    }

    val fromTitle = parseNumberedVideoFileNames(title, urlExtension)
    if (fromTitle.isNotEmpty()) return fromTitle

    // DLNA playback URLs use server-side numeric IDs (for example /v/NDLNA/133.mkv),
    // which are not the original filename sequence and must not be incremented.
    if (urlPath.contains("/v/NDLNA/", ignoreCase = true)) return emptyList()
    return parseNumberedVideoFileNames(videoUrl)
}

private fun findNextNumberedVideo(
    currentTitle: String,
    currentUrl: String,
    playlist: List<PlaylistItem>
): NumberedVideoMatch? {
    val currentNames = numberedVideoFileNamesFor(currentTitle, currentUrl).asReversed()
    if (currentNames.isEmpty()) return null

    val playlistNames = playlist.mapIndexed { index, item ->
        val names = numberedVideoFileNamesFor(item.title, item.videoUrl)
        index to names
    }

    for (currentName in currentNames) {
        val currentNumber = currentName.digits.toLongOrNull() ?: continue
        if (currentNumber == Long.MAX_VALUE) continue
        val nextDigits = (currentNumber + 1L).toString().padStart(currentName.digits.length, '0')
        val expectedFileName = currentName.prefix + nextDigits + currentName.suffix + currentName.extension

        val match = playlistNames.firstOrNull { (index, itemNames) ->
            !playlist[index].isAudio && itemNames.any { itemName ->
                itemName.prefix.equals(currentName.prefix, ignoreCase = true) &&
                    itemName.suffix.equals(currentName.suffix, ignoreCase = true) &&
                    itemName.extension.equals(currentName.extension, ignoreCase = true) &&
                    itemName.digits == nextDigits
            }
        }
        if (match != null) return NumberedVideoMatch(match.first, expectedFileName)
    }
    return null
}

class MainActivity : ComponentActivity() {
    private val devices = mutableStateListOf<Device<*, *, *>>()
    private lateinit var dlnaManager: DLNAManager
    // onBackPressAction: 빈 람다로 초기화 — null 없이 항상 안전 호출 가능
    private var onBackPressAction: () -> Unit = {}

    // ── DLNA 캐스팅 (DMR) ────────────────────────────────────────
    internal lateinit var rendererManager: DLNARendererManager
    val rendererDevices = mutableStateListOf<Device<*, *, *>>()
    val isCasting = mutableStateOf(false)
    val currentRenderer = mutableStateOf<Device<*, *, *>?>(null)
    private var localHttpServer: LocalHttpServer? = null

    // ── PIP (Picture-in-Picture) ─────────────────────────────────
    val isInPipMode = mutableStateOf(false)
    private var wasInPipMode = false
    private var pipExoPlayer: ExoPlayer? = null
    private var isVideoScreenActive = false
    private var pipAspectRatio = Rational(16, 9)
    private var pipSeekIntervalMs = 10_000L
    private var pipIsPlaying = true
    private var pipSeekBackwardAction: (() -> Unit)? = null
    private var pipTogglePlaybackAction: (() -> Boolean)? = null
    private var pipSeekForwardAction: (() -> Unit)? = null
    private data class FloatingPlayerRequest(
        val useVlc: Boolean,
        val title: String,
        val seekSeconds: Int,
        val videoWidth: Int,
        val videoHeight: Int
    )
    private var pendingFloatingPlayerRequest: FloatingPlayerRequest? = null
    private var overlaySettingsLaunched = false

    private val pipBroadcastReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                PIP_ACTION_PLAY_PAUSE -> {
                    val isPlaying = pipTogglePlaybackAction?.invoke() ?: run {
                        val player = pipExoPlayer ?: return
                        if (player.isPlaying) player.pause() else player.play()
                        player.isPlaying
                    }
                    updatePipActions(isPlaying)
                }
                PIP_ACTION_SEEK_BACK -> pipSeekBackwardAction?.invoke() ?: seekPipPlayer(-pipSeekIntervalMs)
                PIP_ACTION_SEEK_FORWARD -> pipSeekForwardAction?.invoke() ?: seekPipPlayer(pipSeekIntervalMs)
            }
        }
    }

    // 외부 앱에서 동영상 파일 열기(ACTION_VIEW)로 전달된 URI
    private val pendingVideoUri = mutableStateOf<android.net.Uri?>(null)

    private val codecInstallResultMessage = mutableStateOf<String?>(null)
    private val codecZipPickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        uri?.let {
            lifecycleScope.launch {
                val result = CodecZipInstaller.installFromZip(this@MainActivity, it)
                if (result.success) {
                    // 설치 성공 직후 다시 로딩 시도 (현재 세션에서 사용 가능하도록)
                    val loaded = FfmpegLoader.initialize(this@MainActivity)
                    codecInstallResultMessage.value = "설치 성공: 코덱이 성공적으로 설치 및 로드되었습니다." +
                        if (loaded) "\n(즉시 적용됨)" else "\n(적용을 위해 앱 재시작을 권장합니다)"
                } else {
                    codecInstallResultMessage.value = "설치 실패: ${result.message}"
                }
            }
        }
    }

    /**
     * ACTION_VIEW intent에서 동영상 URI를 추출하여 pendingVideoUri에 저장.
     * Compose에서 LaunchedEffect로 관찰하여 자동 재생.
     */
    private fun handleIncomingIntent(intent: android.content.Intent?) {
        if (intent?.action == android.content.Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null) {
                android.util.Log.d("MainActivity", "[EXTERNAL] 외부 동영상 URI 수신: $uri")
                pendingVideoUri.value = uri
            }
        }
    }

    /** Returns the display name supplied by a content provider (usually the real file name). */
    private fun queryIncomingDisplayName(uri: Uri): String? {
        if (uri.scheme != "content") return null
        return try {
            contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index < 0) return@use null
                cursor.getString(index)?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "[EXTERNAL] 파일 표시명 조회 실패: ${e.message}")
            null
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    // TV OS는 finish() / finishAffinity() / finishAndRemoveTask() 중 어느 것이든
    // 사용할 수 있으므로 모두 차단법.
    private var allowFinish = false
    override fun finish() {
        if (allowFinish) { super.finish() }
        else {
            android.util.Log.d("MainActivity", "[BACK] finish() 차단")
        }
    }
    override fun finishAffinity() {
        if (allowFinish) { super.finishAffinity() }
        else {
            android.util.Log.d("MainActivity", "[BACK] finishAffinity() 차단")
        }
    }
    override fun finishAndRemoveTask() {
        if (allowFinish) { super.finishAndRemoveTask() }
        else {
            android.util.Log.d("MainActivity", "[BACK] finishAndRemoveTask() 차단")
        }
    }

    // ─── 뒤로가기 핵심 처리 ───────────────────────────────────────────
    private var lastBackHandledAt = 0L
    private fun handleBackPress() {
        val now = System.currentTimeMillis()
        if (now - lastBackHandledAt < 400) return
        lastBackHandledAt = now
        android.util.Log.d("MainActivity", "[BACK] handleBackPress 호출")
        onBackPressAction()
    }

    // [경로 A] dispatchKeyEvent: TV 하드웨어 BACK/ESCAPE 키를 뷰 계층 전에 캡처
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
            event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == android.view.KeyEvent.ACTION_UP) {
                handleBackPress()
            }
            return true // DOWN/UP 모두 소비 → 시스템이 finish() 호출 불가
        }
        return super.dispatchKeyEvent(event)
    }

    // [경로 B] onBackPressed: 구형 TV OS가 dispatchKeyEvent 우회 후 직접 호출하는 경우
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        handleBackPress() // super 절대 호출 안 함 → finish() 차단
    }

    companion object {
        const val PIP_ACTION_PLAY_PAUSE = "com.sv21c.jsplayer.PIP_PLAY_PAUSE"
        const val PIP_ACTION_SEEK_BACK = "com.sv21c.jsplayer.PIP_SEEK_BACK"
        const val PIP_ACTION_SEEK_FORWARD = "com.sv21c.jsplayer.PIP_SEEK_FORWARD"
        init {
            System.setProperty("java.net.preferIPv4Stack", "true")
            System.setProperty("org.slf4j.simpleLogger.logFile", "System.out")
            System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "trace")
            System.setProperty("org.slf4j.simpleLogger.showDateTime", "true")
            System.setProperty("org.slf4j.simpleLogger.showThreadName", "true")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 추가 코덱 동적 로딩 초기화 (Media3 구성 요소 로드 전 최우선 실행)
        FfmpegLoader.initialize(this)
        
        // 디바이스 내 사용 가능한 모든 MPEG-4 관련 디코더 목록 로깅 (디버그용)
        try {
            val list = android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS)
            for (info in list.codecInfos) {
                if (!info.isEncoder) {
                    val supported = info.supportedTypes.filter { it.contains("mp4v", ignoreCase = true) || it.contains("mpeg4", ignoreCase = true) }
                    if (supported.isNotEmpty()) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            android.util.Log.w("ExoPlayer_Debug", "📱 Found MPEG4 decoder: ${info.name} (HW:${info.isHardwareAccelerated}, SWOnly:${info.isSoftwareOnly}, Types:$supported)")
                        } else {
                            android.util.Log.w("ExoPlayer_Debug", "📱 Found MPEG4 decoder: ${info.name} (Types:$supported)")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ExoPlayer_Debug", "Error logging codecs", e)
        }
        
        super.onCreate(savedInstanceState)

        // [경로 C] OnBackPressedCallback: 스마트폰 제스처 뒤로가기 (API 33+ 필수!)
        // Android 13+에서 제스처 뒤로가기는 KeyEvent를 보내지 않고
        // OnBackPressedDispatcher를 직접 호출함 → 이 콜백이 없으면 finish() 가 불림!
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackPress()
            }
        })



        // 외부 앱에서 동영상 열기 intent 처리
        handleIncomingIntent(intent)
        
        // (원래 위치인 여기에도 남겨두거나 위로 완전히 옮겼으므로 삭제 가능하지만, 안전을 위해 중복 호출도 무방함)
        // FfmpegLoader.initialize(this) 

        // PIP 브로드캐스트 리시버 등록
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val pipFilter = IntentFilter().apply {
                addAction(PIP_ACTION_PLAY_PAUSE)
                addAction(PIP_ACTION_SEEK_BACK)
                addAction(PIP_ACTION_SEEK_FORWARD)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(pipBroadcastReceiver, pipFilter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(pipBroadcastReceiver, pipFilter)
            }
        }

        
        dlnaManager = DLNAManager(
            context = this,
            onDeviceAdded = { device ->
                runOnUiThread {
                    val typeStr = device.type?.type ?: "Unknown"
                    val hasContentDirectory = device.findService(org.jupnp.model.types.UDAServiceType("ContentDirectory")) != null
                    val isMediaServer = typeStr.contains("MediaServer", ignoreCase = true) || hasContentDirectory
                    
                    if (isMediaServer) {
                        if (devices.none { it.identity.udn == device.identity.udn }) {
                            devices.add(device)
                        }
                    }
                }
            },
            onDeviceRemoved = { device ->
                runOnUiThread {
                    devices.removeIf { it.identity.udn == device.identity.udn }
                }
            }
        )

        // ── DLNA 렌더러 매니저 (캐스팅용) 초기화 ──────────────────
        rendererManager = DLNARendererManager(
            context = this,
            onRendererAdded = { device ->
                runOnUiThread {
                    if (rendererDevices.none { it.identity.udn == device.identity.udn }) {
                        rendererDevices.add(device)
                    }
                }
            },
            onRendererRemoved = { device ->
                runOnUiThread {
                    rendererDevices.removeIf { it.identity.udn == device.identity.udn }
                    // 현재 캐스팅 대상이 제거된 경우 캐스팅 중지
                    if (currentRenderer.value?.identity?.udn == device.identity.udn) {
                        isCasting.value = false
                        currentRenderer.value = null
                    }
                }
            }
        )

        // ── 로컬 HTTP 서버 시작 (캐스팅용) ────────────────────────
        try {
            localHttpServer = LocalHttpServer.getInstance(applicationContext)
            localHttpServer?.start()
        } catch (e: Exception) {
            android.util.Log.e("MainActivity", "LocalHttpServer 시작 실패", e)
        }

        // ── OneDrive MSAL 초기화 (비동기) ────────────────────────
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            OneDriveAuthManager.initialize(this@MainActivity)
        }

        enableEdgeToEdge()
        setContent {
            JSPLAYERTheme {
                var showForegroundServicePermissionDialog by remember { mutableStateOf(false) }
                var showPipPermissionDialog by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    if (!checkForegroundServicePermissions()) {
                        showForegroundServicePermissionDialog = true
                    } else if (!isPipPermissionGranted()) {
                        showPipPermissionDialog = true
                    }
                }
                var screenState by remember { mutableStateOf<ScreenState>(ScreenState.Home) }
                val navStack = remember { mutableStateListOf<NavHistoryItem>() }
                var browseItems by remember { mutableStateOf<List<DIDLObject>>(emptyList()) }
                var isLoading by remember { mutableStateOf(false) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                val coroutineScope = rememberCoroutineScope()
                var backPressedTime by remember { mutableStateOf(0L) }
                var browsingDeviceOverride: Device<*, *, *>? by remember { mutableStateOf(null) }
                var localBrowsingActiveMode: Boolean by remember { mutableStateOf(false) }
                var favoritesActiveMode: Boolean by remember { mutableStateOf(false) }
                var localSortOrder by remember { mutableStateOf(SettingsStore.getSortOrder(this@MainActivity)) }
                var networkSortOrder by remember { mutableStateOf(SettingsStore.getSortOrder(this@MainActivity)) }
                var localViewMode by remember { mutableStateOf(SettingsStore.getLocalViewMode(this@MainActivity)) }
                var localSelectedFolder by remember { mutableStateOf<String?>(null) }
                var isSearchingServers by remember { mutableStateOf(false) }
                val lastFocusedIndexMap = remember { mutableStateMapOf<String, Int>() }
                // 외부 앱에서 동영상을 열었는지 추적 (뒤로가기 시 Home으로 복귀)
                var externalVideoMode by remember { mutableStateOf(false) }
                // 영상 플레이어 컨트롤 표시 여부 (Activity 레벨 호이스팅 — triggerBack에서 참조)
                var isVideoControlVisible by remember { mutableStateOf(true) }
                // ── SMB/WebDAV 탐색 스택 & 자격증명 ─────────────────────────
                val networkNavStack = remember { mutableStateListOf<Pair<String, String>>() } // (path, name)
                var networkBrowsingCredentials: ServerCredentials? by remember { mutableStateOf(null) }

                // ── 외부 앱에서 동영상 열기 처리 (ACTION_VIEW) ───────────────
                val externalUri = pendingVideoUri.value
                LaunchedEffect(externalUri) {
                    if (externalUri != null) {
                        // content:// URI의 마지막 경로는 파일명이 아니라 MediaStore ID일 수 있으므로
                        // 먼저 provider의 DISPLAY_NAME을 조회한다.
                        val providerDisplayName = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            queryIncomingDisplayName(externalUri)
                        }
                        val uriFileName = externalUri.lastPathSegment?.takeIf { it.isNotBlank() }
                        val title = providerDisplayName ?: uriFileName ?: "외부 동영상"
                        val titleSource = if (providerDisplayName != null) "OpenableColumns.DISPLAY_NAME" else "URI fallback"
                        android.util.Log.d("MainActivity", "[EXTERNAL] 재생 시작: title=$title, source=$titleSource, uri=$externalUri")
                        localBrowsingActiveMode = false
                        browsingDeviceOverride = null
                        networkBrowsingCredentials = null
                        externalVideoMode = true

                        // IO 스레드에서 자막 검색
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            var localSubUrl: String? = null
                            var localSubExt: String? = null

                            // content:// URI에서 실제 파일 경로 추출
                            var filePath: String? = null
                            try {
                                // 1) content:// URI → DATA 컬럼에서 경로 추출
                                if (externalUri.scheme == "content") {
                                    val projection = arrayOf(android.provider.MediaStore.MediaColumns.DATA)
                                    this@MainActivity.contentResolver.query(externalUri, projection, null, null, null)?.use { cursor ->
                                        if (cursor.moveToFirst()) {
                                            val idx = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
                                            if (idx >= 0) filePath = cursor.getString(idx)
                                        }
                                    }
                                }
                                // 2) file:// URI → 직접 경로
                                if (filePath == null && externalUri.scheme == "file") {
                                    filePath = externalUri.path
                                }
                            } catch (e: Exception) {
                                android.util.Log.d("SubtitleSearch", "[EXTERNAL] 경로 추출 실패: ${e.message}")
                            }

                            android.util.Log.d("SubtitleSearch", "========================================")
                            android.util.Log.d("SubtitleSearch", "[EXTERNAL] Video: $title, Path: $filePath")

                            if (filePath != null) {
                                try {
                                    val file = java.io.File(filePath)
                                    val parent = file.parentFile
                                    val baseName = file.nameWithoutExtension
                                    android.util.Log.d("SubtitleSearch", "[EXTERNAL] BaseName: $baseName, Dir: ${parent?.absolutePath}")

                                    if (parent != null && parent.exists() && parent.isDirectory) {
                                        val subs = parent.listFiles { _, name ->
                                            val lower = name.lowercase()
                                            val isSubExt = lower.endsWith(".smi") || lower.endsWith(".srt") || lower.endsWith(".vtt") || lower.endsWith(".ass") || lower.endsWith(".ssa") || lower.endsWith(".sub")
                                            val itBase = name.substringBeforeLast(".")
                                            isSubExt && (itBase.equals(baseName, ignoreCase = true) || itBase.startsWith(baseName, ignoreCase = true) || baseName.startsWith(itBase, ignoreCase = true))
                                        }
                                        if (subs != null && subs.isNotEmpty()) {
                                            val subFile = preferredSubtitleCandidate(subs.asIterable()) { it.extension }
                                                ?: subs[0]
                                            localSubUrl = "file://" + subFile.absolutePath
                                            localSubExt = subFile.extension.lowercase()
                                            android.util.Log.d("SubtitleSearch", "[EXTERNAL] Found subtitle: $localSubUrl (Ext: $localSubExt)")
                                        } else {
                                            android.util.Log.d("SubtitleSearch", "[EXTERNAL] No matching subtitle found")
                                        }
                                    } else {
                                        android.util.Log.d("SubtitleSearch", "[EXTERNAL] Parent directory not accessible")
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.d("SubtitleSearch", "[EXTERNAL] Error searching subtitle: ${e.message}")
                                }
                            } else {
                                android.util.Log.d("SubtitleSearch", "[EXTERNAL] File path is null, cannot search subtitles")
                            }

                            android.util.Log.d("SubtitleSearch", "========================================")

                            val lowerUrl = externalUri.toString().lowercase()
                            val isAudio = lowerUrl.endsWith(".mp3") || lowerUrl.endsWith(".flac") || lowerUrl.endsWith(".ape") ||
                                          lowerUrl.endsWith(".m4a") || lowerUrl.endsWith(".wav") || lowerUrl.endsWith(".ogg") ||
                                          lowerUrl.endsWith(".aac")
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                screenState = ScreenState.Playing(
                                    videoUrl = externalUri.toString(),
                                    title = title,
                                    subtitleUrl = localSubUrl,
                                    subtitleExtension = localSubExt,
                                    playlist = emptyList(),
                                    currentIndex = -1,
                                    isAudio = isAudio
                                )
                                pendingVideoUri.value = null  // 소비 완료
                            }
                        }
                    }
                }


                fun loadContainer(device: Device<*, *, *>, containerId: String) {
                    try {
                        isLoading = true
                        errorMessage = null
                        dlnaManager.browse(device, containerId) { didl, error ->
                            coroutineScope.launch(Dispatchers.Main) {
                                isLoading = false
                                if (error != null) {
                                    errorMessage = error
                                } else if (didl != null) {
                                    browseItems = didl.containers + didl.items
                                }
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MainActivity", "loadContainer 예외: ${e.message}", e)
                        isLoading = false
                        errorMessage = "로드 실패: ${e.message}"
                    }
                }

                fun goBack() {
                    when (screenState) {
                        is ScreenState.Home -> {
                            // Do nothing or exit
                        }
                        is ScreenState.LocalBrowsing -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.Playing -> {
                        }
                        is ScreenState.Browsing -> {
                            if (navStack.isNotEmpty()) {
                                navStack.removeAt(navStack.lastIndex)
                                if (navStack.isNotEmpty()) {
                                    val previous = navStack.last()
                                    val currentState = screenState as? ScreenState.Browsing ?: return
                                    screenState = ScreenState.Browsing(currentState.device, previous.containerId, previous.containerName)
                                    loadContainer(currentState.device, previous.containerId)
                                } else {
                                    screenState = ScreenState.ServerList
                                }
                            } else {
                                screenState = ScreenState.ServerList
                            }
                        }
                        is ScreenState.Settings -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.LicensePolicy -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.Support -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.Favorites -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.ServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.SmbServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.WebDavServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.FtpSftpServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.NetworkBrowsing -> {
                            val cur = screenState as ScreenState.NetworkBrowsing
                            if (networkNavStack.isNotEmpty()) {
                                networkNavStack.removeAt(networkNavStack.lastIndex)
                                if (networkNavStack.isNotEmpty()) {
                                    val prev = networkNavStack.last()
                                    screenState = ScreenState.NetworkBrowsing(cur.credentials, prev.first, prev.second)
                                } else {
                                    if (favoritesActiveMode) {
                                        favoritesActiveMode = false
                                        screenState = ScreenState.Favorites
                                    } else {
                                        screenState = when (cur.credentials.type) {
                                            "SMB" -> ScreenState.SmbServerList()
                                            "FTP", "SFTP", "FTPS" -> ScreenState.FtpSftpServerList()
                                            "GOOGLE_DRIVE" -> ScreenState.Home
                                            "ONEDRIVE" -> ScreenState.Home
                                            else -> ScreenState.WebDavServerList()
                                        }
                                    }
                                }
                            } else {
                                if (favoritesActiveMode) {
                                    favoritesActiveMode = false
                                    screenState = ScreenState.Favorites
                                } else {
                                    screenState = when (cur.credentials.type) {
                                        "SMB" -> ScreenState.SmbServerList()
                                        "FTP", "SFTP", "FTPS" -> ScreenState.FtpSftpServerList()
                                        "GOOGLE_DRIVE" -> ScreenState.Home
                                        "ONEDRIVE" -> ScreenState.Home
                                        else -> ScreenState.WebDavServerList()
                                    }
                                }
                            }
                        }
                    }
                }

                fun triggerBack() {
                    when (screenState) {
                        is ScreenState.Home -> {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - backPressedTime <= 2000L) {
                                allowFinish = true
                                this@MainActivity.finish()
                            } else {
                                backPressedTime = currentTime
                                android.widget.Toast.makeText(this@MainActivity, "한번 더 누르시면 종료됩니다.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        is ScreenState.Settings -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.LicensePolicy -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.Support -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.Favorites -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.ServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.SmbServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.WebDavServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.FtpSftpServerList -> {
                            screenState = ScreenState.Home
                        }
                        is ScreenState.NetworkBrowsing -> {
                            goBack()
                        }
                        is ScreenState.Playing -> {
                            // 0단계: 캐스팅 중이면 먼저 캐스팅 종료
                            if (isCasting.value) {
                                currentRenderer.value?.let { device ->
                                    rendererManager.stop(device) { _, _ -> }
                                }
                                isCasting.value = false
                                currentRenderer.value = null
                                localHttpServer?.clearSources()
                                return
                            }
                            // 뒤로가기 → 바로 이전 화면으로 이동 (플레이어 종료)
                            isVideoControlVisible = true
                            val cur = screenState
                            if (cur is ScreenState.Playing) {
                                if (favoritesActiveMode) {
                                    favoritesActiveMode = false
                                    screenState = ScreenState.Favorites
                                } else {
                                    // networkBrowsingCredentials가 있으면 NetworkBrowsing으로 복귀
                                    val creds = networkBrowsingCredentials
                                    if (creds != null && networkNavStack.isNotEmpty()) {
                                        val prev = networkNavStack.last()
                                        screenState = ScreenState.NetworkBrowsing(creds, prev.first, prev.second)
                                    } else if (browsingDeviceOverride != null && navStack.isNotEmpty()) {
                                        val prev = navStack.last()
                                        screenState = ScreenState.Browsing(browsingDeviceOverride!!, prev.containerId, prev.containerName)
                                    } else if (localBrowsingActiveMode) {
                                        screenState = ScreenState.LocalBrowsing
                                    } else if (externalVideoMode) {
                                        externalVideoMode = false
                                        screenState = ScreenState.Home
                                    } else {
                                        screenState = ScreenState.ServerList
                                    }
                                }
                            }
                        }
                        is ScreenState.Browsing -> {
                            goBack()
                        }
                        is ScreenState.LocalBrowsing -> {
                            if (localSelectedFolder != null) {
                                localSelectedFolder = null
                            } else if (favoritesActiveMode) {
                                favoritesActiveMode = false
                                localBrowsingActiveMode = false
                                screenState = ScreenState.Favorites
                            } else {
                                screenState = ScreenState.Home
                            }
                        }
                    }
                }

                // ✅ SideEffect: Recomposition마다 최신 상태 반영 (Stale Closure 방지)
                SideEffect {
                    onBackPressAction = {
                        try {
                            android.util.Log.d("MainActivity", "[BACK] triggerBack 호출, 상태: $screenState")
                            triggerBack()
                        } catch (e: Throwable) {
                            android.util.Log.e("MainActivity", "[BACK] triggerBack 예외!", e)
                        }
                    }
                }

                val isTvMode = remember {
                    packageManager.hasSystemFeature("android.software.leanback_launcher") ||
                    packageManager.hasSystemFeature("android.hardware.type.television")
                }
                val context = androidx.compose.ui.platform.LocalContext.current

                val localPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                    onResult = { results ->
                        val allGranted = results.values.all { it }
                        if (allGranted || (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && results[Manifest.permission.READ_MEDIA_VIDEO] == true) || (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU && results[Manifest.permission.READ_EXTERNAL_STORAGE] == true)) {
                            localBrowsingActiveMode = true
                            screenState = ScreenState.LocalBrowsing
                        } else {
                            android.widget.Toast.makeText(context, "권한이 필요합니다.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                val dlnaPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                    onResult = { results ->
                        val allGranted = results.values.all { it }
                        if (allGranted || (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && results[Manifest.permission.NEARBY_WIFI_DEVICES] == true) || (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU && results[Manifest.permission.ACCESS_FINE_LOCATION] == true)) {
                            localBrowsingActiveMode = false
                            isSearchingServers = true
                            dlnaManager.search()
                            screenState = ScreenState.ServerList
                        } else {
                            android.widget.Toast.makeText(context, "근처 기기 검색 권한이 필요합니다.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                fun checkAndRequestPermission(permission: String, launcher: androidx.activity.result.ActivityResultLauncher<Array<String>>, onGranted: () -> Unit) {
                    if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                        onGranted()
                    } else {
                        launcher.launch(arrayOf(permission))
                    }
                }



                // Removed LocalOnBackPressedDispatcherOwner logic as it's replaced by BackHandler(enabled=true) above




                if (showForegroundServicePermissionDialog) {
                    AlertDialog(
                        onDismissRequest = { showForegroundServicePermissionDialog = false },
                        title = { Text("백그라운드 재생 권한 안내") },
                        text = { Text("영상을 백그라운드에서 끊김 없이 재생하려면 포그라운드 서비스 권한이 필요합니다. 설정 화면에서 권한을 확인해 주세요.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showForegroundServicePermissionDialog = false
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", packageName, null)
                                    }
                                    startActivity(intent)
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "설정 화면을 열 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Text("설정으로 이동")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showForegroundServicePermissionDialog = false }) {
                                Text("나중에")
                            }
                        }
                    )
                }

                if (showPipPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = { showPipPermissionDialog = false },
                        title = { Text("PIP(사진 속 사진) 권한 안내") },
                        text = { Text("다른 앱을 사용하는 중에도 영상을 작게 띄워 계속 시청할 수 있습니다. 이 기능을 사용하려면 '사진 속 사진' 권한 허용이 필요합니다.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showPipPermissionDialog = false
                                try {
                                    val intent = Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.parse("package:$packageName"))
                                    startActivity(intent)
                                } catch (e: Exception) {
                                    try {
                                        startActivity(Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS"))
                                    } catch (e2: Exception) {
                                        android.widget.Toast.makeText(context, "PIP 설정 화면을 열 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) {
                                Text("설정으로 이동")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showPipPermissionDialog = false }) {
                                Text("나중에")
                            }
                        }
                    )
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    when (val state = screenState) {
                        is ScreenState.Home -> {
                            HomeScreen(
                                padding = innerPadding, 
                                onLocalClick = {
                                    checkAndRequestPermission(
                                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE,
                                        localPermissionLauncher
                                    ) {
                                        localBrowsingActiveMode = true
                                        screenState = ScreenState.LocalBrowsing
                                    }
                                }, 
                                onDlnaClick = {
                                    val dlnaPerm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) 
                                        "android.permission.NEARBY_WIFI_DEVICES" 
                                    else 
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    
                                    checkAndRequestPermission(dlnaPerm, dlnaPermissionLauncher) {
                                        localBrowsingActiveMode = false
                                        isSearchingServers = true
                                        dlnaManager.search()
                                        screenState = ScreenState.ServerList
                                    }
                                },
                                onSmbClick = {
                                    networkNavStack.clear()
                                    networkBrowsingCredentials = null
                                    screenState = ScreenState.SmbServerList()
                                },
                                onWebDavClick = {
                                    networkNavStack.clear()
                                    networkBrowsingCredentials = null
                                    screenState = ScreenState.WebDavServerList()
                                },
                                onFtpSftpClick = {
                                    networkNavStack.clear()
                                    networkBrowsingCredentials = null
                                    screenState = ScreenState.FtpSftpServerList()
                                },
                                onGoogleDriveSuccess = { account: com.google.android.gms.auth.api.signin.GoogleSignInAccount ->
                                    val navCreds = ServerCredentials(
                                        type = "GOOGLE_DRIVE",
                                        host = "drive.google.com",
                                        username = account.email ?: "Unknown",
                                        password = "",
                                        displayName = "Google Drive"
                                    )
                                    android.util.Log.d("GoogleDrive", "Authentication Success: ${account.email}")
                                    networkNavStack.clear()
                                    networkBrowsingCredentials = navCreds
                                    screenState = ScreenState.NetworkBrowsing(navCreds, "root", "내 드라이브")
                                },
                                onOneDriveClick = {
                                    coroutineScope.launch {
                                        val account = OneDriveAuthManager.signIn(this@MainActivity)
                                        if (account != null) {
                                            val navCreds = ServerCredentials(
                                                type = "ONEDRIVE",
                                                host = "onedrive.live.com",
                                                username = account.username ?: "Unknown",
                                                password = "",
                                                displayName = "OneDrive"
                                            )
                                            android.util.Log.d("OneDrive", "Authentication Success: ${account.username}")
                                            networkNavStack.clear()
                                            networkBrowsingCredentials = navCreds
                                            screenState = ScreenState.NetworkBrowsing(navCreds, "root", "내 OneDrive")
                                        } else {
                                            android.widget.Toast.makeText(this@MainActivity, "OneDrive 로그인이 실패하거나 취소되었습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onSettingsClick = { screenState = ScreenState.Settings },
                                onLicenseClick = { screenState = ScreenState.LicensePolicy },
                                onSupportClick = { screenState = ScreenState.Support },
                                onFavoritesClick = { screenState = ScreenState.Favorites },
                                isTvMode = isTvMode,
                                onZipClick = { codecZipPickerLauncher.launch("application/zip") },
                                codecInstallResultMessage = codecInstallResultMessage.value
                            )
                        }
                        is ScreenState.Favorites -> {
                            FavoritesScreen(
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() },
                                onPlayVideo = { item: FavoriteItem ->
                                    // 즐겨찾기에서 재생 시 네트워크 credentials 복원
                                    if (item.credentialsJson != null) {
                                        try {
                                            val creds = ServerCredentials.fromJson(org.json.JSONObject(item.credentialsJson))
                                            networkBrowsingCredentials = creds
                                        } catch (_: Exception) {}
                                    }
                                    // httpHeaders 복원
                                    val rawHttpHeaders: String? = item.httpHeaders
                                    val headers: Map<String, String> = if (rawHttpHeaders != null) {
                                        try {
                                            val jo: org.json.JSONObject = org.json.JSONObject(rawHttpHeaders)
                                            val keyList = mutableListOf<String>()
                                            val keysIterator = jo.keys()
                                            while (keysIterator.hasNext()) {
                                                keyList.add(keysIterator.next())
                                            }
                                            keyList.associateWith { key -> jo.getString(key) }
                                        } catch (_: Exception) { emptyMap() }
                                    } else emptyMap()
                                    
                                    val isAudio = item.videoUrl.lowercase().let { url ->
                                        url.endsWith(".mp3") || url.endsWith(".flac") || url.endsWith(".ape") ||
                                        url.endsWith(".m4a") || url.endsWith(".wav") || url.endsWith(".ogg") ||
                                        url.endsWith(".aac")
                                    } || item.title.lowercase().let { title ->
                                        title.endsWith(".mp3") || title.endsWith(".flac") || title.endsWith(".ape") ||
                                        title.endsWith(".m4a") || title.endsWith(".wav") || title.endsWith(".ogg") ||
                                        title.endsWith(".aac")
                                    }

                                    // 즐겨찾기에서 재생 시 복귀 플래그 설정
                                    localBrowsingActiveMode = false
                                    browsingDeviceOverride = null
                                    networkNavStack.clear()
                                    favoritesActiveMode = true
                                    
                                    // OneDrive/Google Drive: 임시 URL 만료 → 파일 ID로 새 URL 발급
                                    when (item.sourceType) {
                                        "ONEDRIVE" -> {
                                            kotlinx.coroutines.MainScope().launch {
                                                try {
                                                    val fileId = item.sourcePath
                                                    val freshUrl = OneDriveManager.getDirectDownloadUrl(fileId)
                                                    if (freshUrl != null) {
                                                        // subtitleUrl에 저장된 파일 ID를 다운로드 URL로 변환
                                                        val odSubUrl = if (!item.subtitleUrl.isNullOrEmpty() && !item.subtitleUrl.startsWith("http")) {
                                                            OneDriveManager.getDirectDownloadUrl(item.subtitleUrl)
                                                        } else item.subtitleUrl
                                                        screenState = ScreenState.Playing(
                                                            videoUrl = freshUrl,
                                                            title = item.title,
                                                            subtitleUrl = odSubUrl,
                                                            subtitleExtension = item.subtitleExtension,
                                                            ftpEncoding = item.ftpEncoding,
                                                            httpHeaders = headers,
                                                            isAudio = isAudio
                                                        )
                                                    } else {
                                                        android.widget.Toast.makeText(this@MainActivity, "OneDrive URL 발급 실패. 다시 로그인해주세요.", android.widget.Toast.LENGTH_SHORT).show()
                                                        screenState = ScreenState.Favorites
                                                    }
                                                } catch (e: Exception) {
                                                    android.widget.Toast.makeText(this@MainActivity, "OneDrive 접속 실패: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                                    screenState = ScreenState.Favorites
                                                }
                                            }
                                        }
                                        "GOOGLE_DRIVE" -> {
                                            // Google Drive: 실시간으로 accessToken 발급하여 Authorization 헤더 설정
                                            kotlinx.coroutines.MainScope().launch {
                                                try {
                                                    val account = GoogleDriveAuthManager.getSignedInAccount(this@MainActivity)
                                                    val token = if (account != null) {
                                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                            GoogleDriveManager.getAccessToken(this@MainActivity, account)
                                                        }
                                                    } else null
                                                    
                                                    if (token != null) {
                                                        val streamUrl = GoogleDriveManager.getStreamUrl(item.sourcePath)
                                                        val authHeaders = mapOf("Authorization" to "Bearer $token")
                                                        // subtitleUrl에 저장된 파일 ID를 Google Drive API URL로 변환
                                                        val gdSubUrl = if (!item.subtitleUrl.isNullOrEmpty() && !item.subtitleUrl.startsWith("http")) {
                                                            GoogleDriveManager.getStreamUrl(item.subtitleUrl)
                                                        } else item.subtitleUrl
                                                        screenState = ScreenState.Playing(
                                                            videoUrl = streamUrl,
                                                            title = item.title,
                                                            subtitleUrl = gdSubUrl,
                                                            subtitleExtension = item.subtitleExtension,
                                                            ftpEncoding = item.ftpEncoding,
                                                            httpHeaders = authHeaders, isAudio = isAudio
                                                        )
                                                    } else {
                                                        android.widget.Toast.makeText(this@MainActivity, "Google Drive 인증 실패. 다시 로그인해주세요.", android.widget.Toast.LENGTH_SHORT).show()
                                                        screenState = ScreenState.Favorites
                                                    }
                                                } catch (e: Exception) {
                                                    android.widget.Toast.makeText(this@MainActivity, "Google Drive 접속 실패: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                                    screenState = ScreenState.Favorites
                                                }
                                            }
                                        }
                                        else -> {
                                            screenState = ScreenState.Playing(
                                                videoUrl = item.videoUrl,
                                                title = item.title,
                                                subtitleUrl = item.subtitleUrl,
                                                subtitleExtension = item.subtitleExtension,
                                                ftpEncoding = item.ftpEncoding,
                                                httpHeaders = headers, isAudio = isAudio
                                            )
                                        }
                                    }
                                },
                                onNavigateToFolder = { item: FavoriteItem ->
                                    when (item.sourceType) {
                                        "LOCAL" -> {
                                            localBrowsingActiveMode = true
                                            favoritesActiveMode = true
                                            screenState = ScreenState.LocalBrowsing
                                        }
                                        "SMB", "WEBDAV", "FTP", "FTPS", "SFTP", "GOOGLE_DRIVE", "ONEDRIVE" -> {
                                            if (item.credentialsJson != null) {
                                                try {
                                                    val creds = ServerCredentials.fromJson(org.json.JSONObject(item.credentialsJson))
                                                    networkBrowsingCredentials = creds
                                                    networkNavStack.clear()
                                                    networkNavStack.add(Pair(item.sourcePath, item.title))
                                                    favoritesActiveMode = true
                                                    screenState = ScreenState.NetworkBrowsing(creds, item.sourcePath, item.title)
                                                } catch (e: Exception) {
                                                    android.widget.Toast.makeText(this@MainActivity, "접속 정보를 복원할 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                        "DLNA" -> {
                                            android.widget.Toast.makeText(this@MainActivity, "DLNA 폴더는 기기 검색이 필요합니다.\n홈 → DLNA에서 접속해주세요.", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                        is ScreenState.Settings -> {
                            PassthroughSettingsScreen(
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() }
                            )
                        }
                        is ScreenState.LicensePolicy -> {
                            LicensePolicyScreen(
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() }
                            )
                        }
                        is ScreenState.Support -> {
                            SupportScreen(
                                padding = innerPadding,
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() }
                            )
                        }
                        is ScreenState.ServerList -> {
                            if (isSearchingServers) {
                                LaunchedEffect(Unit) {
                                    kotlinx.coroutines.delay(5000)
                                    isSearchingServers = false
                                }
                            }
                            ServerListScreen(
                                padding = innerPadding,
                                devices = devices,
                                isSearching = isSearchingServers,
                                isTvMode = isTvMode,
                                initialSelectedIndex = lastFocusedIndexMap["ServerList"] ?: 0,
                                onRefresh = {
                                    isSearchingServers = true
                                    dlnaManager.search()
                                },
                                onDeviceClick = { device ->
                                    isSearchingServers = false
                                    browsingDeviceOverride = device
                                    // Save index
                                    val idx = devices.indexOfFirst { it.identity.udn == device.identity.udn }
                                    if (idx != -1) lastFocusedIndexMap["ServerList"] = idx
                                    
                                    screenState = ScreenState.Browsing(device, "0", device.details?.friendlyName ?: "Root")
                                    navStack.clear()
                                    navStack.add(NavHistoryItem("0", "Root"))
                                    loadContainer(device, "0")
                                },
                                onBackClick = { triggerBack() }
                            )
                        }
                        is ScreenState.Browsing -> {
                            browsingDeviceOverride = state.device
                            localBrowsingActiveMode = false
                            BrowseScreen(
                                padding = innerPadding,
                                state = state,
                                items = browseItems,
                                isLoading = isLoading,
                                errorMessage = errorMessage,
                                isTvMode = isTvMode,
                                sortOrder = networkSortOrder,
                                onSortOrderChange = { networkSortOrder = it },
                                initialSelectedIndex = lastFocusedIndexMap[state.currentContainerId] ?: 0,
                                onBackClick = { triggerBack() },
                                onItemClick = { item, index ->
                                    // Save current index before navigating
                                    lastFocusedIndexMap[state.currentContainerId] = index

                                    if (item is Container) {
                                        navStack.add(NavHistoryItem(item.id, item.title))
                                        screenState = ScreenState.Browsing(state.device, item.id, item.title)
                                        loadContainer(state.device, item.id)
                                    } else if (item is Item) {
                                        val resources = item.resources
                                        val videoRes = resources.find { it.protocolInfo.contentFormat.startsWith("video/") || it.protocolInfo.contentFormat.startsWith("audio/") } ?: item.firstResource
                                         val isAudioItem = videoRes?.protocolInfo?.contentFormat?.startsWith("audio/") == true || item.clazz?.value?.startsWith("object.item.audioItem") == true
                                        
                                        var subResUrl: String? = null
                                        var subResExt: String? = null
                                        var subResIsExternalSidecar = false
                                        
                                        // --- VERBOSE LOGGING START ---
                                        android.util.Log.d("SubtitleSearch", "========================================")
                                        android.util.Log.d("SubtitleSearch", "Inspecting Video Item: ${item.title}")
                                        android.util.Log.d("SubtitleSearch", "Video URL: ${videoRes?.value}")
                                        android.util.Log.d("SubtitleSearch", "DLNA Resources (${resources.size}):")
                                        resources.forEachIndexed { index, r ->
                                            android.util.Log.d("SubtitleSearch", "  Res[$index]: format=${r.protocolInfo?.contentFormat}")
                                            android.util.Log.d("SubtitleSearch", "  Res[$index]: addInfo=${r.protocolInfo?.additionalInfo}")
                                            android.util.Log.d("SubtitleSearch", "  Res[$index]: value=${r.value}")
                                        }
                                        android.util.Log.d("SubtitleSearch", "DLNA Properties (${item.properties.size}):")
                                        item.properties.forEach { prop ->
                                            android.util.Log.d("SubtitleSearch", "  Prop: ${prop.descriptorName} = ${prop.value}")
                                        }
                                        android.util.Log.d("SubtitleSearch", "========================================")
                                        // --- VERBOSE LOGGING END ---

                                        // External sidecars must win over subtitle resources embedded in the video item.
                                        val videoTitleForSubtitle = item.title.orEmpty()
                                        val videoBaseForSubtitle = videoTitleForSubtitle.substringBeforeLast('.', videoTitleForSubtitle)
                                        val externalSubtitleItems = browseItems.filterIsInstance<Item>().filter { sibling ->
                                            if (sibling === item) return@filter false
                                            val siblingTitle = sibling.title.orEmpty()
                                            val siblingUrl = sibling.firstResource?.value
                                            val siblingExt = subtitleExtensionFrom(siblingUrl) ?: subtitleExtensionFrom(siblingTitle)
                                            val siblingBase = siblingTitle.substringBeforeLast('.', siblingTitle)
                                            val sameVideo = siblingBase.equals(videoBaseForSubtitle, ignoreCase = true) ||
                                                siblingBase.startsWith("$videoBaseForSubtitle.", ignoreCase = true) ||
                                                videoBaseForSubtitle.startsWith("$siblingBase.", ignoreCase = true)
                                            sameVideo && siblingExt != null && sibling.firstResource?.value != null
                                        }
                                        val orderedExternalSubtitleItems = externalSubtitleItems.sortedBy { sibling ->
                                            subtitleFormatPriority(subtitleExtensionFrom(sibling.firstResource?.value) ?: subtitleExtensionFrom(sibling.title))
                                        }
                                        val preferredExternalSubtitle = preferredSubtitleCandidate(orderedExternalSubtitleItems) { sibling ->
                                            subtitleExtensionFrom(sibling.firstResource?.value) ?: subtitleExtensionFrom(sibling.title)
                                        }
                                        if (preferredExternalSubtitle != null) {
                                            subResUrl = preferredExternalSubtitle.firstResource?.value
                                            subResExt = subtitleExtensionFrom(subResUrl) ?: subtitleExtensionFrom(preferredExternalSubtitle.title)
                                            subResIsExternalSidecar = subResUrl != null
                                            android.util.Log.d("SubtitleSearch", "Selected external sidecar by format priority: ext=$subResExt url=$subResUrl")
                                        }

                                        // Fall back to a subtitle resource advertised on the video item.
                                        val embeddedSub = if (subResUrl == null) resources.find {
                                            val fmt = it.protocolInfo.contentFormat.lowercase()
                                            fmt.contains("srt") || fmt.contains("smi") || fmt.contains("sub") || fmt.contains("ass") ||
                                                subtitleExtensionFrom(it.value) != null
                                        } else null
                                        if (embeddedSub != null) {
                                            subResUrl = embeddedSub.value
                                            val fmt = embeddedSub.protocolInfo.contentFormat.lowercase()
                                            subResExt = when {
                                                fmt.contains("ass") || fmt.contains("ssa") -> "ass"
                                                fmt.contains("smi") || fmt.contains("sami") || subtitleExtensionFrom(embeddedSub.value) == "smi" -> "smi"
                                                else -> subtitleExtensionFrom(embeddedSub.value) ?: "srt"
                                            }
                                            android.util.Log.d("SubtitleSearch", "Found embedded subtitle: $subResUrl (ext: $subResExt)")
                                        }
                                        
                                        // 2. Custom check for Samsung sec:CaptionInfo (common on Synology/NAS)
                                        if (subResUrl == null) {
                                            val captionInfo = item.properties.find { it.descriptorName.contains("CaptionInfo") || it.descriptorName.contains("captionInfo") }
                                            if (captionInfo != null && captionInfo.value != null) {
                                                subResUrl = captionInfo.value.toString()
                                                subResExt = subtitleExtensionFrom(subResUrl) ?: "srt"
                                                android.util.Log.d("SubtitleSearch", "Found sec:CaptionInfo subtitle: $subResUrl (ext: $subResExt)")
                                            }
                                        }
                                        
                                        val url = videoRes?.value
                                        if (url != null) {
                                            // Always use the async downloader to handle SMI encoding issues (EUC-KR to UTF-8) and caching.
                                            isLoading = true
                                            coroutineScope.launch(Dispatchers.IO) {
                                                var verifiedLocalSubPath: String? = null
                                                var verifiedExt: String? = null
                                                
                                                fun tryDownloadSub(targetUrl: String, ext: String): Boolean {
                                                    try {
                                                        android.util.Log.d("SubtitleSearch", "Fetching subtitle: $targetUrl")
                                                        val conn = java.net.URL(targetUrl).openConnection() as java.net.HttpURLConnection
                                                        conn.requestMethod = "GET"
                                                        conn.connectTimeout = 1500
                                                        conn.readTimeout = 2500
                                                        if (conn.responseCode !in 200..299) {
                                                            android.util.Log.d("SubtitleSearch", "Fetch failed: HTTP ${conn.responseCode}")
                                                            return false
                                                        }
                                                        
                                                        val contentType = conn.contentType?.lowercase() ?: ""
                                                        if (contentType.contains("video/")) {
                                                            android.util.Log.d("SubtitleSearch", "Fetch failed: Content-Type is video")
                                                            return false
                                                        }
                                                        val contentLength = conn.contentLengthLong
                                                        if (contentLength > 20_000_000) {
                                                            android.util.Log.d("SubtitleSearch", "Fetch failed: File too large")
                                                            return false // > 20MB is suspicious
                                                        }
                                                        
                                                        val bytes = conn.inputStream.readBytesWithLimit(10 * 1024 * 1024)
                                                        if (bytes.isEmpty()) {
                                                            android.util.Log.d("SubtitleSearch", "Fetch failed: Empty body")
                                                            return false
                                                        }
                                                        
                                                        val sniffEnd = Math.min(bytes.size, 4096)
                                                        val sniffText = String(bytes.copyOfRange(0, sniffEnd), kotlin.text.Charsets.UTF_8).lowercase()
                                                        val isLikelySubtitle = sniffText.contains("<sami") || sniffText.contains("-->") || sniffText.contains("[script info]") || sniffText.contains("dialogue:") || sniffText.contains("webvtt")
                                                        if (!isLikelySubtitle && bytes.size.compareTo(1024 * 1024) > 0) {
                                                            android.util.Log.d("SubtitleSearch", "Fetch failed: Doesn't look like a subtitle")
                                                            return false
                                                        }
                                                        
                                                        // Detect UTF-16 BOM or typical starting bytes
                                                        var text = ""
                                                        val b0 = if (bytes.isNotEmpty()) bytes[0].toInt() and 0xFF else 0
                                                        val b1 = if (bytes.size.compareTo(1) > 0) bytes[1].toInt() and 0xFF else 0
                                                        
                                                        if (b0 == 0xFF && b1 == 0xFE) {
                                                            text = String(bytes, kotlin.text.Charsets.UTF_16LE)
                                                        } else if (b0 == 0xFE && b1 == 0xFF) {
                                                            text = String(bytes, kotlin.text.Charsets.UTF_16BE)
                                                        } else if (b0 == 0x3C && b1 == 0x00) {
                                                            // '<' in UTF-16LE without BOM
                                                            text = String(bytes, kotlin.text.Charsets.UTF_16LE)
                                                        } else if (b0 == 0x00 && b1 == 0x3C) {
                                                            // '<' in UTF-16BE without BOM
                                                            text = String(bytes, kotlin.text.Charsets.UTF_16BE)
                                                        } else {
                                                            text = String(bytes, kotlin.text.Charsets.UTF_8)
                                                            // If it looks broken or is SMI without <sami, try EUC-KR
                                                            if (text.contains("\uFFFD") || (!text.contains("<sami", true) && ext == "smi")) {
                                                                text = String(bytes, java.nio.charset.Charset.forName("EUC-KR"))
                                                            }
                                                        }
                                                        
                                                        // Force ExoPlayer SamiDecoder to parse as UTF-8 since we just saved it as UTF-8
                                                        text = text.replace(Regex("charset=euc-kr", RegexOption.IGNORE_CASE), "charset=utf-8")
                                                        text = text.replace(Regex("charset=\"euc-kr\"", RegexOption.IGNORE_CASE), "charset=\"utf-8\"")
                                                        text = text.replace(Regex("charset=cp949", RegexOption.IGNORE_CASE), "charset=utf-8")
                                                        
                                                        val lowerText = text.lowercase()
                                                        val isSmi = lowerText.contains("<sami")
                                                        val isSrt = lowerText.contains("-->")
                                                        val isAss = lowerText.contains("[script info]") || lowerText.contains("dialogue:") || ext == "ass"
                                                        
                                                        if ((ext == "smi" && isSmi) || isSmi) {
                                                            val srtText = convertSmiToSrt(text)
                                                            val cacheFile = java.io.File(this@MainActivity.cacheDir, "cached_sub_${System.currentTimeMillis()}.srt")
                                                            cacheFile.writeText(srtText, kotlin.text.Charsets.UTF_8)
                                                            verifiedLocalSubPath = "file://" + cacheFile.absolutePath
                                                            verifiedExt = "srt"
                                                            android.util.Log.d("SubtitleSearch", "Successfully downloaded and converted SMI to SRT at $verifiedLocalSubPath")
                                                            return true
                                                        } else if ((ext == "srt" && isSrt) || isSrt) {
                                                            val cacheFile = java.io.File(this@MainActivity.cacheDir, "cached_sub_${System.currentTimeMillis()}.srt")
                                                            cacheFile.writeText(text, kotlin.text.Charsets.UTF_8)
                                                            verifiedLocalSubPath = "file://" + cacheFile.absolutePath
                                                            verifiedExt = "srt"
                                                            android.util.Log.d("SubtitleSearch", "Successfully downloaded SRT to $verifiedLocalSubPath")
                                                            return true
                                                        } else if (isAss) {
                                                            val cacheFile = java.io.File(this@MainActivity.cacheDir, "cached_sub_${System.currentTimeMillis()}.ass")
                                                            cacheFile.writeText(text, kotlin.text.Charsets.UTF_8)
                                                            verifiedLocalSubPath = "file://" + cacheFile.absolutePath
                                                            verifiedExt = "ass"
                                                            android.util.Log.d("SubtitleSearch", "Successfully downloaded ASS to $verifiedLocalSubPath")
                                                            return true
                                                        }
                                                        val snippet = text.take(200).replace('\n', ' ')
                                                        android.util.Log.d("SubtitleSearch", "Fetch failed: Format not recognized. Snippet: $snippet")
                                                        return false
                                                    } catch (e: Exception) {
                                                        android.util.Log.d("SubtitleSearch", "Fetch failed: ${e.message}")
                                                        return false
                                                    }
                                                }

                                                var found = false
                                                // 1. Download a separately listed sidecar first. Its format was chosen ASS > SMI > SRT.
                                                if (subResIsExternalSidecar && subResUrl != null) {
                                                    android.util.Log.d("SubtitleSearch", "Trying preferred external sidecar: ext=$subResExt url=$subResUrl")
                                                    found = tryDownloadSub(subResUrl!!, subResExt ?: "srt")
                                                }

                                                if (!found && subResIsExternalSidecar) {
                                                    for (sibling in orderedExternalSubtitleItems.drop(1)) {
                                                        val candidateUrl = sibling.firstResource?.value ?: continue
                                                        val candidateExt = subtitleExtensionFrom(candidateUrl) ?: subtitleExtensionFrom(sibling.title) ?: continue
                                                        android.util.Log.d("SubtitleSearch", "Preferred external sidecar failed; trying next format: ext=$candidateExt url=$candidateUrl")
                                                        if (tryDownloadSub(candidateUrl, candidateExt)) {
                                                            subResUrl = candidateUrl
                                                            subResExt = candidateExt
                                                            found = true
                                                            break
                                                        }
                                                    }
                                                }
                                                
                                                // 2. Servers sometimes hide sidecars from Browse results. Probe them before
                                                //    accepting an embedded/caption resource advertised on the video item.
                                                if (!found && orderedExternalSubtitleItems.isEmpty()) {
                                                    android.util.Log.d("SubtitleSearch", "Probing hidden external sidecars in ASS > SMI > SRT order")
                                                    for (ext in listOf("ass", "smi", "srt")) {
                                                        val candidateUrl = sidecarSubtitleUrl(url, ext) ?: continue
                                                        if (tryDownloadSub(candidateUrl, ext)) {
                                                            found = true
                                                            subResIsExternalSidecar = true
                                                            break
                                                        }
                                                    }
                                                }

                                                // 3. Use the video item's advertised track only when no external sidecar was found.
                                                if (!found && !subResIsExternalSidecar && subResUrl != null) {
                                                    android.util.Log.d("SubtitleSearch", "No external sidecar found; trying advertised subtitle resource: $subResUrl")
                                                    found = tryDownloadSub(subResUrl!!, subResExt ?: "srt")
                                                }
                                                
                                                kotlinx.coroutines.withContext(Dispatchers.Main) {
                                                    isLoading = false
                                                    // Only use the subResUrl directly if tryDownloadSub failed completely, but usually we just pass the verified offline file
                                                    val finalUrlToPass = if (found) verifiedLocalSubPath else subResUrl
                                                    val finalExtToPass = if (found) verifiedExt else subResExt
                                                    
                                                    // 플레이리스트 구성 (같은 폴더의 동영상 아이템 - 자막 파일 제외)
                                                    val subtitleExts = setOf("srt", "smi", "ass", "ssa", "vtt", "sub", "idx", "txt")
                                                    val videoItems = browseItems.filterIsInstance<Item>().filter { bi ->
                                                        val titleLower = bi.title?.lowercase() ?: ""
                                                        val titleExt = titleLower.substringAfterLast(".", "")
                                                        // 자막 확장자를 가진 아이템은 제외
                                                        if (subtitleExts.contains(titleExt)) return@filter false
                                                        val fmt = bi.resources.find { r -> r.protocolInfo.contentFormat.startsWith("video/") || r.protocolInfo.contentFormat.startsWith("audio/") }
                                                        fmt != null || bi.firstResource != null
                                                    }
                                                    val playlist = videoItems.map { vi ->
                                                        val vRes = vi.resources.find { r -> r.protocolInfo.contentFormat.startsWith("video/") || r.protocolInfo.contentFormat.startsWith("audio/") } ?: vi.firstResource
                                                         val isAudioVi = vRes?.protocolInfo?.contentFormat?.startsWith("audio/") == true || vi.clazz?.value?.startsWith("object.item.audioItem") == true
                                                        
                                                        // FIND SUBTITLE FOR THIS `vi`
                                                        var viSubResUrl: String? = null
                                                        var viSubResExt: String? = null

                                                        val videoTitle = vi.title.orEmpty()
                                                        val baseName = videoTitle.substringBeforeLast('.', videoTitle)
                                                        val externalCandidates = browseItems.filterIsInstance<Item>().filter { sibling ->
                                                            if (sibling === vi) return@filter false
                                                            val siblingTitle = sibling.title.orEmpty()
                                                            val ext = subtitleExtensionFrom(sibling.firstResource?.value) ?: subtitleExtensionFrom(siblingTitle)
                                                            val siblingBase = siblingTitle.substringBeforeLast('.', siblingTitle)
                                                            val sameVideo = siblingBase.equals(baseName, ignoreCase = true) ||
                                                                siblingBase.startsWith("$baseName.", ignoreCase = true) ||
                                                                baseName.startsWith("$siblingBase.", ignoreCase = true)
                                                            sameVideo && ext != null && sibling.firstResource?.value != null
                                                        }
                                                        val externalCandidate = preferredSubtitleCandidate(externalCandidates) { sibling ->
                                                            subtitleExtensionFrom(sibling.firstResource?.value) ?: subtitleExtensionFrom(sibling.title)
                                                        }
                                                        if (externalCandidate != null) {
                                                            viSubResUrl = externalCandidate.firstResource?.value
                                                            viSubResExt = subtitleExtensionFrom(viSubResUrl) ?: subtitleExtensionFrom(externalCandidate.title)
                                                        }

                                                        if (viSubResUrl == null) {
                                                            val viEmbeddedSub = vi.resources.find {
                                                                val fmt = it.protocolInfo.contentFormat.lowercase()
                                                                fmt.contains("srt") || fmt.contains("smi") || fmt.contains("sub") || fmt.contains("ass") ||
                                                                    subtitleExtensionFrom(it.value) != null
                                                            }
                                                            if (viEmbeddedSub != null) {
                                                                viSubResUrl = viEmbeddedSub.value
                                                                val fmt = viEmbeddedSub.protocolInfo.contentFormat.lowercase()
                                                                viSubResExt = when {
                                                                    fmt.contains("ass") || fmt.contains("ssa") -> "ass"
                                                                    fmt.contains("smi") || fmt.contains("sami") || subtitleExtensionFrom(viEmbeddedSub.value) == "smi" -> "smi"
                                                                    else -> subtitleExtensionFrom(viEmbeddedSub.value) ?: "srt"
                                                                }
                                                            }
                                                        }

                                                        if (viSubResUrl == null) {
                                                            val captionInfo = vi.properties.find { it.descriptorName.contains("CaptionInfo") || it.descriptorName.contains("captionInfo") }
                                                            if (captionInfo != null && captionInfo.value != null) {
                                                                viSubResUrl = captionInfo.value.toString()
                                                                viSubResExt = subtitleExtensionFrom(viSubResUrl) ?: "srt"
                                                            }
                                                        }

                                                        PlaylistItem(
                                                            videoUrl = vRes?.value ?: "",
                                                            title = vi.title ?: "Unknown",
                                                            subtitleUrl = viSubResUrl,
                                                            subtitleExtension = viSubResExt, isAudio = isAudioVi
                                                        )
                                                    }
                                                    val playlistIndex = playlist.indexOfFirst { it.videoUrl == url }
                                                    
                                                    screenState = ScreenState.Playing(
                                                        videoUrl = url,
                                                        title = item.title ?: "Playing",
                                                        subtitleUrl = finalUrlToPass,
                                                        subtitleExtension = finalExtToPass,
                                                        playlist = playlist,
                                                        currentIndex = playlistIndex, isAudio = isAudioItem
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        is ScreenState.LocalBrowsing -> {
                            browsingDeviceOverride = null // Reset DLNA device override
                            localBrowsingActiveMode = true
                            LocalBrowserScreen(
                                padding = innerPadding,
                                isTvMode = isTvMode,
                                initialSelectedIndex = lastFocusedIndexMap["LocalBrowsing"] ?: 0,
                                sortOrder = localSortOrder,
                                onSortOrderChange = { localSortOrder = it },
                                viewMode = localViewMode,
                                onViewModeChange = { 
                                    localViewMode = it
                                    SettingsStore.saveLocalViewMode(this@MainActivity, it)
                                },
                                selectedFolder = localSelectedFolder,
                                onSelectedFolderChange = { localSelectedFolder = it },
                                onBackClick = { triggerBack() },
                                onItemClick = { videoItem, index, allVideos ->
                                    // Save index
                                    lastFocusedIndexMap["LocalBrowsing"] = index
                                    
                                    // 플레이리스트는 자막 검색 없이 즉시 구성 (빠른 재생 시작)
                                    val playlist = allVideos.map { v ->
                                        PlaylistItem(
                                            videoUrl = v.uri.toString(),
                                            title = v.title,
                                            subtitleUrl = null,
                                            subtitleExtension = null, isAudio = v.title.lowercase().let { name ->
                                                name.endsWith(".mp3") || name.endsWith(".flac") || name.endsWith(".ape") ||
                                                name.endsWith(".m4a") || name.endsWith(".wav") || name.endsWith(".ogg") ||
                                                name.endsWith(".aac")
                                            }
                                        )
                                    }
                                    
                                    // IO 스레드에서 현재 동영상의 자막만 검색 (ANR 방지)
                                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        // 현재 선택된 동영상의 자막 검색 & 변환
                                        var localSubUrl: String? = null
                                        var localSubExt: String? = null
                                        
                                        android.util.Log.d("SubtitleSearch", "========================================")
                                        android.util.Log.d("SubtitleSearch", "Inspecting Local Video: ${videoItem.title}")
                                        
                                        if (videoItem.path != null) {
                                            try {
                                                val file = java.io.File(videoItem.path)
                                                val parent = file.parentFile
                                                val baseName = file.nameWithoutExtension
                                                android.util.Log.d("SubtitleSearch", "Local path: ${file.absolutePath}, BaseName: $baseName")
                                                
                                                if (parent != null && parent.exists() && parent.isDirectory) {
                                                    val subs = parent.listFiles { _, name -> 
                                                        val lower = name.lowercase()
                                                        val isSubExt = lower.endsWith(".smi") || lower.endsWith(".srt") || lower.endsWith(".vtt") || lower.endsWith(".ass") || lower.endsWith(".ssa") || lower.endsWith(".sub")
                                                        val itBase = name.substringBeforeLast(".")
                                                        isSubExt && (itBase.equals(baseName, ignoreCase = true) || itBase.startsWith(baseName, ignoreCase = true) || baseName.startsWith(itBase, ignoreCase = true))
                                                    }
                                                    if (subs != null && subs.isNotEmpty()) {
                                                        val subFile = preferredSubtitleCandidate(subs.asIterable()) { it.extension }
                                                            ?: subs[0]
                                                        localSubUrl = "file://" + subFile.absolutePath
                                                        localSubExt = subFile.extension.lowercase()
                                                        android.util.Log.d("SubtitleSearch", "Found local subtitle: $localSubUrl (Ext: $localSubExt)")
                                                    } else {
                                                        android.util.Log.d("SubtitleSearch", "No matching subtitle found in directory.")
                                                    }
                                                } else {
                                                    android.util.Log.d("SubtitleSearch", "Parent directory not accessible.")
                                                }
                                            } catch (e: Throwable) {
                                                android.util.Log.d("SubtitleSearch", "Error searching local subtitle: ${e.message}")
                                            }
                                        } else {
                                            android.util.Log.d("SubtitleSearch", "Video path is null, cannot search local subtitles.")
                                        }
                                        
                                        android.util.Log.d("SubtitleSearch", "========================================")
                                        
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                            screenState = ScreenState.Playing(
                                                videoUrl = videoItem.uri.toString(),
                                                title = videoItem.title,
                                                subtitleUrl = localSubUrl,
                                                subtitleExtension = localSubExt,
                                                playlist = playlist,
                                                currentIndex = index, isAudio = videoItem.title.lowercase().let { name ->
                                                     name.endsWith(".mp3") || name.endsWith(".flac") || name.endsWith(".ape") ||
                                                     name.endsWith(".m4a") || name.endsWith(".wav") || name.endsWith(".ogg") ||
                                                     name.endsWith(".aac")
                                                 }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                        is ScreenState.SmbServerList -> {
                            networkBrowsingCredentials = null
                            localBrowsingActiveMode = false
                            browsingDeviceOverride = null
                            NetworkServerListScreen(
                                serverType = "SMB",
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() },
                                onConnect = { creds ->
                                    networkBrowsingCredentials = creds
                                    val rootPath = creds.host.trimEnd('/') + "/"
                                    networkNavStack.clear()
                                    networkNavStack.add(Pair(rootPath, creds.displayName.ifBlank { creds.host }))
                                    screenState = ScreenState.NetworkBrowsing(creds, rootPath, creds.displayName.ifBlank { creds.host })
                                }
                            )
                        }
                        is ScreenState.WebDavServerList -> {
                            networkBrowsingCredentials = null
                            localBrowsingActiveMode = false
                            browsingDeviceOverride = null
                            NetworkServerListScreen(
                                serverType = "WEBDAV",
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() },
                                onConnect = { creds ->
                                    networkBrowsingCredentials = creds
                                    val rootPath = creds.host.trimEnd('/')
                                    networkNavStack.clear()
                                    networkNavStack.add(Pair(rootPath, creds.displayName.ifBlank { creds.host }))
                                    screenState = ScreenState.NetworkBrowsing(creds, rootPath, creds.displayName.ifBlank { creds.host })
                                }
                            )
                        }
                        is ScreenState.FtpSftpServerList -> {
                            networkBrowsingCredentials = null
                            localBrowsingActiveMode = false
                            browsingDeviceOverride = null
                            NetworkServerListScreen(
                                serverType = "FTP_SFTP",
                                isTvMode = isTvMode,
                                onBackClick = { triggerBack() },
                                onConnect = { creds ->
                                    networkBrowsingCredentials = creds
                                    val uri = try { java.net.URI(creds.host) } catch (_: Exception) { null }
                                    val pth = uri?.path?.takeIf { it.isNotBlank() && it != "/" } ?: (if (creds.type == "SFTP") "." else "/")
                                    
                                    networkNavStack.clear()
                                    networkNavStack.add(Pair(pth, creds.displayName.ifBlank { creds.host }))
                                    screenState = ScreenState.NetworkBrowsing(creds, pth, creds.displayName.ifBlank { creds.host })
                                }
                            )
                        }
                        is ScreenState.NetworkBrowsing -> {
                            browsingDeviceOverride = null
                            localBrowsingActiveMode = false
                            NetworkBrowseScreen(
                                credentials = state.credentials,
                                currentPath = state.currentPath,
                                currentPathName = state.currentPathName,
                                isTvMode = isTvMode,
                                sortOrder = networkSortOrder,
                                onSortOrderChange = { networkSortOrder = it },
                                onBackClick = { triggerBack() },
                                onFolderClick = { path, name ->
                                    networkNavStack.add(Pair(path, name))
                                    screenState = ScreenState.NetworkBrowsing(state.credentials, path, name)
                                },
                                onVideoClick = { url, title, subUrl, subExt, playlist, currentIndex, httpHeaders ->
                                     networkBrowsingCredentials = state.credentials
                                     val isAudioItem = playlist.getOrNull(currentIndex)?.isAudio == true ||
                                                       url.lowercase().let { u ->
                                                           u.endsWith(".mp3") || u.endsWith(".flac") || u.endsWith(".ape") ||
                                                           u.endsWith(".m4a") || u.endsWith(".wav") || u.endsWith(".ogg") ||
                                                           u.endsWith(".aac")
                                                       }
                                     screenState = ScreenState.Playing(
                                         videoUrl = url,
                                         title = title,
                                         subtitleUrl = subUrl,
                                         subtitleExtension = subExt,
                                         playlist = playlist,
                                         currentIndex = currentIndex,
                                         ftpEncoding = if (state.credentials.type == "FTP") state.credentials.encoding else "AUTO",
                                         httpHeaders = httpHeaders,
                                         isAudio = isAudioItem
                                     )
                                 }
                            )
                        }
                        is ScreenState.Playing -> {
                            key(state.videoUrl) {
                                VideoPlayerScreen(
                                    padding = innerPadding,
                                    videoUrl = state.videoUrl,
                                    subtitleUrl = state.subtitleUrl,
                                    subtitleExtension = state.subtitleExtension,
                                    title = state.title,
                                    isControlVisible = isVideoControlVisible,
                                    onControlVisibilityChange = { isVideoControlVisible = it },
                                    httpHeaders = state.httpHeaders, isAudio = state.isAudio,
                                    onClose = {
                                        isVideoControlVisible = true // 다음 재생 시 초기화
                                        if (favoritesActiveMode) {
                                            favoritesActiveMode = false
                                            screenState = ScreenState.Favorites
                                        } else {
                                            val creds = networkBrowsingCredentials
                                            if (creds != null && networkNavStack.isNotEmpty()) {
                                                val prev = networkNavStack.last()
                                                screenState = ScreenState.NetworkBrowsing(creds, prev.first, prev.second)
                                            } else if (browsingDeviceOverride != null && navStack.isNotEmpty()) {
                                                val prev = navStack.last()
                                                screenState = ScreenState.Browsing(browsingDeviceOverride!!, prev.containerId, prev.containerName)
                                            } else if (localBrowsingActiveMode) {
                                                screenState = ScreenState.LocalBrowsing
                                            } else if (externalVideoMode) {
                                                externalVideoMode = false
                                                screenState = ScreenState.Home
                                            } else {
                                                screenState = ScreenState.ServerList
                                            }
                                        }
                                    },
                                    playlist = state.playlist,
                                    currentIndex = state.currentIndex,
                                    ftpEncoding = state.ftpEncoding,
                                    onPlayNext = { nextItem, nextIndex ->
                                        android.util.Log.d("AutoPlay", "Playing next: ${nextItem.title} (index=$nextIndex)")
                                        android.util.Log.d("AutoPlay", "  subtitleUrl=${nextItem.subtitleUrl}")
                                        android.util.Log.d("AutoPlay", "  subtitleExt=${nextItem.subtitleExtension}")
                                        screenState = ScreenState.Playing(
                                            videoUrl = nextItem.videoUrl,
                                            title = nextItem.title,
                                            subtitleUrl = nextItem.subtitleUrl,
                                            subtitleExtension = nextItem.subtitleExtension,
                                            playlist = state.playlist,
                                            currentIndex = nextIndex,
                                            ftpEncoding = state.ftpEncoding,
                                            httpHeaders = state.httpHeaders,
                                            isAudio = nextItem.isAudio
                                        )
                                    },
                                    onPlayPrevious = { prevItem ->
                                        val prevIndex = state.currentIndex - 1
                                        android.util.Log.d("AutoPlay", "Playing previous: ${prevItem.title} (index=$prevIndex)")
                                        screenState = ScreenState.Playing(
                                            videoUrl = prevItem.videoUrl,
                                            title = prevItem.title,
                                            subtitleUrl = prevItem.subtitleUrl,
                                            subtitleExtension = prevItem.subtitleExtension,
                                            playlist = state.playlist,
                                            currentIndex = prevIndex,
                                            ftpEncoding = state.ftpEncoding,
                                            httpHeaders = state.httpHeaders,
                                            isAudio = prevItem.isAudio
                                        )
                                    },
                                    // ── 캐스팅 콜백 ──
                                    rendererDevices = rendererDevices.toList(),
                                    isCasting = isCasting.value,
                                    currentRenderer = currentRenderer.value,
                                    onCastToDevice = { device, actualSubtitleUrl, positionMs, burnExternalSubtitle, subtitleOffsetForCastMs, onPreparationProgress, onPreparationComplete ->
                                        val httpServer = localHttpServer
                                        if (httpServer == null) {
                                            onPreparationComplete()
                                            return@VideoPlayerScreen
                                        }
                                        val credentials = networkBrowsingCredentials
                                        val videoUrl = state.videoUrl
                                        val videoTitle = state.title
                                        val effectiveSubUrl = actualSubtitleUrl ?: state.subtitleUrl
                                        // 네트워크 파일 크기 조회가 I/O를 수행하므로 백그라운드에서 실행
                                        val preparationCompleted = java.util.concurrent.atomic.AtomicBoolean(false)
                                        val finishPreparation = {
                                            if (preparationCompleted.compareAndSet(false, true)) {
                                                runOnUiThread { onPreparationComplete() }
                                            }
                                        }
                                        Thread {
                                            android.util.Log.d("Casting", "━━━ 캐스팅 시작 (백그라운드) ━━━")
                                            android.util.Log.d("Casting", "videoUrl: $videoUrl")
                                            android.util.Log.d("Casting", "actualSubtitleUrl(VideoPlayerScreen 전달): $actualSubtitleUrl")
                                            android.util.Log.d("Casting", "state.subtitleUrl(Playing 상태): ${state.subtitleUrl}")
                                            android.util.Log.d("Casting", "effectiveSubUrl(최종 외부자막): $effectiveSubUrl")

                                            // 자막이 있는 경우, 모든 소스(SMB, WebDAV, 로컬 등)를 로컬 UTF-8 SRT로 안전하게 사전 준비
                                            var readySubUrl: String? = null
                                            if (effectiveSubUrl != null) {
                                                try {
                                                    val subLocalFile = if (effectiveSubUrl.startsWith("file://")) {
                                                        val clean = try { android.net.Uri.decode(effectiveSubUrl.removePrefix("file://")) } catch (_: Exception) { effectiveSubUrl.removePrefix("file://") }
                                                        java.io.File(clean)
                                                    } else null

                                                    if (subLocalFile != null && subLocalFile.exists() && subLocalFile.name.endsWith(".srt", ignoreCase = true)) {
                                                        readySubUrl = "file://" + subLocalFile.absolutePath
                                                        android.util.Log.d("Casting", "✅ 기존 로컬 SRT 자막 직접 사용: $readySubUrl")
                                                    } else {
                                                        kotlinx.coroutines.runBlocking {
                                                            val (downUrl, _) = downloadAndProcessSubtitle(
                                                                context = this@MainActivity,
                                                                subtitleUrl = effectiveSubUrl,
                                                                ftpEncoding = state.ftpEncoding,
                                                                httpHeaders = state.httpHeaders,
                                                                providedExtension = state.subtitleExtension
                                                            )
                                                            readySubUrl = downUrl
                                                            android.util.Log.d("Casting", "✅ 캐스팅용 자막 다운로드/변환 완료: $readySubUrl")
                                                        }
                                                    }
                                                } catch (e: Exception) {
                                                    android.util.Log.e("Casting", "자막 사전 준비 실패, 원본 URL 사용: ${e.message}")
                                                    readySubUrl = effectiveSubUrl
                                                }
                                            }

                                            try {
                                                val (streamUrl, streamSubUrl) = httpServer.getStreamableUrl(
                                                    videoUrl,
                                                    readySubUrl,
                                                    credentials,
                                                    forceHttpVideoProxy = burnExternalSubtitle
                                                )
                                                if (streamUrl.isBlank()) {
                                                    android.util.Log.e("Casting", "스트리밍 URL을 생성할 수 없습니다")
                                                    finishPreparation()
                                                    return@Thread
                                                }
                                                android.util.Log.d("Casting", "영상 스트림 URL: $streamUrl")
                                                android.util.Log.d("Casting", "자막 스트림 URL: $streamSubUrl")

                                                val subtitleUrlForBurnIn = readySubUrl
                                                var castVideoUrl = streamUrl
                                                var castSubtitleUrl = streamSubUrl
                                                if (burnExternalSubtitle && subtitleUrlForBurnIn != null) {
                                                    runOnUiThread {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            "외장 자막 영상 변환 중입니다. 수분에서 수십 분 걸릴 수 있습니다.",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                    try {
                                                        val subtitleUri = Uri.parse(subtitleUrlForBurnIn)
                                                        val subtitlePath = if (subtitleUri.scheme == "file") {
                                                            subtitleUri.path
                                                        } else if (subtitleUrlForBurnIn.startsWith("/")) {
                                                            subtitleUrlForBurnIn
                                                        } else null
                                                        val subtitleFile = subtitlePath?.let { java.io.File(it) }
                                                            ?: throw java.io.IOException("로컬 자막 캐시를 찾을 수 없습니다")
                                                        val burnedFile = java.io.File(
                                                            cacheDir,
                                                            "cast_burned_${System.currentTimeMillis()}.mp4"
                                                        )
                                                        SubtitleBurnInTranscoder.transcode(
                                                            context = this@MainActivity,
                                                            inputHttpUrl = streamUrl,
                                                            subtitleFile = subtitleFile,
                                                            subtitleOffsetMs = subtitleOffsetForCastMs,
                                                            outputFile = burnedFile,
                                                            onProgress = { progress ->
                                                                runOnUiThread { onPreparationProgress(progress) }
                                                            }
                                                        )
                                                        val burnedHttpUrl = httpServer.registerLocalFile(
                                                            burnedFile.absolutePath,
                                                            "video/mp4"
                                                        )
                                                        if (burnedHttpUrl.isBlank()) {
                                                            burnedFile.delete()
                                                            throw java.io.IOException("변환된 영상을 캐스팅 서버에 등록하지 못했습니다")
                                                        }
                                                        castVideoUrl = burnedHttpUrl
                                                        castSubtitleUrl = null
                                                        android.util.Log.i("Casting", "외장 자막 포함 영상 등록 완료: $burnedHttpUrl")
                                                    } catch (e: Exception) {
                                                        android.util.Log.e(
                                                            "Casting",
                                                            "자막 입히기 실패, 기존 영상/자막 방식으로 자동 복귀합니다",
                                                            e
                                                        )
                                                        runOnUiThread {
                                                            Toast.makeText(
                                                                this@MainActivity,
                                                                "자막 영상 변환에 실패해 기존 전송 방식으로 진행합니다.",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    }
                                                }
                                                finishPreparation()
                                                rendererManager.castToDevice(
                                                    device = device,
                                                    mediaUrl = castVideoUrl,
                                                    title = videoTitle,
                                                    subtitleUrl = castSubtitleUrl,
                                                    startPositionMs = positionMs,
                                                    onSuccess = {
                                                        runOnUiThread {
                                                            isCasting.value = true
                                                            currentRenderer.value = device
                                                        }
                                                    },
                                                    onFailure = { msg ->
                                                        runOnUiThread {
                                                            android.util.Log.e("Casting", "캐스팅 실패: $msg")
                                                        }
                                                    }
                                                )
                                            } catch (e: Exception) {
                                                finishPreparation()
                                                android.util.Log.e("Casting", "캐스팅 처리 오류: ${e.message}", e)
                                            }
                                        }.start()
                                    },
                                    onStopCasting = {
                                        currentRenderer.value?.let { device ->
                                            rendererManager.stop(device) { _, _ -> }
                                        }
                                        isCasting.value = false
                                        currentRenderer.value = null
                                        localHttpServer?.clearSources()
                                    },
                                    onCastPause = {
                                        currentRenderer.value?.let { device ->
                                            rendererManager.pause(device)
                                        }
                                    },
                                    onCastResume = {
                                        currentRenderer.value?.let { device ->
                                            rendererManager.resume(device)
                                        }
                                    },
                                    onCastSeek = { posMs ->
                                        currentRenderer.value?.let { device ->
                                            rendererManager.seek(device, posMs)
                                        }
                                    },
                                    onSearchRenderers = {
                                        rendererManager.search()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        wasInPipMode = false
        if (overlaySettingsLaunched) {
            overlaySettingsLaunched = false
            val request = pendingFloatingPlayerRequest
            pendingFloatingPlayerRequest = null
            if (request != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(this)) {
                    showFloatingPlayer(
                        request.useVlc,
                        request.title,
                        request.seekSeconds,
                        request.videoWidth,
                        request.videoHeight
                    )
                } else {
                    Toast.makeText(this, "권한이 허용되지 않아 시스템 PiP를 사용하거나 다시 시도해 주세요.", Toast.LENGTH_LONG).show()
                }
            }
        }
        if (!PlayerSingleton.isFloatingPlayerActive) {
            pipExoPlayer?.let { updatePipActions(it.isPlaying) }
        }
    }

    override fun onStart() {
        super.onStart()
        dlnaManager.start()
        rendererManager.start()
    }

    override fun onStop() {
        super.onStop()
        dlnaManager.stop()
        rendererManager.stop()
        if (isInPipMode.value || wasInPipMode) {
            pipExoPlayer?.pause()
            PlayerSingleton.player?.pause()
            isInPipMode.value = false
            wasInPipMode = false
        }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try { unregisterReceiver(pipBroadcastReceiver) } catch (_: Exception) {}
        }
        // 캐스팅 정리
        try {
            if (isCasting.value && currentRenderer.value != null) {
                rendererManager.stop(currentRenderer.value!!) { _, _ -> }
            }
        } catch (_: Exception) {}
        try { localHttpServer?.stop() } catch (_: Exception) {}
        localHttpServer?.clearSources()
        PlayerSingleton.clearActivityViews()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            // UI가 가려지거나 시스템 메모리 압박 시 비필수 캐시 정리
            if (!isCasting.value) {
                localHttpServer?.clearSources()
            }
            if (PlayerSingleton.isVlcActive) {
                PlayerSingleton.player?.let { player ->
                    if (!player.isPlaying) {
                        player.stop()
                        player.clearMediaItems()
                    }
                }
            }
        }
    }

    private fun checkForegroundServicePermissions(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) { // Android 9+
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.FOREGROUND_SERVICE) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { // Android 14+
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    private fun isPipPermissionGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), packageName)
        }
        return status == AppOpsManager.MODE_ALLOWED
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode.value = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            wasInPipMode = true
        } else {
            // 사용자가 PIP 창의 종료(X) 버튼을 눌러 창을 닫은 경우 (액티비티가 종료되거나 STARTED 이전 상태)
            if (isFinishing || lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) {
                pipExoPlayer?.pause()
                PlayerSingleton.player?.pause()
                wasInPipMode = false
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!PlayerSingleton.isFloatingPlayerActive && isVideoScreenActive &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            enterPipMode()
        }
    }

    fun openFloatingPlayerPermissionSettings(
        useVlc: Boolean,
        title: String,
        seekSeconds: Int,
        videoWidth: Int,
        videoHeight: Int
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "이 Android 버전에서는 플로팅 플레이어를 지원하지 않습니다.", Toast.LENGTH_LONG).show()
            return
        }
        pendingFloatingPlayerRequest = FloatingPlayerRequest(
            useVlc, title, seekSeconds, videoWidth, videoHeight
        )
        try {
            overlaySettingsLaunched = true
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (e: Exception) {
            overlaySettingsLaunched = false
            pendingFloatingPlayerRequest = null
            Toast.makeText(this, "오버레이 권한 설정을 열 수 없습니다: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
        }
    }

    fun showFloatingPlayer(
        useVlc: Boolean,
        title: String,
        seekSeconds: Int,
        videoWidth: Int,
        videoHeight: Int
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !Settings.canDrawOverlays(this)) return false

        // Set this before updating PiP params so Android 12+ doesn't also auto-enter system PiP.
        PlayerSingleton.isFloatingPlayerActive = true
        val serviceIntent = Intent(this, PlaybackService::class.java)
        try {
            startService(serviceIntent)
        } catch (e: Exception) {
            PlayerSingleton.isFloatingPlayerActive = false
            Log.e("MainActivity", "플로팅 플레이어 서비스 시작 실패", e)
            Toast.makeText(this, "플로팅 플레이어를 시작할 수 없습니다: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            return false
        }

        val shown = PlaybackService.currentInstance()?.showFloatingPlayer(
            useVlc, title, seekSeconds, videoWidth, videoHeight
        ) == true
        if (!shown) {
            PlayerSingleton.isFloatingPlayerActive = false
            Toast.makeText(this, "플로팅 플레이어를 표시하지 못했습니다. 시스템 PiP를 사용해 주세요.", Toast.LENGTH_LONG).show()
            return false
        }

        updatePipActions(pipExoPlayer?.isPlaying ?: true)
        moveTaskToBack(true)
        return true
    }

    fun setPipPlayer(player: ExoPlayer?) {
        pipExoPlayer = player
        if (player != null) {
            isVideoScreenActive = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                updatePipActions(player.isPlaying)
            }
        } else {
            isVideoScreenActive = false
            clearPipParams()
        }
    }

    fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!isPipPermissionGranted()) {
                Toast.makeText(this, "시스템 PiP 권한이 꺼져 있습니다. 앱 설정에서 PiP를 허용하거나 플로팅 플레이어를 사용해 주세요.", Toast.LENGTH_LONG).show()
                return
            }
            val isPlaying = pipExoPlayer?.isPlaying ?: true
            try {
                enterPictureInPictureMode(buildPipParams(isPlaying))
            } catch (e: Exception) {
                Log.e("MainActivity", "시스템 PiP 시작 실패", e)
                Toast.makeText(this, "시스템 PiP 시작 실패: ${e.message ?: e.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** 영상 비율을 PiP에 반영해 창 안에서 영상이 불필요하게 레터박스되지 않도록 합니다. */
    fun setPipVideoAspectRatio(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val ratio = width.toDouble() / height.toDouble()
        if (ratio !in (1.0 / 2.39)..2.39) return
        pipAspectRatio = Rational(width, height)
        if (isInPipMode.value) updatePipActions(pipExoPlayer?.isPlaying ?: true)
    }

    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio)
            .setActions(buildPipRemoteActions(isPlaying))

        // 확장 PiP 비율을 지정하면 시스템이 큰 확장 창 전환을 허용합니다.
        // 일반 PiP만 사용하도록 expandedAspectRatio는 설정하지 않습니다.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(!PlayerSingleton.isFloatingPlayerActive)
        }
        return builder.build()
    }

    fun updatePipActions(isPlaying: Boolean) {
        pipIsPlaying = isPlaying
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setPictureInPictureParams(buildPipParams(isPlaying))
        }
    }

    /** Compose 터치에 의존하지 않고 PiP 시스템 RemoteAction에서 실제 플레이어를 조작합니다. */
    fun setPipControlActions(
        seekIntervalSeconds: Int,
        seekBackward: () -> Unit,
        togglePlayback: () -> Boolean,
        seekForward: () -> Unit
    ) {
        pipSeekIntervalMs = seekIntervalSeconds.coerceAtLeast(1) * 1_000L
        pipSeekBackwardAction = seekBackward
        pipTogglePlaybackAction = togglePlayback
        pipSeekForwardAction = seekForward
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) updatePipActions(pipIsPlaying)
    }

    private fun seekPipPlayer(offsetMs: Long) {
        val player = pipExoPlayer ?: return
        val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + offsetMs).coerceIn(0L, duration))
    }

    fun clearPipParams() {
        pipExoPlayer = null
        pipSeekBackwardAction = null
        pipTogglePlaybackAction = null
        pipSeekForwardAction = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
                setPictureInPictureParams(params)
            } catch (_: Exception) {}
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipRemoteActions(isPlaying: Boolean): List<RemoteAction> {
        fun action(action: String, requestCode: Int, iconRes: Int, title: String): RemoteAction {
            val pendingIntent = PendingIntent.getBroadcast(
                this,
                requestCode,
                android.content.Intent(action).setPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            return RemoteAction(Icon.createWithResource(this, iconRes), title, title, pendingIntent)
        }

        val seekSeconds = (pipSeekIntervalMs / 1_000L).toInt()
        return listOf(
            action(PIP_ACTION_SEEK_BACK, 1, android.R.drawable.ic_media_rew, "${seekSeconds}초 되감기"),
            action(
                PIP_ACTION_PLAY_PAUSE,
                2,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "일시정지" else "재생"
            ),
            action(PIP_ACTION_SEEK_FORWARD, 3, android.R.drawable.ic_media_ff, "${seekSeconds}초 빨리감기")
        )
    }

    private fun requestPermissions() {
        // Obsolete, removed logic. Permissions are now requested via Composable launchers in HomeScreen.
    }
}

@Composable
fun ExitAppButton() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var activeContext = context
    while (activeContext is android.content.ContextWrapper && activeContext !is android.app.Activity) {
        activeContext = activeContext.baseContext
    }
    val activity = activeContext as? android.app.Activity
    var showExitDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    IconButton(onClick = { showExitDialog = true }) {
        Icon(androidx.compose.material.icons.Icons.Default.Close, contentDescription = "앱 종료", tint = androidx.compose.material3.MaterialTheme.colorScheme.onBackground)
    }

    if (showExitDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { androidx.compose.material3.Text("앱 종료", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = { androidx.compose.material3.Text("앱 종료 하겠습니까?") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showExitDialog = false
                    activity?.finishAffinity()
                    android.os.Process.killProcess(android.os.Process.myPid())
                }) {
                    androidx.compose.material3.Text("예", color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showExitDialog = false }) {
                    androidx.compose.material3.Text("아니오", color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileListViewSettingsDialog(
    onDismiss: () -> Unit,
    context: android.content.Context
) {
    var showPlayHistory by remember { mutableStateOf(SettingsStore.getShowListPlayHistory(context)) }
    var showFileInfo by remember { mutableStateOf(SettingsStore.getShowListFileInfo(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "파일리스트 보기 설정",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("플레이 진행 바 및 시간 표시", style = MaterialTheme.typography.bodyLarge)
                        Text("시청했던 영상의 남은 시간과 진행률 바를 표시합니다.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    Switch(
                        checked = showPlayHistory,
                        onCheckedChange = { 
                            showPlayHistory = it
                            SettingsStore.saveShowListPlayHistory(context, it)
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("파일 상세 정보 표시", style = MaterialTheme.typography.bodyLarge)
                        Text("제목 하단에 총 플레이 시간, 해상도, 파일 크기를 표시합니다.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    Switch(
                        checked = showFileInfo,
                        onCheckedChange = { 
                            showFileInfo = it
                            SettingsStore.saveShowListFileInfo(context, it)
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerListScreen(
    padding: PaddingValues,
    devices: List<Device<*, *, *>>,
    isSearching: Boolean,
    isTvMode: Boolean = false,
    initialSelectedIndex: Int = 0,
    onDeviceClick: (Device<*, *, *>) -> Unit,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showSettings by remember { mutableStateOf(false) }

    if (showSettings) {
        FileListViewSettingsDialog(onDismiss = { showSettings = false }, context = context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(padding)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = "서버 목록 (${devices.size})",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                )
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
            },
            actions = {
                Button(
                    onClick = onRefresh,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("서버 재검색", color = MaterialTheme.colorScheme.onPrimary)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                ExitAppButton()
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        // DLNA 폴더 즐겨찾기 미지원 안내
        Text(
            text = "DLNA는 폴더 즐겨찾기 기능을 지원하지 않습니다.",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()

        LaunchedEffect(devices, isSearching) {
            if (!isSearching && devices.isNotEmpty()) {
                if (initialSelectedIndex in devices.indices) {
                    listState.scrollToItem(initialSelectedIndex)
                }
            }
        }

        if (isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "서버 검색중...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        } else if (devices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(
                    text = "발견된 서버가 없습니다.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(devices) { index, device ->
                    val focusRequester = remember { FocusRequester() }
                    DeviceItem(
                        device = device, 
                        onDeviceClick = { onDeviceClick(device) },
                        focusRequester = focusRequester,
                        isTvMode = isTvMode
                    )
                    
                    if (!isSearching && index == initialSelectedIndex) {
                        LaunchedEffect(Unit) {
                            try { focusRequester.requestFocus() } catch(e:Exception){}
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeviceItem(
    device: Device<*, *, *>, 
    onDeviceClick: (Device<*, *, *>) -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    isTvMode: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val PrimaryColor = MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .onKeyEvent { event ->
                if (event.key == Key.DirectionCenter || event.key == Key.Enter) {
                    if (event.type == KeyEventType.KeyUp) onDeviceClick(device)
                    true
                } else false
            }
            .clickable { onDeviceClick(device) }
            .border(
                width = if (isTvMode && isFocused) 3.dp else 0.dp,
                color = if (isTvMode && isFocused) PrimaryColor else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), shape = androidx.compose.foundation.shape.CircleShape),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBox, // Will import
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                val friendlyName = device.details?.friendlyName ?: "Unknown Server"
                Text(
                    text = friendlyName, 
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = device.identity.toString().take(20) + "...", 
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    padding: PaddingValues,
    state: ScreenState.Browsing,
    items: List<DIDLObject>,
    isLoading: Boolean,
    errorMessage: String?,
    isTvMode: Boolean = false,
    sortOrder: SortOrder,
    onSortOrderChange: (SortOrder) -> Unit,
    initialSelectedIndex: Int = 0,
    onBackClick: () -> Unit,
    onItemClick: (DIDLObject, Int) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }

    val showListPlayHistory = SettingsStore.getShowListPlayHistory(context)
    val showListFileInfo = SettingsStore.getShowListFileInfo(context)

    val sortedItems = remember(items, sortOrder, searchQuery) {
        val filtered = if (searchQuery.isNotEmpty()) {
            items.filter { (it.title ?: "").contains(searchQuery, ignoreCase = true) }
        } else {
            items
        }
        filtered.sortedWith { o1, o2 ->
            val isDir1 = o1 is Container
            val isDir2 = o2 is Container

            if (isDir1 && !isDir2) -1
            else if (!isDir1 && isDir2) 1
            else {
                val name1 = o1.title ?: ""
                val name2 = o2.title ?: ""
                
                // jUPnP DIDLObject date extraction
                fun getDate(obj: DIDLObject): String {
                    return try {
                        obj.properties.find { it.descriptorName == "dc:date" }?.value?.toString() ?: ""
                    } catch (e: Exception) { "" }
                }
                
                val date1 = getDate(o1)
                val date2 = getDate(o2)

                when (sortOrder) {
                    SortOrder.NAME_ASC -> name1.compareTo(name2, ignoreCase = true)
                    SortOrder.NAME_DESC -> name2.compareTo(name1, ignoreCase = true)
                    SortOrder.DATE_DESC -> date2.compareTo(date1) // String comparison for ISO dates usually works
                    SortOrder.DATE_ASC -> date1.compareTo(date2)
                    SortOrder.PLAYED_DESC -> {
                        val url1 = (o1 as? org.jupnp.support.model.item.Item)?.firstResource?.value ?: ""
                        val url2 = (o2 as? org.jupnp.support.model.item.Item)?.firstResource?.value ?: ""
                        val played1 = PlayHistoryStore.getLastPlayed(context, url1)
                        val played2 = PlayHistoryStore.getLastPlayed(context, url2)
                        played2.compareTo(played1)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(padding)
    ) {
        TopAppBar(
            title = { 
                if (isSearchActive) {
                    androidx.compose.material3.TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("이름 검색...", style = MaterialTheme.typography.bodyMedium) },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        singleLine = true,
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                } else {
                    Column {
                        Text(
                            text = state.containerName,
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = sortOrder.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
            },
            actions = {
                if (isSearchActive) {
                    IconButton(onClick = { 
                        searchQuery = ""
                        isSearchActive = false 
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "닫기", tint = MaterialTheme.colorScheme.onBackground)
                    }
                } else {
                    IconButton(onClick = { isSearchActive = true }) {
                        Icon(Icons.Default.Search, contentDescription = "검색", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }

                // 정렬 메뉴 추가
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortOrder.values().forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.displayName) },
                                onClick = {
                                    onSortOrderChange(order)
                                    SettingsStore.saveSortOrder(context, order)
                                    sortMenuExpanded = false
                                },
                                leadingIcon = {
                                    if (sortOrder == order) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }
                }
                ExitAppButton()
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
        
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()

        LaunchedEffect(items, isLoading) {
            if (!isLoading && items.isNotEmpty()) {
                if (initialSelectedIndex in items.indices) {
                    listState.scrollToItem(initialSelectedIndex)
                }
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (errorMessage != null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("에러: $errorMessage", color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("이 폴더는 비어 있습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(sortedItems) { index, item ->
                    val isFolder = item is Container
                    val iconVector = if (isFolder) Icons.Default.List else Icons.Default.PlayArrow
                    val iconTint = if (isFolder) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    
                    var isFocused by remember { mutableStateOf(false) }
                    var isStarFocused by remember { mutableStateOf(false) }
                    val itemFocusRequester = remember { FocusRequester() }
                    val PrimaryColor = MaterialTheme.colorScheme.primary
                    val dlnaFavCtx = androidx.compose.ui.platform.LocalContext.current
                    
                    val dlnaVideoUrl = if (!isFolder && item is Item) {
                        (item.resources.find { it.protocolInfo.contentFormat.startsWith("video/") || it.protocolInfo.contentFormat.startsWith("audio/") } ?: item.firstResource)?.value ?: ""
                    } else ""
                    val dlnaSourcePath = dlnaVideoUrl
                    var isDlnaFav by remember(dlnaVideoUrl, dlnaSourcePath) {
                        mutableStateOf(FavoriteStore.isFavoriteByKey(dlnaFavCtx, dlnaVideoUrl, dlnaSourcePath))
                    }

                    if (!isLoading && index == initialSelectedIndex) {
                        LaunchedEffect(Unit) {
                            try { itemFocusRequester.requestFocus() } catch(e:Exception){}
                        }
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(itemFocusRequester)
                            .onFocusChanged { 
                                isFocused = it.hasFocus 
                                if (!it.hasFocus) isStarFocused = false 
                            }
                            .then(
                                if (isTvMode) {
                                    Modifier
                                        .onKeyEvent { event ->
                                            if (event.key == Key.DirectionCenter || event.key == Key.Enter) {
                                                if (event.type == KeyEventType.KeyUp) {
                                                    if (isStarFocused) {
                                                        val favItem = FavoriteItem(
                                                            id = java.util.UUID.randomUUID().toString(),
                                                            title = item.title ?: "Unknown",
                                                            videoUrl = dlnaVideoUrl,
                                                            isDirectory = isFolder,
                                                            sourceType = "DLNA",
                                                            sourcePath = dlnaSourcePath,
                                                            addedAt = System.currentTimeMillis()
                                                        )
                                                        isDlnaFav = FavoriteStore.toggle(dlnaFavCtx, favItem)
                                                    } else {
                                                        onItemClick(item, index)
                                                    }
                                                }
                                                true
                                            } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight && !isFolder) {
                                                isStarFocused = true
                                                true
                                            } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft && isStarFocused) {
                                                isStarFocused = false
                                                true
                                            } else false
                                        }
                                        .focusable()
                                } else {
                                    Modifier.clickable { onItemClick(item, index) }
                                }
                            )
                            .border(
                                width = if (isTvMode && isFocused) 3.dp else 0.dp,
                                color = if (isTvMode && isFocused) PrimaryColor else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                            ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(iconTint.copy(alpha = 0.15f), shape = androidx.compose.foundation.shape.CircleShape),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            val dlnaContext = androidx.compose.ui.platform.LocalContext.current
                            val videoRes = if (!isFolder && item is Item) {
                                item.resources.find { it.protocolInfo.contentFormat.startsWith("video/") || it.protocolInfo.contentFormat.startsWith("audio/") } ?: item.firstResource
                            } else null
                            val videoUrlForSave = videoRes?.value ?: ""
                            val savedPos = if (videoUrlForSave.isNotEmpty()) PlaybackPositionStore.getPosition(dlnaContext, videoUrlForSave) else 0L

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title ?: "Unknown", 
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (savedPos > 0L) Color(0xFFBB86FC) else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                                )
                                if (!isFolder && item.resources.isNotEmpty()) {
                                    val res = item.firstResource
                                    val durationStr = res?.duration
                                    val durationDisplay = durationStr?.substringBefore(".")?.trim() ?: ""
                                    val resInfo = res?.resolution ?: ""
                                    val sizeVal = res?.size ?: 0L
                                    val sizeDisplay = if (sizeVal > 0) android.text.format.Formatter.formatShortFileSize(dlnaContext, sizeVal) else ""
                                    
                                    val info = listOfNotNull(
                                        durationDisplay.takeIf { it.isNotEmpty() },
                                        resInfo.takeIf { it.isNotEmpty() },
                                        sizeDisplay.takeIf { it.isNotEmpty() }
                                    ).joinToString(" | ")
                                    
                                    if (info.isNotEmpty() && showListFileInfo) {
                                        Text(
                                            text = info, 
                                            style = MaterialTheme.typography.bodySmall, 
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            // 저장된 재생 위치 표시 (시간 + 프로그레스 바)
                            if (savedPos > 0L && showListPlayHistory) {
                                val savedDur = PlaybackPositionStore.getDuration(dlnaContext, videoUrlForSave)
                                Column(
                                    horizontalAlignment = androidx.compose.ui.Alignment.End,
                                    modifier = Modifier.padding(start = 12.dp).width(48.dp)
                                ) {
                                    Text(
                                        text = "▶ " + PlaybackPositionStore.formatPosition(savedPos),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                    if (savedDur > 0L) {
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp)
                                                .background(
                                                    Color.White.copy(alpha = 0.2f),
                                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp)
                                                )
                                        ) {
                                            val progress = (savedPos.toFloat() / savedDur.toFloat()).coerceIn(0f, 1f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(progress)
                                                    .fillMaxHeight()
                                                    .background(
                                                        MaterialTheme.colorScheme.primary,
                                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isFolder) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        if (isFocused && isStarFocused) Color(0xFFFFD700).copy(alpha = 0.3f) else Color.Transparent,
                                        androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        width = if (isFocused && isStarFocused) 2.dp else 0.dp,
                                        color = if (isFocused && isStarFocused) Color.White else Color.Transparent,
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        val favItem = FavoriteItem(
                                            id = java.util.UUID.randomUUID().toString(),
                                            title = item.title ?: "Unknown",
                                            videoUrl = dlnaVideoUrl,
                                            isDirectory = isFolder,
                                            sourceType = "DLNA",
                                            sourcePath = dlnaSourcePath,
                                            addedAt = System.currentTimeMillis()
                                        )
                                        isDlnaFav = FavoriteStore.toggle(dlnaFavCtx, favItem)
                                    },
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isDlnaFav) Icons.Filled.Star else Icons.Default.StarBorder,
                                    contentDescription = "즐겨찾기",
                                    tint = if (isDlnaFav) Color(0xFFFFD700) else Color.Gray.copy(alpha = 0.5f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            } // end if (!isFolder)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipControlButton(
    modifier: Modifier = Modifier,
    label: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = actionLabel, onClick = onClick),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 44.dp, max = 64.dp)
                .height(34.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.16f)),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    padding: PaddingValues,
    videoUrl: String,
    subtitleUrl: String? = null,
    subtitleExtension: String? = null,
    title: String,
    isControlVisible: Boolean,
    onControlVisibilityChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    playlist: List<PlaylistItem> = emptyList(),
    currentIndex: Int = -1,
    ftpEncoding: String = "AUTO",
    httpHeaders: Map<String, String> = emptyMap(),
    onPlayNext: ((PlaylistItem, Int) -> Unit)? = null,
    onPlayPrevious: ((PlaylistItem) -> Unit)? = null,
    // ── 캐스팅 관련 파라미터 ──
    rendererDevices: List<Device<*, *, *>> = emptyList(),
    isCasting: Boolean = false,
    currentRenderer: Device<*, *, *>? = null,
    onCastToDevice: (Device<*, *, *>, String?, Long, Boolean, Long, (Int?) -> Unit, () -> Unit) -> Unit = { _, _, _, _, _, _, done -> done() },
    onStopCasting: () -> Unit = {},
    onCastPause: () -> Unit = {},
    onCastResume: () -> Unit = {},
    onCastSeek: (Long) -> Unit = {},
    onSearchRenderers: () -> Unit = {}
, isAudio: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val mainActivity = context as? com.sv21c.jsplayer.MainActivity
    val isInPipMode = mainActivity?.isInPipMode?.value == true
    val PrimaryColor = MaterialTheme.colorScheme.primary
    val totalButtons = 10
    val hasPrevious = playlist.isNotEmpty() && currentIndex > 0
    val hasNext = playlist.isNotEmpty() && currentIndex >= 0 && currentIndex < playlist.size - 1

    // ── 캐스팅 UI 상태 ──
    var showRendererDialog by remember { mutableStateOf(false) }
    var showFloatingPlayerPermissionDialog by remember { mutableStateOf(false) }
    var castSubtitleBurnIn by remember {
        mutableStateOf(SettingsStore.getCastSubtitleBurnInEnabled(context))
    }
    var castPreparationInProgress by remember { mutableStateOf(false) }
    var castPreparationProgress by remember { mutableStateOf<Int?>(null) }
    var castPreparationStartedAt by remember { mutableLongStateOf(0L) }
    var castPreparationElapsedSeconds by remember { mutableLongStateOf(0L) }
    var castPosition by remember { mutableLongStateOf(0L) }
    var castDuration by remember { mutableLongStateOf(1L) }
    var castIsPlaying by remember { mutableStateOf(true) }
    var castErrorMessage by remember { mutableStateOf<String?>(null) }
    
    // 재생이 실제로 시작되었는지 추적 (한번 플레이된 후 멈췄을 때만 자동 종료)
    var hasStartedPlaying by remember { mutableStateOf(false) }
    var hasHandledPlaybackEnd by remember(videoUrl) { mutableStateOf(false) }

    LaunchedEffect(castPreparationInProgress, castPreparationStartedAt) {
        if (!castPreparationInProgress) return@LaunchedEffect
        while (castPreparationInProgress) {
            castPreparationElapsedSeconds =
                ((android.os.SystemClock.elapsedRealtime() - castPreparationStartedAt) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    // 캐스팅 중 위치 동기화 (1초마다 폴링)
    LaunchedEffect(isCasting, currentRenderer) {
        if (isCasting && currentRenderer != null) {
            hasStartedPlaying = false // 새 장치/캐스팅 시작 시 초기화
            while (true) {
                mainActivity?.let { act ->
                    act.rendererManager.let { manager ->
                        manager.getPositionInfo(
                            currentRenderer,
                            onResult = { pos, dur ->
                                act.runOnUiThread {
                                    castPosition = pos
                                    castDuration = dur.coerceAtLeast(1L)
                                }
                            }
                        )
                        manager.getTransportInfo(
                            currentRenderer,
                            onResult = { state ->
                                act.runOnUiThread {
                                    val isPlaying = state == "PLAYING"
                                    castIsPlaying = isPlaying
                                    
                                    if (isPlaying) {
                                        hasStartedPlaying = true
                                    } else if (hasStartedPlaying && state == "STOPPED") {
                                        // 한 번이라도 재생 후 정지되었다면 영상이 끝났거나 강제 종료된 것이므로 팝업을 닫음
                                        Log.d("CastingOverlay", "영상 재생 완료 또는 강제 정지 감지. 캐스팅 종료.")
                                        onStopCasting()
                                    }
                                }
                            }
                        )
                    }
                }
                delay(1000L)
            }
        }
    }

    // --- Fullscreen & Landscape ---
    DisposableEffect(Unit) {
        val originalOrientation = activity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (activity != null) {
            val window = activity.window
            val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            // 초기: 상태바 + 네비게이션 바 모두 숨김 (transient 모드 — 스와이프로 일시 표시)
            insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
        onDispose {
            if (activity != null) {
                val window = activity.window
                val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                
                // Restore Orientation
                activity.requestedOrientation = originalOrientation
            }
        }
    }

    // --- 컨트롤 표시 시 네비게이션 바(뒤로가기 버튼바) 동기화 ---
    // BEHAVIOR_DEFAULT: 네비게이션 바가 콘텐츠 영역 밖에 고정 배치되어 터치가 정상 동작
    LaunchedEffect(isControlVisible) {
        if (activity != null) {
            val window = activity.window
            val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            if (isControlVisible) {
                // 컨트롤 표시 시: 네비게이션 바를 고정 표시 (터치 가능)
                insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            } else {
                // 컨트롤 숨김 시: transient 모드로 전환 후 숨김
                insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    // --- UI State (isControlVisible는 외부에서 관리됨 — triggerBack에서 컨트롤) ---
    // Button index: 0=이전, 1=-10s, 2=Play/Pause, 3=+10s, 4=다음, 5=Sub-, 6=Sub+, 7=Speed, 8=Close, 9=SeekBar
    var focusedButtonIndex by remember { mutableIntStateOf(2) }
    var subtitleScale by remember { mutableFloatStateOf(SettingsStore.getSubtitleScale(context)) }
    LaunchedEffect(subtitleScale) {
        SettingsStore.saveSubtitleScale(context, subtitleScale)
    }
    // 자막 트랙 선택 UI 상태
    var subtitleTrackLabels by remember { mutableStateOf<List<Triple<String, Boolean, androidx.media3.common.TrackGroup>>>(emptyList()) }
    var isSubtitleDisabled by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showPlayerSettingsDialog by remember { mutableStateOf(false) }
    // 음성 트랙 선택 UI 상태
    var audioTrackLabels by remember { mutableStateOf<List<Triple<String, Boolean, androidx.media3.common.TrackGroup>>>(emptyList()) }
    var showProgressBar by remember { mutableStateOf(SettingsStore.getShowProgressBar(context)) }
    var showPlayTime by remember { mutableStateOf(SettingsStore.getShowPlayTime(context)) }
    var seekTime by remember { mutableIntStateOf(SettingsStore.getSeekTime(context)) }
    var doubleClickSeekTime by remember { mutableIntStateOf(SettingsStore.getDoubleClickSeekTime(context)) }
    var remoteSeekTime by remember { mutableIntStateOf(SettingsStore.getRemoteSeekTime(context)) }
    var bluetoothSeekTime by remember { mutableIntStateOf(SettingsStore.getBluetoothSeekTime(context)) }
    var autoHideTime by remember { mutableIntStateOf(SettingsStore.getAutoHideTime(context)) }
    var userManuallySelectedSubtitle by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(1L) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentSpeed by remember { mutableFloatStateOf(SettingsStore.getPlaybackSpeed(context)) }
    var subtitleOffsetMs by remember { mutableLongStateOf(0L) }
    var useVlcNativeSubtitle by remember { mutableStateOf(false) }
    var pendingVlcStartPositionMs by remember { mutableStateOf<Long?>(null) }
    var hideTimerKey by remember { mutableIntStateOf(0) }
    var isOrientationLocked by remember { mutableStateOf(true) }
    var videoSizeState by remember { mutableStateOf<androidx.media3.common.VideoSize?>(null) }
    var isAssTrack by remember { mutableStateOf(false) }
    
    // orientation 로직을 별도로 분리하여 상태 변화 시 즉각 적용되도록 함
    LaunchedEffect(isOrientationLocked, videoSizeState) {
        val activity = context as? android.app.Activity ?: return@LaunchedEffect
        val videoSize = videoSizeState
        if (!isOrientationLocked) {
            // 해제 모드: 센서에 따라 자유롭게 회전 (상하좌우 모두)
            activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        } else if (videoSize != null) {
            // 잠금 모드: 영상 비율에 따라 자동 고정
            val isRotated = videoSize.unappliedRotationDegrees % 180 != 0
            val actualWidth = if (isRotated) videoSize.height else videoSize.width
            val actualHeight = if (isRotated) videoSize.width else videoSize.height
            
            if (actualWidth > 0 && actualHeight > 0) {
                val isVertical = actualHeight > actualWidth
                if (isVertical) {
                    // 세로 동영상: 세로로 고정 또는 센서 기반 세로 회전
                    activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
                } else {
                    // 가로 동영상: 항상 가로 고정
                    activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }
        } else {
            // videoSize 정보가 없는 경우 (VLC 재생 등), 기본적으로 가로 방향 잠금 처리
            activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    LaunchedEffect(videoSizeState) {
        val videoSize = videoSizeState ?: return@LaunchedEffect
        val isRotated = videoSize.unappliedRotationDegrees % 180 != 0
        val rawWidth = if (isRotated) videoSize.height else videoSize.width
        val height = if (isRotated) videoSize.width else videoSize.height
        val width = (rawWidth * videoSize.pixelWidthHeightRatio).roundToInt()
        mainActivity?.setPipVideoAspectRatio(width, height)
    }
    
    // For Slider Interaction
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }
    
    // For Screen Gestures (Double tap, Drag)
    var isDraggingScreen by remember { mutableStateOf(false) }
    var screenDragPosition by remember { mutableLongStateOf(-1L) }
    var seekIndicatorText by remember { mutableStateOf("") }
    var showSeekIndicator by remember { mutableStateOf(false) }
    var isLongPressing by remember { mutableStateOf(false) }
    var showCenterPauseIcon by remember { mutableStateOf(false) }

    LaunchedEffect(showCenterPauseIcon) {
        if (showCenterPauseIcon) {
            kotlinx.coroutines.delay(500L)
            showCenterPauseIcon = false
        }
    }

    LaunchedEffect(showSeekIndicator, isDraggingScreen) {
        if (showSeekIndicator && !isDraggingScreen) {
            delay(800L)
            showSeekIndicator = false
        }
    }

    var brightnessText by remember { mutableStateOf("") }
    var showBrightnessIndicator by remember { mutableStateOf(false) }
    var isDraggingBrightness by remember { mutableStateOf(false) }

    LaunchedEffect(showBrightnessIndicator, isDraggingBrightness) {
        if (showBrightnessIndicator && !isDraggingBrightness) {
            delay(800L)
            showBrightnessIndicator = false
        }
    }

    var volumeText by remember { mutableStateOf("") }
    var showVolumeIndicator by remember { mutableStateOf(false) }
    var isDraggingVolume by remember { mutableStateOf(false) }
    var currentVolumeFloat by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(showVolumeIndicator, isDraggingVolume) {
        if (showVolumeIndicator && !isDraggingVolume) {
            delay(800L)
            showVolumeIndicator = false
        }
    }

    // For Pinch-to-Zoom (YouTube style)
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffsetX by remember { mutableFloatStateOf(0f) }
    var zoomOffsetY by remember { mutableFloatStateOf(0f) }
    var showZoomIndicator by remember { mutableStateOf(false) }
    var zoomIndicatorText by remember { mutableStateOf("1.0x") }
    var zoomIndicatorTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(zoomIndicatorTrigger) {
        if (showZoomIndicator) {
            delay(1200L)
            showZoomIndicator = false
        }
    }
    
    val currentIsControlVisible by androidx.compose.runtime.rememberUpdatedState(isControlVisible)

    val speeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f) }

    var finalSubtitleUrl by remember { mutableStateOf<String?>(null) }
    var finalSubtitleExt by remember { mutableStateOf<String?>(null) }
    var originalSubtitleUrl by remember { mutableStateOf<String?>(null) }
    var isSubReady by remember { mutableStateOf(false) }
    
    LaunchedEffect(subtitleUrl, videoUrl) {
        isSubReady = false
        subtitleOffsetMs = 0L
        useVlcNativeSubtitle = false
        pendingVlcStartPositionMs = null
        try {
            kotlinx.coroutines.withTimeoutOrNull(10000L) {
                if (subtitleUrl != null) {
                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Processing subtitle: $subtitleUrl (ext=$subtitleExtension)")
            if (subtitleUrl.startsWith("file://") && subtitleUrl.contains("cached_sub")) {
                finalSubtitleUrl = subtitleUrl
                finalSubtitleExt = subtitleExtension
                originalSubtitleUrl = subtitleUrl
                android.util.Log.d("AutoPlay", "VideoPlayerScreen: Using cached subtitle: $finalSubtitleUrl")
                isSubReady = true
            } else {
                val (url, ext) = downloadAndProcessSubtitle(context, subtitleUrl, ftpEncoding = ftpEncoding, httpHeaders = httpHeaders, providedExtension = subtitleExtension)
                if (url != null) {
                    finalSubtitleUrl = url
                    finalSubtitleExt = ext
                    originalSubtitleUrl = url
                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Downloaded and processed subtitle: $finalSubtitleUrl (ext=$finalSubtitleExt)")
                } else {
                    finalSubtitleUrl = subtitleUrl
                    finalSubtitleExt = subtitleExtension
                    originalSubtitleUrl = subtitleUrl
                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Download failed, using raw URL: $finalSubtitleUrl")
                }
                isSubReady = true
            }
        } else {
            // 폴백: subtitleUrl이 null인 경우 비디오 URL 기반으로 자막 프로빙
            android.util.Log.d("AutoPlay", "VideoPlayerScreen: No subtitle URL provided, probing from video URL: $videoUrl")
            val parsedUri = android.net.Uri.parse(videoUrl)
            val isLocalContent = parsedUri.scheme == "content" || parsedUri.scheme == null
            if (isLocalContent) {
                // content:// URI → MediaStore에서 파일 경로를 가져와 로컬 자막 검색
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val projection = arrayOf(android.provider.MediaStore.Video.Media.DATA)
                        context.contentResolver.query(parsedUri, projection, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val dataIdx = cursor.getColumnIndex(android.provider.MediaStore.Video.Media.DATA)
                                if (dataIdx >= 0) {
                                    val filePath = cursor.getString(dataIdx)
                                    if (filePath != null) {
                                        val file = java.io.File(filePath)
                                        val parent = file.parentFile
                                        val baseName = file.nameWithoutExtension
                                        android.util.Log.d("AutoPlay", "VideoPlayerScreen: Local path resolved: $filePath, BaseName: $baseName")
                                        if (parent != null && parent.exists() && parent.isDirectory) {
                                            val subs = parent.listFiles { _, name ->
                                                val lower = name.lowercase()
                                                val isSubExt = lower.endsWith(".smi") || lower.endsWith(".srt") || lower.endsWith(".vtt") || lower.endsWith(".ass") || lower.endsWith(".ssa") || lower.endsWith(".sub") || lower.endsWith(".txt")
                                                val itBase = name.substringBeforeLast(".")
                                                isSubExt && (itBase.equals(baseName, ignoreCase = true) || (itBase.startsWith(baseName, ignoreCase = true) && itBase.getOrNull(baseName.length) == '.'))
                                            }
                                            if (subs != null && subs.isNotEmpty()) {
                                                val subFile = preferredSubtitleCandidate(subs.asIterable()) { it.extension }
                                                    ?: subs[0]
                                                val (url, ext) = downloadAndProcessSubtitle(context, "file://" + subFile.absolutePath, ftpEncoding, httpHeaders, subFile.extension)
                                                if (url != null) {
                                                    finalSubtitleUrl = url
                                                    finalSubtitleExt = ext
                                                    originalSubtitleUrl = url
                                                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Local subtitle found: $url (ext=$ext)")
                                                }
                                            } else {
                                                android.util.Log.d("AutoPlay", "VideoPlayerScreen: No local subtitle found in directory")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: Throwable) {
                        android.util.Log.d("AutoPlay", "VideoPlayerScreen: Error probing local subtitle: ${e.message}")
                    }
                }
            } else {
                // 네트워크 URL → 기존 확장자 기반 프로빙 개선 (디렉토리 리스팅 1회 사용)
                val scheme = parsedUri.scheme?.lowercase() ?: ""
                if (scheme == "ftp" || scheme == "ftps" || scheme == "sftp" || scheme == "smb") {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            val lastSlash = videoUrl.lastIndexOf('/')
                            if (lastSlash > 0) {
                                val parentPathUrl = videoUrl.substring(0, lastSlash + 1)
                                val videoFullName = videoUrl.substring(lastSlash + 1)
                                val lastDot = videoFullName.lastIndexOf('.')
                                val baseName = if (lastDot > 0) videoFullName.substring(0, lastDot) else videoFullName
                                
                                val userInfo = parsedUri.userInfo
                                val username = userInfo?.substringBefore(":") ?: ""
                                val password = userInfo?.substringAfter(":") ?: ""
                                val host = parsedUri.host ?: ""
                                val port = parsedUri.port
                                val isFtps = scheme == "ftps"
                                
                                val subExtensions = listOf("ass", "ssa", "smi", "srt", "vtt", "sub", "txt")
                                var matchedFileName: String? = null
                                var matchedFileUrl: String? = null
                                var matchedExt: String? = null
                                
                                if (scheme == "ftp" || scheme == "ftps") {
                                    val decodedParentPath = android.net.Uri.decode(parsedUri.path ?: "")
                                    val lastSlashDecoded = decodedParentPath.lastIndexOf('/')
                                    val parentDirPath = if (lastSlashDecoded >= 0) decodedParentPath.substring(0, lastSlashDecoded + 1) else "/"
                                    
                                    val listResult = FtpManager.listFiles(
                                        host = host,
                                        port = if (port > 0) port else 21,
                                        username = username,
                                        password = password,
                                        remotePath = parentDirPath,
                                        encoding = ftpEncoding,
                                        isFtps = isFtps
                                    )
                                    
                                    listResult.getOrNull()?.let { items ->
                                        for (ext in subExtensions) {
                                            val targetName = "$baseName.$ext"
                                            val found = items.find { it.name.equals(targetName, ignoreCase = true) }
                                            if (found != null) {
                                                matchedFileName = found.name
                                                matchedFileUrl = parentPathUrl + android.net.Uri.encode(found.name)
                                                matchedExt = ext
                                                break
                                            }
                                        }
                                    }
                                } else if (scheme == "sftp") {
                                    val decodedParentPath = android.net.Uri.decode(parsedUri.path ?: "")
                                    val lastSlashDecoded = decodedParentPath.lastIndexOf('/')
                                    val parentDirPath = if (lastSlashDecoded >= 0) decodedParentPath.substring(0, lastSlashDecoded + 1) else "/"
                                    
                                    val listResult = SftpManager.listFiles(
                                        host = host,
                                        port = if (port > 0) port else 22,
                                        username = username,
                                        password = password,
                                        remotePath = parentDirPath
                                    )
                                    
                                    listResult.getOrNull()?.let { items ->
                                        for (ext in subExtensions) {
                                            val targetName = "$baseName.$ext"
                                            val found = items.find { it.name.equals(targetName, ignoreCase = true) }
                                            if (found != null) {
                                                matchedFileName = found.name
                                                matchedFileUrl = parentPathUrl + android.net.Uri.encode(found.name)
                                                matchedExt = ext
                                                break
                                            }
                                        }
                                    }
                                } else if (scheme == "smb") {
                                    val listResult = SmbManager.listFiles(
                                        smbUrl = parentPathUrl,
                                        username = username,
                                        password = password
                                    )
                                    
                                    listResult.getOrNull()?.let { items ->
                                        for (ext in subExtensions) {
                                            val targetName = "$baseName.$ext"
                                            val found = items.find { it.name.equals(targetName, ignoreCase = true) }
                                            if (found != null) {
                                                matchedFileName = found.name
                                                matchedFileUrl = found.path
                                                matchedExt = ext
                                                break
                                            }
                                        }
                                    }
                                }
                                
                                if (matchedFileUrl != null && matchedExt != null) {
                                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Subtitle matched via Directory list: $matchedFileUrl")
                                    val (url, ext) = downloadAndProcessSubtitle(context, matchedFileUrl!!, ftpEncoding, httpHeaders, matchedExt)
                                    if (url != null) {
                                        finalSubtitleUrl = url
                                        finalSubtitleExt = ext
                                        originalSubtitleUrl = url
                                    }
                                } else {
                                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: No matching subtitle found in remote directory")
                                }
                            }
                        } catch (e: Throwable) {
                            android.util.Log.e("AutoPlay", "VideoPlayerScreen: Error during directory-based subtitle probing", e)
                        }
                    }
                } else {
                    // HTTP 등의 프로토콜은 기존의 단일 파일 프로빙 기법 유지
                    val lastSlashIndex = videoUrl.lastIndexOf('/')
                    val lastDotIndex = videoUrl.lastIndexOf('.')
                    if (lastDotIndex > lastSlashIndex && lastDotIndex > 0 && videoUrl.length - lastDotIndex <= 5) {
                        val baseUrl = videoUrl.substring(0, lastDotIndex)
                        var probeFound = false
                        for (probeExt in listOf("ass", "ssa", "smi", "srt", "vtt", "sub", "txt")) {
                            val probeUrl = "$baseUrl.$probeExt"
                            android.util.Log.d("AutoPlay", "VideoPlayerScreen: Probing subtitle: $probeUrl")
                            try {
                                val (url, ext) = downloadAndProcessSubtitle(context, probeUrl, ftpEncoding, httpHeaders, probeExt)
                                if (url != null) {
                                    finalSubtitleUrl = url
                                    finalSubtitleExt = ext
                                    originalSubtitleUrl = url
                                    android.util.Log.d("AutoPlay", "VideoPlayerScreen: Probe found subtitle: $finalSubtitleUrl (ext=$finalSubtitleExt)")
                                    probeFound = true
                                    break
                                }
                            } catch (e: Throwable) {
                                android.util.Log.d("AutoPlay", "VideoPlayerScreen: Probe failed for $probeUrl: ${e.message}")
                            }
                        }
                        if (!probeFound) {
                            android.util.Log.d("AutoPlay", "VideoPlayerScreen: No subtitle found from probing")
                        }
                    }
                }
            }
        }
    } ?: android.util.Log.w("AutoPlay", "VideoPlayerScreen: Subtitle processing timed out (2s limit)")
        } catch (e: Throwable) {
            android.util.Log.e("AutoPlay", "VideoPlayerScreen: Error processing subtitle", e)
        } finally {
            isSubReady = true
        }
    }

    // --- ExoPlayer Retry States ---
    var ffmpegFallbackRetry by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var savedPositionForRetry by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // 실패한 비디오 디코더 블랙리스트 — 재시도 시 다른 디코더 선택을 강제
    var failedVideoDecoders by remember { androidx.compose.runtime.mutableStateOf(setOf<String>()) }
    var lastVideoDecoderName by remember { androidx.compose.runtime.mutableStateOf("") }
    // VLC 폴백 상태 — 모든 Android 디코더 실패 시 VLC LibVLC로 전환
    var useVlcFallback by remember { androidx.compose.runtime.mutableStateOf(false) }
    var isAssFallback by remember { androidx.compose.runtime.mutableStateOf(false) }
    var vlcTargetSeekPosition by remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var lastSeekTriggerTime by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val appContext = remember(context) { context.applicationContext }
    val isSmbAvi = videoUrl.startsWith("smb://", ignoreCase = true) &&
        videoUrl.substringBefore('?').endsWith(".avi", ignoreCase = true)
    val vlcPlayer = remember {
        VlcPlayerWrapper(appContext).apply {
            onError = { msg ->
                (context as? android.app.Activity)?.runOnUiThread {
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                }
                onClose()
            }
        }
    }

    SideEffect {
        PlayerSingleton.vlcPlayer = vlcPlayer
        PlayerSingleton.isVlcActive = useVlcFallback
    }


    // --- Track Selector ---
    val trackSelector = remember(ffmpegFallbackRetry) {
        val selector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(appContext)
        selector.setParameters(
            selector.buildUponParameters()
                .setPreferredTextLanguage("ko")
                .setSelectUndeterminedTextLanguage(true)
        )
        selector
    }

    val exoPlayer = remember(ffmpegFallbackRetry) {
        val passthroughEnabled = SettingsStore.getAudioPassthroughEnabled(appContext)
        val extensionMode = when {
            // ★ FFmpeg 비디오 디코더가 APK에 번들되었으므로 항상 PREFER 사용
            // ExperimentalFfmpegVideoRenderer가 video/mp4v-es(DivX/Xvid), wmv, vp6 등 처리
            ffmpegFallbackRetry == 0 -> {
                android.util.Log.i("ExoPlayer_Debug", "🎬 FFmpeg 비디오 렌더러 우선 모드 (PREFER) — DivX/Xvid 기본 지원")
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            }
            // 1차 재시도: PREFER 유지 + 블랙리스트 적용
            ffmpegFallbackRetry == 1 -> {
                android.util.Log.w("ExoPlayer_Debug", "🔄 FFmpeg 폴백 재시도 #1 → PREFER + 블랙리스트: $failedVideoDecoders")
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            }
            // 2차+ 재시도: ON 모드 + 블랙리스트
            ffmpegFallbackRetry >= 2 -> {
                android.util.Log.w("ExoPlayer_Debug", "🔄 FFmpeg 폴백 재시도 #$ffmpegFallbackRetry → ON 모드 + 블랙리스트: $failedVideoDecoders")
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            }
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }
        // ★ DefaultRenderersFactory 서브클래싱:
        //   buildVideoRenderers() 오버라이드로 ExperimentalFfmpegVideoRenderer를 맨 앞에 삽입
        //   → video/mp4v-es (DivX/Xvid) 재생 시 FFmpeg이 우선 처리
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildVideoRenderers(
                context: android.content.Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: android.os.Handler,
                eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<androidx.media3.exoplayer.Renderer>
            ) {
                // 1) LegacyFfmpegVideoRenderer를 먼저 추가
                //    video/mp4v-es(DivX/Xvid) 등 레거시 MIME에 대해 ffmpegHasDecoder 직접 확인
                try {
                    val ffmpegVideoRenderer = LegacyFfmpegVideoRenderer(
                        allowedVideoJoiningTimeMs,
                        eventHandler,
                        eventListener,
                        MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY
                    )
                    out.add(ffmpegVideoRenderer)
                    android.util.Log.i("ExoPlayer_Debug",
                        "🎬 LegacyFfmpegVideoRenderer 등록 완료 (index=${out.size - 1}) — video/mp4v-es 지원")
                } catch (e: Exception) {
                    android.util.Log.e("ExoPlayer_Debug",
                        "❌ LegacyFfmpegVideoRenderer 생성 실패: ${e.message}")
                }
                // 2) 이후 기본 MediaCodec 비디오 렌더러 추가 (폴백용)
                super.buildVideoRenderers(
                    context, extensionRendererMode, mediaCodecSelector,
                    enableDecoderFallback, eventHandler, eventListener,
                    allowedVideoJoiningTimeMs, out
                )
            }
        }
            .setExtensionRendererMode(extensionMode)
            .setEnableDecoderFallback(true)
        

        // 현재 블랙리스트된 디코더 목록 캡처 (remember 블록 내부에서 사용)
        val currentBlacklist = failedVideoDecoders
            
        val forceHwDecoder = SettingsStore.getForceHwDecoder(context)
        renderersFactory.setMediaCodecSelector(object : androidx.media3.exoplayer.mediacodec.MediaCodecSelector {
            override fun getDecoderInfos(
                mimeType: String,
                requiresSecureDecoder: Boolean,
                requiresTunnelingDecoder: Boolean
            ): MutableList<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> {
                val defaultInfos = androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType,
                    requiresSecureDecoder,
                    requiresTunnelingDecoder
                )
                if (defaultInfos.isEmpty()) return defaultInfos
                
                // ★ 이전에 크래시한 디코더를 블랙리스트에서 제거
                val availableInfos = if (currentBlacklist.isNotEmpty()) {
                    val filtered = defaultInfos.filter { it.name !in currentBlacklist }
                    if (filtered.isNotEmpty()) {
                        android.util.Log.w("ExoPlayer_Debug", "🚫 블랙리스트 디코더 제외: $currentBlacklist → 남은 디코더: ${filtered.map { it.name }}")
                        filtered.toMutableList()
                    } else {
                        android.util.Log.w("ExoPlayer_Debug", "⚠️ 모든 디코더가 블랙리스트됨 → 기본 목록 사용 (최후 시도)")
                        defaultInfos
                    }
                } else {
                    defaultInfos
                }
                
                val hwDecoders = mutableListOf<androidx.media3.exoplayer.mediacodec.MediaCodecInfo>()
                val swDecoders = mutableListOf<androidx.media3.exoplayer.mediacodec.MediaCodecInfo>()
                
                for (info in availableInfos) {
                    if (info.hardwareAccelerated) {
                        hwDecoders.add(info)
                    } else {
                        swDecoders.add(info)
                    }
                }
                
                val sortedInfos = mutableListOf<androidx.media3.exoplayer.mediacodec.MediaCodecInfo>()
                
                // 레거시 MPEG-4 계열 코덱: 불안정한 HW 디코더 대신 Google SW 디코더 강제 우선
                val isLegacyMpeg4 = mimeType.equals("video/mp4v-es", ignoreCase = true) ||
                    mimeType.equals("video/mp42", ignoreCase = true) ||
                    mimeType.equals("video/mp43", ignoreCase = true)
                
                if (isLegacyMpeg4) {
                    android.util.Log.w("ExoPlayer_Debug", "🔄 $mimeType (레거시 MPEG-4) MediaCodecSelector: 소프트웨어 디코더 강제 우선 적용 (FFmpeg/MediaCodec 폴백 호환)")
                    // 하드웨어 디코더의 크래시를 방지하기 위해 소프트웨어 디코더를 무조건 우선시합니다.
                    sortedInfos.addAll(swDecoders)
                    sortedInfos.addAll(hwDecoders)
                } else if (forceHwDecoder) {
                    sortedInfos.addAll(hwDecoders)
                    sortedInfos.addAll(swDecoders)
                } else {
                    // 기본 동작 유지
                    return defaultInfos
                }
                
                return sortedInfos
            }
        })
        
        if (forceHwDecoder) {
            android.util.Log.d("ExoPlayer_Debug", "⚙️ 강제 하드웨어 디코더 우선순위 적용됨 (video/mp4v-es 제외)")
        }

        var finalVideoUrl = videoUrl
        val finalHeaders = httpHeaders.toMutableMap()
        var extractedHttpCreds: Pair<String, String>? = null
        try {
            val uri = android.net.Uri.parse(videoUrl)
            if (uri.scheme?.lowercase()?.startsWith("http") == true) {
                val creds = HttpBasicDigestAuthenticator.parseCredentialsFromUri(uri)
                val encodedUserInfo = uri.encodedUserInfo
                if (creds != null && !encodedUserInfo.isNullOrBlank()) {
                    extractedHttpCreds = creds
                    finalVideoUrl = videoUrl.replaceFirst("://$encodedUserInfo@", "://")
                    android.util.Log.d("VideoPlayerScreen", "Extracted userInfo from HTTP URL for Basic/Digest auth.")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerScreen", "Failed to parse UserInfo from URL", e)
        }

        val httpDataSourceFactory: androidx.media3.datasource.HttpDataSource.Factory =
            if (extractedHttpCreds != null) {
                val okHttpClient = okhttp3.OkHttpClient.Builder()
                    .ignoreSslErrors()
                    .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .authenticator(HttpBasicDigestAuthenticator(extractedHttpCreds.first, extractedHttpCreds.second))
                    .build()
                androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttpClient)
                    .setDefaultRequestProperties(finalHeaders)
            } else {
                androidx.media3.datasource.DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(30000)
                    .setReadTimeoutMs(30000)
                    .setDefaultRequestProperties(finalHeaders)
            }

        val defaultDataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(appContext, httpDataSourceFactory)
        val logHttpRanges =
            (appContext.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 ||
                Log.isLoggable("DlnaRange", Log.DEBUG)
        
        val customDataSourceFactory = androidx.media3.datasource.DataSource.Factory {
            val defaultDataSource = defaultDataSourceFactory.createDataSource()
            object : androidx.media3.datasource.DataSource {
                private var activeDataSource: androidx.media3.datasource.DataSource? = null
                private val smbDataSource by lazy { SmbDataSource() }
                private val ftpDataSource by lazy { FtpDataSource(ftpEncoding) }
                private val ftpUnseekableDataSource by lazy { UnseekableDataSource(FtpDataSource(ftpEncoding)) }
                private val sftpDataSource by lazy { SftpDataSource() }

                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    defaultDataSource.addTransferListener(transferListener)
                    smbDataSource.addTransferListener(transferListener)
                    ftpDataSource.addTransferListener(transferListener)
                    ftpUnseekableDataSource.addTransferListener(transferListener)
                    sftpDataSource.addTransferListener(transferListener)
                }

                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    val scheme = dataSpec.uri.scheme?.lowercase()
                    val dataSource = when (scheme) {
                        "smb" -> smbDataSource
                        "ftp", "ftps" -> ftpDataSource
                        "sftp" -> sftpDataSource
                        else -> defaultDataSource
                    }
                    activeDataSource = dataSource
                    if (!logHttpRanges || (scheme != "http" && scheme != "https")) {
                        return dataSource.open(dataSpec)
                    }

                    val configuredRange = dataSpec.httpRequestHeaders.entries
                        .firstOrNull { it.key.equals("Range", ignoreCase = true) }?.value
                        ?: finalHeaders.entries.firstOrNull { it.key.equals("Range", ignoreCase = true) }?.value
                    val generatedRange = HttpUtil.buildRangeRequestHeader(dataSpec.position, dataSpec.length)
                    val requestRange = if (extractedHttpCreds != null && configuredRange != null && generatedRange != null) {
                        // OkHttpDataSource adds the generated header alongside a configured Range.
                        "$configuredRange | $generatedRange"
                    } else {
                        generatedRange ?: configuredRange ?: "(none)"
                    }
                    val request = "position=${dataSpec.position} length=${dataSpec.length} Range=$requestRange"
                    Log.d("DlnaRange", "Request $request")

                    val length = try {
                        dataSource.open(dataSpec)
                    } catch (error: HttpDataSource.InvalidResponseCodeException) {
                        Log.d("DlnaRange", "Response HTTP ${error.responseCode} $request Content-Range=${contentRange(error.headerFields)}")
                        throw error
                    }
                    Log.d("DlnaRange", "Response $request Content-Range=${contentRange(dataSource.responseHeaders)}")
                    return length
                }

                private fun contentRange(headers: Map<String, List<String>>): String =
                    headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                        ?.value?.joinToString() ?: "(none)"

                override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
                    return activeDataSource?.read(buffer, offset, readLength) ?: -1
                }

                override fun getUri(): android.net.Uri? = activeDataSource?.uri

                override fun close() {
                    activeDataSource?.close()
                    activeDataSource = null
                }
                
                override fun getResponseHeaders(): Map<String, List<String>> {
                    return activeDataSource?.responseHeaders ?: emptyMap()
                }
            }
        }

        val customExtractorsFactory = androidx.media3.extractor.ExtractorsFactory {
            val factory = androidx.media3.extractor.DefaultExtractorsFactory()
            if (isSmbAvi) {
                // TS recordings can have sparse PCR timestamps near the ends of the file.
                factory.setTsExtractorTimestampSearchBytes(1024 * 1024)
            }
            val defaultExtractors = factory.createExtractors()
            val list = mutableListOf<androidx.media3.extractor.Extractor>()
            list.add(com.sv21c.jsplayer.avi.AviExtractor())
            for (extractor in defaultExtractors) {
                if (extractor.javaClass.name != "androidx.media3.extractor.avi.AviExtractor") {
                    if (extractor.underlyingImplementation is MatroskaExtractor) {
                        list.add(object : ForwardingExtractor(extractor) {
                            override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
                                try {
                                    return super.read(input, seekPosition)
                                } catch (error: IllegalStateException) {
                                    if (error.message == "No valid varint length mask found") {
                                        // VarintReader has already consumed the invalid first byte.
                                        val offset = input.position - 1
                                        Log.e("MkvOffset", "offset=$offset (0x${offset.toString(16)})")
                                    }
                                    throw error
                                }
                            }
                        })
                    } else {
                        list.add(extractor)
                    }
                }
            }
            android.util.Log.i("ExoPlayer_Debug", "Using Custom AviExtractor at index 0 for legacy codec support (DIV3/XVID)")
            list.toTypedArray()
        }

        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(appContext, customExtractorsFactory)
            .setDataSourceFactory(customDataSourceFactory)

        // 외부 파일 탐색기(Solid Explorer 등)의 로컬 프록시 URL 감지
        val isLocalProxyUrl = try {
            val parsedUri = android.net.Uri.parse(finalVideoUrl)
            val host = parsedUri.host
            parsedUri.scheme?.lowercase()?.startsWith("http") == true &&
                (host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0")
        } catch (_: Exception) { false }

        if (isLocalProxyUrl) {
            android.util.Log.d("VideoPlayerScreen", "[PROXY] 로컬 프록시 URL 감지: $finalVideoUrl")
        }

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (isLocalProxyUrl) 50000 else 30000,   // minBufferMs (프록시일 때 50초, 일반 30초)
                if (isLocalProxyUrl) 90000 else 50000,   // maxBufferMs (OOM 방지: 기본값 수준으로 축소)
                if (isLocalProxyUrl) 5000 else 2500,     // bufferForPlaybackMs
                if (isLocalProxyUrl) 10000 else 5000     // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(false) // 크기 제한(targetBufferBytes) 우선 → OOM 방지
            .setTargetBufferBytes(32 * 1024 * 1024) // 32MB 상한 (셋톱박스 등 저메모리 기기 대응)
            .build()


        ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build().apply {
                addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
                    override fun onAudioDecoderInitialized(
                        eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long
                    ) {
                        android.util.Log.i("ExoPlayer_Debug", "✅ Audio Decoder Initialized: $decoderName")
                    }

                    override fun onVideoDecoderInitialized(
                        eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long
                    ) {
                        android.util.Log.i("ExoPlayer_Debug", "✅ Video Decoder Initialized: $decoderName")
                        lastVideoDecoderName = decoderName // 실패 시 블랙리스트에 추가하기 위해 추적
                    }
                })

                addListener(object : androidx.media3.common.Player.Listener {
                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        for (group in tracks.groups) {
                            if (group.type == androidx.media3.common.C.TRACK_TYPE_AUDIO) {
                                for (i in 0 until group.length) {
                                    val format = group.getTrackFormat(i)
                                    val isSelected = group.isTrackSelected(i)
                                    // 해당 트랙이 렌더러에 의해 지원되는지 확인
                                    val support = group.getTrackSupport(i)
                                    val supportStr = when(support) {
                                        androidx.media3.common.C.FORMAT_HANDLED -> "HANDLED"
                                        androidx.media3.common.C.FORMAT_EXCEEDS_CAPABILITIES -> "EXCEEDS_CAPS"
                                        androidx.media3.common.C.FORMAT_UNSUPPORTED_DRM -> "UNSUPPORTED_DRM"
                                        androidx.media3.common.C.FORMAT_UNSUPPORTED_SUBTYPE -> "UNSUPPORTED_SUBTYPE"
                                        androidx.media3.common.C.FORMAT_UNSUPPORTED_TYPE -> "UNSUPPORTED_TYPE"
                                        else -> "UNKNOWN"
                                    }
                                    android.util.Log.i("ExoPlayer_Debug", "🔊 Audio Track [$i]: ${format.sampleMimeType}, Support: $supportStr, Selected: $isSelected")
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        android.util.Log.e("ExoPlayer_Debug", "❌ Player Error: ${error.message} (code=${error.errorCode})", error)
                        
                        val isAudioFile = isAudio || 
                            videoUrl.lowercase().let { url ->
                                url.endsWith(".mp3") || url.endsWith(".flac") || url.endsWith(".ape") ||
                                url.endsWith(".m4a") || url.endsWith(".wav") || url.endsWith(".ogg") ||
                                url.endsWith(".aac")
                            } || 
                            title.lowercase().let { name ->
                                name.endsWith(".mp3") || name.endsWith(".flac") || name.endsWith(".ape") ||
                                name.endsWith(".m4a") || name.endsWith(".wav") || name.endsWith(".ogg") ||
                                name.endsWith(".aac")
                            }

                        // 오디오 파일 재생 에러 발생 시에는 즉시 VLC 폴백으로 유도
                        if (isAudioFile) {
                            android.util.Log.e("ExoPlayer_Debug", "🎵 오디오 재생 실패 (에러코드: ${error.errorCode}). 즉시 VLC로 폴백합니다.")
                            useVlcFallback = true
                        } else if (ffmpegFallbackRetry < 4 && 
                            (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED ||
                             error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)) {
                            val nextRetry = ffmpegFallbackRetry + 1
                            
                            // 마지막으로 초기화된 디코더를 블랙리스트에 추가
                            if (lastVideoDecoderName.isNotEmpty()) {
                                failedVideoDecoders = failedVideoDecoders + lastVideoDecoderName
                                android.util.Log.w("ExoPlayer_Debug", "🚫 디코더 블랙리스트 추가: $lastVideoDecoderName → 전체 블랙리스트: $failedVideoDecoders")
                            }
                            
                            android.util.Log.w("ExoPlayer_Debug", "🔄 디코딩 실패 감지 → 폴백 재시도 #$nextRetry (블랙리스트: ${failedVideoDecoders.size}개)")
                            savedPositionForRetry = currentPosition.coerceAtLeast(0L)
                            ffmpegFallbackRetry = nextRetry
                        } else if (ffmpegFallbackRetry >= 4) {
                            // 모든 디코더 실패 → 사용자에게 FFmpeg 코덱 팩 필요 안내 및 VLC 폴백 전환
                            android.util.Log.e("ExoPlayer_Debug", "💀 모든 디코더 실패. VLC로 폴백 전환합니다.")
                            android.util.Log.e("ExoPlayer_Debug", "💀 실패한 디코더 목록: $failedVideoDecoders")
                            useVlcFallback = true
                        }
                    }
                })

                // 코덱 상태 확인 로그 (토스트 제거)
                val codecStatus = if (FfmpegLoader.isLoaded) "FFmpeg 로드됨" else "기본 코덱 사용"
                try {
                    val clazz = Class.forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
                    val isAvailable = clazz.getMethod("isAvailable").invoke(null) as Boolean
                    val detail = if (isAvailable) " (가용성: 확인됨)" else " (가용성: 실패)"
                    android.util.Log.i("ExoPlayer_Debug", "📦 Codec Status: $codecStatus$detail")
                } catch(e: Exception) {
                    android.util.Log.i("ExoPlayer_Debug", "📦 Codec Status: $codecStatus")
                }

            }
    }

    // --- VLC 폴백 재생 제어 ---
    LaunchedEffect(videoUrl, useVlcFallback, savedPositionForRetry) {
        if (useVlcFallback) {
            // VLC로 전환 시 ExoPlayer의 디코더와 버퍼(최대 32MB)를 즉시 해제하여 이중 메모리 점유 방지
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            val savedPos = PlaybackPositionStore.getPosition(context, videoUrl)
            val vlcStartPosition = pendingVlcStartPositionMs
                ?: if (savedPositionForRetry > 0L) savedPositionForRetry else savedPos
            pendingVlcStartPositionMs = null
            vlcPlayer.setSpeed(currentSpeed)
            val vlcSafeUrl = getSafeEncodedUrl(videoUrl)
            android.util.Log.i("ExoPlayer_Debug", "🎵 VLC에 인코딩된 URL 전달: $vlcSafeUrl")
            vlcPlayer.prepare(android.net.Uri.parse(vlcSafeUrl), vlcStartPosition)
        }
    }

    LaunchedEffect(finalSubtitleUrl, useVlcFallback) {
        if (useVlcFallback && finalSubtitleUrl != null) {
            val isAssExternal = finalSubtitleUrl!!.lowercase().endsWith(".ass") || finalSubtitleUrl!!.lowercase().endsWith(".ssa")
            if (isAssExternal) {
                android.util.Log.i("ExoPlayer_Debug", "ℹ️ 외부 ASS 자막 감지: VLC 내부 렌더러(libass)를 위해 자막 슬레이브 추가. URL: $finalSubtitleUrl")
                vlcPlayer.setSubtitle(android.net.Uri.parse(finalSubtitleUrl))
            } else {
                android.util.Log.i("ExoPlayer_Debug", "ℹ️ VLC 자체 자막 로드를 건너뛰고 Compose Subtitle Overlay를 활성화합니다. URL: $finalSubtitleUrl")
            }
        }
    }

    // --- 비동기 미디어 로딩 및 재생 제어 ---
    LaunchedEffect(isSubReady, ffmpegFallbackRetry) {
        if (!isSubReady) return@LaunchedEffect

        // ── ASS/SSA 자막 조기 감지 → VLC 즉시 전환 ──────────────────────
        val isAssExternal = subtitleExtension?.equals("ass", ignoreCase = true) == true || 
                            subtitleExtension?.equals("ssa", ignoreCase = true) == true ||
                            subtitleUrl?.lowercase()?.endsWith(".ass") == true ||
                            subtitleUrl?.lowercase()?.endsWith(".ssa") == true
        if (isAssExternal) {
            android.util.Log.i("ExoPlayer_Debug", "📝 외부 ASS 자막 감지 → ExoPlayer 건너뛰고 완벽한 렌더링을 위해 VLC 즉시 사용")
            isAssFallback = true
            useVlcFallback = true
            return@LaunchedEffect
        }
        
        // Use VLC for legacy AVI, unless the SMB file actually contains MPEG-TS.
        if (!useVlcFallback && ffmpegFallbackRetry == 0) {
            val ext = videoUrl.substringAfterLast('.', "").substringBefore('?').lowercase()
            if (ext in setOf("avi", "divx", "xvid")) {
                val isTransportStream = isSmbAvi && kotlinx.coroutines.withContext(Dispatchers.IO) {
                    isSmbTransportStream(Uri.parse(getSafeEncodedUrl(videoUrl)))
                }
                if (!isTransportStream) {
                    android.util.Log.i("ExoPlayer_Debug",
                        "📹 AVI 파일 감지 ($ext) → ExoPlayer 건너뛰고 VLC 즉시 사용")
                    useVlcFallback = true
                    return@LaunchedEffect
                }
                Log.i("ExoPlayer_Debug", "SMB AVI contains MPEG-TS; using Media3 for duration and seeking")
            }
            // ── 오디오 파일 조기 감지 → VLC 즉시 전환 ──────────────────────
            // DLNA 트랜스코더 URL은 확장자로 판별 불가하므로 isAudio(UPnP Class) + 타이틀 확장자 모두 검사
            val audioExts = setOf("mp3", "flac", "ape", "m4a", "wav", "ogg", "aac", "wma", "alac", "aiff", "dsf", "dff")
            val titleExt = title.substringAfterLast('.', "").lowercase()
            val isAudioDetected = isAudio || ext in audioExts || titleExt in audioExts
            if (isAudioDetected) {
                android.util.Log.i("ExoPlayer_Debug",
                    "🎵 오디오 파일 감지 (isAudio=$isAudio, ext=$ext, titleExt=$titleExt) → ExoPlayer 건너뛰고 VLC 즉시 사용")
                useVlcFallback = true
                return@LaunchedEffect
            }
        }
        // VLC 폴백 활성화 시 ExoPlayer 미디어 로드 건너뛰기
        if (useVlcFallback) return@LaunchedEffect

        var finalVideoUrl = videoUrl
        val finalHeaders = httpHeaders.toMutableMap()
        try {
            val uri = android.net.Uri.parse(videoUrl)
            if (uri.scheme?.lowercase()?.startsWith("http") == true) {
                val userInfo = uri.userInfo
                val encodedUserInfo = uri.encodedUserInfo
                if (!userInfo.isNullOrBlank() && !encodedUserInfo.isNullOrBlank()) {
                    val authHeader = "Basic " + android.util.Base64.encodeToString(userInfo.toByteArray(kotlin.text.Charsets.UTF_8), android.util.Base64.NO_WRAP)
                    finalHeaders["Authorization"] = authHeader
                    finalVideoUrl = videoUrl.replaceFirst("://$encodedUserInfo@", "://")
                    android.util.Log.d("VideoPlayerScreen", "Extracted userInfo from HTTP URL and added Authorization header.")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerScreen", "Failed to parse UserInfo from URL", e)
        }

        val isLocalProxyUrl = try {
            val parsedUri = android.net.Uri.parse(finalVideoUrl)
            val host = parsedUri.host
            parsedUri.scheme?.lowercase()?.startsWith("http") == true &&
                (host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0")
        } catch (_: Exception) { false }

        if (isLocalProxyUrl) {
            android.util.Log.d("VideoPlayerScreen", "[PROXY] 로컬 프록시 URL 감지: $finalVideoUrl")
        }

        val mediaMetadata = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(title)
            .build()
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(getSafeEncodedUrl(finalVideoUrl))
            .setMediaMetadata(mediaMetadata)
        
        if (finalSubtitleUrl != null) {
            val isSmi = finalSubtitleExt?.equals("smi", ignoreCase = true) == true || finalSubtitleUrl!!.lowercase().endsWith(".smi")
            val isVtt = finalSubtitleExt?.equals("vtt", ignoreCase = true) == true || finalSubtitleUrl!!.lowercase().endsWith(".vtt")
            val isAss = finalSubtitleExt?.equals("ass", ignoreCase = true) == true || finalSubtitleUrl!!.lowercase().endsWith(".ass")
            val mimeType = when {
                isSmi -> "application/x-sami"
                isVtt -> androidx.media3.common.MimeTypes.TEXT_VTT
                isAss -> androidx.media3.common.MimeTypes.TEXT_SSA
                else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
            }
            android.util.Log.d("VideoPlayerScreen", "Loading subtitle: $finalSubtitleUrl MimeType: $mimeType")
            val uri = if (finalSubtitleUrl!!.startsWith("http") || 
                finalSubtitleUrl!!.startsWith("file://") || 
                finalSubtitleUrl!!.startsWith("sftp://") || 
                finalSubtitleUrl!!.startsWith("ftp://") || 
                finalSubtitleUrl!!.startsWith("smb://")) {
                android.net.Uri.parse(getSafeEncodedUrl(finalSubtitleUrl!!))
            } else {
                android.net.Uri.fromFile(java.io.File(finalSubtitleUrl!!))
            }
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mimeType)
                .setLanguage("ko")
                .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT or androidx.media3.common.C.SELECTION_FLAG_FORCED)
                .setRoleFlags(androidx.media3.common.C.ROLE_FLAG_SUBTITLE)
                .setId("jsplayer_external_sub")
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
        }

        val mediaItem = mediaItemBuilder.build()

        if (isLocalProxyUrl) {
            val upstreamFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(60000)
                .setReadTimeoutMs(120000)
                .setAllowCrossProtocolRedirects(true)
            val unseekableFactory = UnseekableDataSource.Factory(upstreamFactory)
            
            val extractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(false)
                .setMatroskaExtractorFlags(androidx.media3.extractor.mkv.MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
                
            val progressiveFactory = androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(unseekableFactory, extractorsFactory)
                .setContinueLoadingCheckIntervalBytes(256 * 1024)
            val mediaSource = progressiveFactory.createMediaSource(mediaItem)
            exoPlayer.setMediaSource(mediaSource)
            android.util.Log.d("VideoPlayerScreen", "[PROXY] CacheDataSource + ProgressiveMediaSource로 재생 시작")
        } else {
            exoPlayer.setMediaItem(mediaItem)
        }

        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        PlayHistoryStore.markPlayed(context, videoUrl)
        exoPlayer.setPlaybackSpeed(currentSpeed)

        val resumePosition = if (ffmpegFallbackRetry > 0 && savedPositionForRetry > 0L) {
            android.util.Log.d("VideoPlayerScreen", "FFmpeg 폴백 재시도: ${savedPositionForRetry}ms 위치로 복원")
            savedPositionForRetry
        } else {
            PlaybackPositionStore.getPosition(context, videoUrl)
        }
        if (resumePosition > 0L) {
            exoPlayer.seekTo(resumePosition)
            android.util.Log.d("VideoPlayerScreen", "Restored playback position: ${resumePosition}ms")
        }
    }

    // 재생 속도 변경 시 저장 및 동기화
    LaunchedEffect(currentSpeed) {
        SettingsStore.savePlaybackSpeed(context, currentSpeed)
        try {
            vlcPlayer.setSpeed(currentSpeed)
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerScreen", "Failed to sync VLC player speed: ${e.message}")
        }
    }

    // ── 캐스팅 시 ExoPlayer 일시정지 / 캐스팅 종료 시 재개 ──
    LaunchedEffect(isCasting) {
        if (isCasting) {
            exoPlayer.playWhenReady = false
            if (useVlcFallback) vlcPlayer.pause()
            android.util.Log.d("Casting", "캐스팅 시작 → 활성 로컬 플레이어 일시정지")
        } else {
            if (useVlcFallback) {
                vlcPlayer.resume()
            } else {
                exoPlayer.playWhenReady = true
            }
            android.util.Log.d("Casting", "캐스팅 종료 → 활성 로컬 플레이어 재개")
        }
    }

    // --- 자막 오프셋 적용 (SRT/ASS/VTT 포맷 지원, 최초 0L 스킵으로 초기 자막 유실 방지) ---
    var lastAppliedSubtitleOffsetMs by remember { mutableLongStateOf(0L) }
    val subtitleSyncTargetUrl = finalSubtitleUrl ?: originalSubtitleUrl
    val hasSelectedEmbeddedSubtitle = subtitleTrackLabels.any { (_, selected, group) ->
        selected && (0 until group.length).any { trackIndex ->
            val format = group.getFormat(trackIndex)
            val id = format.id.orEmpty()
            val label = format.label.orEmpty()
            id != "jsplayer_external_sub" &&
                !id.startsWith("jsplayer_external_sub") &&
                !label.contains("jsplayer_external")
        }
    }
    // Track lists briefly become empty while ExoPlayer replaces an external subtitle.
    // Only let embedded-track readiness restart this effect when no external subtitle exists.
    val useNativeEmbeddedSubtitleForSync =
        shouldUseNativeEmbeddedSubtitleForSync(subtitleSyncTargetUrl, hasSelectedEmbeddedSubtitle)
    LaunchedEffect(
        subtitleOffsetMs,
        subtitleSyncTargetUrl,
        finalSubtitleExt,
        isSubReady,
        useVlcFallback,
        useNativeEmbeddedSubtitleForSync,
        isSubtitleDisabled,
        useVlcNativeSubtitle
    ) {
        val requestedOffsetMs = subtitleOffsetMs
        // 최초 시작 시 0L 오프셋이면 ExoPlayer MediaItem을 재로드하지 않고 건너뜀 (초기 자막 유지)
        if (requestedOffsetMs == 0L && lastAppliedSubtitleOffsetMs == 0L) {
            return@LaunchedEffect
        }
        // 오프셋을 자막 다운로드/탐색보다 먼저 눌렀더라도 자막 준비 후 다시 적용
        if (!isSubReady) return@LaunchedEffect
        val targetSubUrl = subtitleSyncTargetUrl

        if (targetSubUrl == null) {
            // 외부 자막 파일이 없는 MKV 등의 내부 자막은 ExoPlayer에 오프셋 API가 없다.
            // 선택된 내부 트랙이면 위치를 보존해 VLC로 넘긴 뒤 LibVLC 자막 지연을 쓴다.
            if (!isSubtitleDisabled && (useNativeEmbeddedSubtitleForSync || useVlcFallback)) {
                useVlcNativeSubtitle = true
                if (!useVlcFallback) {
                    pendingVlcStartPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    useVlcFallback = true
                    lastAppliedSubtitleOffsetMs = requestedOffsetMs
                    android.util.Log.i(
                        "VideoPlayerScreen",
                        "내부 자막 싱크를 위해 VLC로 전환: ${requestedOffsetMs}ms"
                    )
                } else {
                    vlcPlayer.setSubtitleDelay(requestedOffsetMs)
                    lastAppliedSubtitleOffsetMs = requestedOffsetMs
                    android.util.Log.i(
                        "VideoPlayerScreen",
                        "내부 자막 오프셋 적용 완료: ${requestedOffsetMs}ms (VLC)"
                    )
                }
            } else {
                android.util.Log.w(
                    "VideoPlayerScreen",
                    "외부 자막 파일 또는 선택된 내부 자막 트랙이 없어 오프셋을 적용할 수 없습니다."
                )
            }
            return@LaunchedEffect
        }
        // VLC 외부 자막은 VlcSubtitleOverlay가 처리하고, 내부 자막은 LibVLC가 처리한다.
        if (useVlcFallback) {
            val vlcRendersNativeSubtitle = useVlcNativeSubtitle || isAssFallback
            if (vlcRendersNativeSubtitle && !isSubtitleDisabled) {
                vlcPlayer.setSubtitleDelay(requestedOffsetMs)
                lastAppliedSubtitleOffsetMs = requestedOffsetMs
                android.util.Log.i(
                    "VideoPlayerScreen",
                    "내부 자막 오프셋 적용 완료: ${requestedOffsetMs}ms (VLC)"
                )
            }
            return@LaunchedEffect
        }

        // 빠르게 연속 클릭 시 마지막 값만 적용 (200ms 대기)
        kotlinx.coroutines.delay(200L)

        // 자막 준비와 미디어 항목 준비는 비동기이므로, 항목이 생길 때까지 기다린 뒤
        // 현재 위치를 보존해 다시 로드한다. null인 순간 한 번 시도하고 끝내지 않는다.
        val hasCurrentMediaItem = kotlinx.coroutines.withTimeoutOrNull(15000L) {
            while (exoPlayer.currentMediaItem == null) {
                kotlinx.coroutines.delay(100L)
            }
            true
        } ?: false
        if (!hasCurrentMediaItem) {
            android.util.Log.w("VideoPlayerScreen", "미디어 항목 준비 시간 초과, 자막 오프셋 적용을 건너뜁니다.")
            return@LaunchedEffect
        }
        val activeOffsetPaths = exoPlayer.currentMediaItem
            ?.localConfiguration
            ?.subtitleConfigurations
            ?.mapNotNull { it.uri.takeIf { uri -> uri.scheme == "file" }?.path }
            ?.toSet()
            .orEmpty()

        var sourceUrl = targetSubUrl
        var subtitlePath = sourceUrl.removePrefix("file://")
        var subtitleFile = java.io.File(subtitlePath)
        var effectiveSubtitleExt = finalSubtitleExt

        // 원본 자막 파일이 로컬에 없거나 네트워크 URL인 경우 다운로드/캐시 시도
        if (!subtitleFile.exists()) {
            android.util.Log.d("VideoPlayerScreen", "원본 자막 파일이 로컬에 없음, 다운로드/캐시 시도: $sourceUrl")
            val (downloadedUrl, downloadedExt) = downloadAndProcessSubtitle(
                context, sourceUrl, ftpEncoding = ftpEncoding, httpHeaders = httpHeaders, providedExtension = effectiveSubtitleExt
            )
            if (downloadedUrl != null) {
                sourceUrl = downloadedUrl
                subtitlePath = sourceUrl.removePrefix("file://")
                subtitleFile = java.io.File(subtitlePath)
                if (downloadedExt != null) {
                    effectiveSubtitleExt = downloadedExt
                    finalSubtitleExt = downloadedExt
                }
            }
        }

        if (!subtitleFile.exists()) {
            android.util.Log.e("VideoPlayerScreen", "자막 파일 존재 안함, 오프셋 적용 불가: $subtitlePath")
            return@LaunchedEffect
        }

        val ext = effectiveSubtitleExt?.lowercase() ?: subtitleFile.extension.lowercase()
        val timestamp = System.currentTimeMillis()
        val offsetFile = try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val originalText = subtitleFile.readText(kotlin.text.Charsets.UTF_8)

                val adjustedText = if (requestedOffsetMs == 0L) {
                    originalText
                } else {
                    when (ext) {
                        "ass", "ssa" -> adjustAssTimestamps(originalText, requestedOffsetMs)
                        "vtt" -> adjustVttTimestamps(originalText, requestedOffsetMs)
                        else -> adjustSrtTimestamps(originalText, requestedOffsetMs)
                    }
                }

                val targetExt = if (ext in listOf("ass", "ssa")) "ass" else if (ext == "vtt") "vtt" else "srt"

                // 오래된 오프셋 파일만 정리한다. 현재 MediaItem이 참조하는 파일은
                // 재로딩 완료 전까지 플레이어가 다시 열 수 있으므로 절대 삭제하지 않는다.
                val staleBefore = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                context.cacheDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("cached_sub_offset_") &&
                        file.lastModified() < staleBefore &&
                        file.absolutePath !in activeOffsetPaths
                    ) {
                        try { file.delete() } catch (_: Exception) {}
                    }
                }

                val file = java.io.File(context.cacheDir, "cached_sub_offset_${timestamp}.$targetExt")
                file.writeText(adjustedText, kotlin.text.Charsets.UTF_8)
                file
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerScreen", "자막 오프셋 파일 생성 실패", e)
            return@LaunchedEffect
        }

        // ExoPlayer는 메인 스레드에서만 안전하게 조작
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
            if (subtitleOffsetMs != requestedOffsetMs || useVlcFallback) return@withContext

            try {
                val mimeType = when (ext) {
                    "ass", "ssa" -> androidx.media3.common.MimeTypes.TEXT_SSA
                    "vtt" -> androidx.media3.common.MimeTypes.TEXT_VTT
                    else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
                }
                val newSubConfig = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(offsetFile))
                    .setMimeType(mimeType)
                    .setLanguage("ko")
                    .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT or androidx.media3.common.C.SELECTION_FLAG_FORCED)
                    .setRoleFlags(androidx.media3.common.C.ROLE_FLAG_SUBTITLE)
                    .setId("jsplayer_external_sub")
                    .build()

                val currentMediaItem = exoPlayer.currentMediaItem ?: run {
                    android.util.Log.w("VideoPlayerScreen", "자막 오프셋 적용 시점에 재생 항목이 없습니다.")
                    return@withContext
                }
                val currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val shouldPlayWhenReady = exoPlayer.playWhenReady
                val newMediaItem = currentMediaItem.buildUpon()
                    .setSubtitleConfigurations(listOf(newSubConfig))
                    .build()

                // 교체되는 자막 TrackGroup을 가리키는 낡은 override는 새 그룹에 적용되지 않는다.
                // 단, 사용자가 고른 내장 자막 트랙은 그대로 유지한다.
                val manuallySelectedEmbeddedSubtitle = userManuallySelectedSubtitle &&
                    !isSubtitleDisabled &&
                    subtitleTrackLabels.any { (_, selected, group) ->
                        selected && (0 until group.length).any { trackIndex ->
                            val format = group.getFormat(trackIndex)
                            val id = format.id.orEmpty()
                            val label = format.label.orEmpty()
                            id != "jsplayer_external_sub" &&
                                !id.startsWith("jsplayer_external_sub") &&
                                !label.contains("jsplayer_external")
                        }
                    }
                val selectorParameters = trackSelector.buildUponParameters()
                    .setTrackTypeDisabled(
                        androidx.media3.common.C.TRACK_TYPE_TEXT,
                        isSubtitleDisabled
                    )
                    .setPreferredTextLanguage("ko")
                if (!manuallySelectedEmbeddedSubtitle) {
                    selectorParameters.clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                }
                trackSelector.setParameters(selectorParameters)

                exoPlayer.setMediaItem(newMediaItem, currentPositionMs)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = shouldPlayWhenReady
                lastAppliedSubtitleOffsetMs = requestedOffsetMs
                android.util.Log.d("VideoPlayerScreen", "자막 오프셋 적용 완료: ${requestedOffsetMs}ms (포맷=$ext)")
            } catch (e: Exception) {
                android.util.Log.e("VideoPlayerScreen", "자막 오프셋 적용 실패", e)
            }
        }
    }

    // Props version is used directly to ensure sync on recomposition
    // key(videoUrl) in MainActivity ensures fresh state on video change

    // 썸네일 비동기 추출 및 알림창 배경 업데이트
    LaunchedEffect(videoUrl) {
        isAssFallback = false
        val thumbnailUri = ThumbnailExtractor.extractThumbnailUri(context, videoUrl)
        if (thumbnailUri != null) {
            val currentIndex = exoPlayer.currentMediaItemIndex
            if (currentIndex >= 0 && currentIndex < exoPlayer.mediaItemCount) {
                val currentItem = exoPlayer.getMediaItemAt(currentIndex)
                val updatedMetadata = currentItem.mediaMetadata.buildUpon()
                    .setArtworkUri(thumbnailUri)
                    .build()
                val updatedMediaItem = currentItem.buildUpon()
                    .setMediaMetadata(updatedMetadata)
                    .build()
                
                exoPlayer.replaceMediaItem(currentIndex, updatedMediaItem)
                android.util.Log.d("VideoPlayerScreen", "Artwork thumbnail injected into MediaSession Notification!")
            }
        }
    }

    DisposableEffect(exoPlayer) {
        mainActivity?.setPipPlayer(exoPlayer)
        PlayerSingleton.player = exoPlayer
            
        val serviceIntent = android.content.Intent(context, PlaybackService::class.java)
        try {
            context.startService(serviceIntent)
        } catch (e: Exception) {
            android.util.Log.e("VideoPlayerScreen", "Failed to start MediaSessionService", e)
        }
        
        onDispose {
            // Activity 뷰 참조는 플로팅 플레이어 활성 여부와 무관하게 항상 정리하여 View/Activity 누수 방지
            PlayerSingleton.activityPlayerView = null
            if (!PlayerSingleton.isFloatingPlayerActive) {
                mainActivity?.clearPipParams()
                try {
                    context.stopService(serviceIntent)
                } catch (e: Exception) {}
                PlayerSingleton.mediaSession?.release()
                PlayerSingleton.mediaSession = null
                PlayerSingleton.player = null
                // FFmpeg 폴백으로 플레이어가 재생성될 때 이전 인스턴스 정리
                exoPlayer.release()
                android.util.Log.d("VideoPlayerScreen", "Previous ExoPlayer instance released")
            } else {
                android.util.Log.i("VideoPlayerScreen", "Floating player active; keep ExoPlayer and playback service alive")
            }
        }
    }

    fun handlePlaybackEnded() {
        if (hasHandledPlaybackEnd) return
        hasHandledPlaybackEnd = true
        PlaybackPositionStore.removePosition(context, videoUrl)
        android.util.Log.d("VideoPlayerScreen", "Playback ended for: $videoUrl")

        val nextMatch = if (isAudio) null else findNextNumberedVideo(title, videoUrl, playlist)
        val nextItem = nextMatch?.let { playlist.getOrNull(it.index) }
        if (nextItem != null && !nextItem.isAudio && onPlayNext != null) {
            android.util.Log.d(
                "VideoPlayerScreen",
                "Auto-playing numbered next: expected=${nextMatch.expectedFileName}, found=${nextItem.title}, index=${nextMatch.index}"
            )
            onPlayNext.invoke(nextItem, nextMatch.index)
        } else {
            android.util.Log.d(
                "VideoPlayerScreen",
                "No consecutive numbered video; returning to list. title='$title', url='$videoUrl', " +
                    "playlistSize=${playlist.size}, candidates=${playlist.take(20).joinToString { it.title }}"
            )
            onClose()
        }
    }

    // 자동 다음 재생 리스너
    DisposableEffect(exoPlayer, vlcPlayer, videoUrl, title, playlist, currentIndex, onPlayNext, onClose) {
        vlcPlayer.onPlaybackEnded = { handlePlaybackEnded() }
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) {
                    handlePlaybackEnded()
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                super.onTracksChanged(tracks)
                android.util.Log.d("VideoPlayerScreen", "onTracksChanged: ${tracks.groups.size} groups")
                
                var bestGroup: androidx.media3.common.Tracks.Group? = null
                var bestTrackIdx = 0
                var bestScore = -1
                
                // 자막 트랙 목록 수집 (UI 표시용)
                val collectedTracks = mutableListOf<Triple<String, Boolean, androidx.media3.common.TrackGroup>>()
                var textGroupCount = 0
                
                for (group in tracks.groups) {
                    if (group.type != androidx.media3.common.C.TRACK_TYPE_TEXT) continue
                    textGroupCount++
                    
                    // 그룹 내 모든 트랙을 순회 (MKV는 보통 그룹당 1트랙이지만 다중 트랙 가능)
                    for (trackIdx in 0 until group.mediaTrackGroup.length) {
                        val format = group.mediaTrackGroup.getFormat(trackIdx)
                        val lang = format.language
                        val mimeType = format.sampleMimeType ?: ""
                        val id = format.id ?: ""
                        val trackLabel = format.label
                        
                        android.util.Log.d("VideoPlayerScreen", "  TEXT track[$textGroupCount-$trackIdx]: lang=$lang, mime=$mimeType, id=$id, label=$trackLabel, selected=${group.isTrackSelected(trackIdx)}")
                        
                        // 라벨 생성 - 항상 언어코드 기반 한글명 우선, 부가 정보로 format.label 사용
                        val displayLabel = buildSubtitleLabel(lang, id, mimeType, trackLabel)
                        val selected = group.isTrackSelected(trackIdx)
                        collectedTracks.add(Triple(displayLabel, selected, group.mediaTrackGroup))
                        
                        // 자동선택 스코어링
                        var score = 0
                        val isExternalSub = id == "jsplayer_external_sub" || id.startsWith("jsplayer_external_sub") || (trackLabel?.contains("jsplayer_external") == true)
                        if (isExternalSub) {
                            score = 1000
                        } else if (lang == "ko" || lang == "kor") {
                            score = 500
                        } else if (lang == null || lang == "und" || lang == "") {
                            if (mimeType.contains("x-sami") || mimeType.contains("subrip") || mimeType.contains("vtt") || mimeType.contains("ssa")) {
                                score = 100
                            } else {
                                score = 10
                            }
                        } else if (lang == "en" || lang == "eng") {
                            score = 1
                        } else {
                            score = 5
                        }
                        
                        if (score > bestScore) {
                            bestScore = score
                            bestGroup = group
                            bestTrackIdx = trackIdx
                        }
                    }
                }
                
                android.util.Log.d("VideoPlayerScreen", "Collected ${collectedTracks.size} subtitle tracks from $textGroupCount text groups")
                
                // UI 상태 업데이트
                subtitleTrackLabels = collectedTracks
                
                // 오디오 트랙 목록 수집 (UI 표시용)
                val collectedAudioTracks = mutableListOf<Triple<String, Boolean, androidx.media3.common.TrackGroup>>()
                for (group in tracks.groups) {
                    if (group.type != androidx.media3.common.C.TRACK_TYPE_AUDIO) continue
                    for (trackIdx in 0 until group.mediaTrackGroup.length) {
                        val format = group.mediaTrackGroup.getFormat(trackIdx)
                        val label = buildAudioTrackLabel(format)
                        val selected = group.isTrackSelected(trackIdx)
                        collectedAudioTracks.add(Triple(label, selected, group.mediaTrackGroup))
                        android.util.Log.d("VideoPlayerScreen", "  AUDIO track: $label, selected=$selected, mime=${format.sampleMimeType}, ch=${format.channelCount}")
                    }
                }
                audioTrackLabels = collectedAudioTracks
                android.util.Log.d("VideoPlayerScreen", "Collected ${collectedAudioTracks.size} audio tracks")
                
                // 사용자가 수동 선택한 경우 자동선택 건너뛰기
                if (userManuallySelectedSubtitle) {
                    android.util.Log.d("VideoPlayerScreen", "Skipping auto-selection: user manually selected subtitle")
                } else if (bestGroup != null && !bestGroup.isTrackSelected(bestTrackIdx)) {
                    trackSelector.setParameters(
                        trackSelector.buildUponParameters()
                            .setOverrideForType(
                                androidx.media3.common.TrackSelectionOverride(
                                    bestGroup.mediaTrackGroup,
                                    bestTrackIdx
                                )
                            )
                    )
                    android.util.Log.d("VideoPlayerScreen", "Auto-selected subtitle track: score=$bestScore, lang=${bestGroup.mediaTrackGroup.getFormat(bestTrackIdx).language}")
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            vlcPlayer.onPlaybackEnded = null
        }
    }

    DisposableEffect(Unit) { onDispose {
        // 재생 위치 저장 (90% 이상 진행한 경우 삭제)
        val pos = if (useVlcFallback) vlcPlayer.getCurrentPosition() else exoPlayer.currentPosition
        val dur = if (useVlcFallback) vlcPlayer.getDuration() else exoPlayer.duration
        if (dur > 0 && pos > 0) {
            if (pos.toFloat() / dur.toFloat() > 0.9f) {
                PlaybackPositionStore.removePosition(context, videoUrl)
            } else {
                PlaybackPositionStore.savePosition(context, videoUrl, pos, dur)
                android.util.Log.d("VideoPlayerScreen", "Saved playback position: ${pos}ms / ${dur}ms for $videoUrl")
            }
        }
        // Activity 소유 View 참조 및 Activity 캡처 콜백은 항상 해제
        PlayerSingleton.clearActivityViews()
        vlcPlayer.onError = null
        if (!PlayerSingleton.isFloatingPlayerActive) {
            PlayerSingleton.vlcPlayer = null
            PlayerSingleton.isVlcActive = false
            exoPlayer.release()
            vlcPlayer.release()
        } else {
            android.util.Log.i("VideoPlayerScreen", "Floating player active; keep playback instances alive on screen disposal")
        }
    } }

    // BackHandler는 직접 사용하지 않음.
    // onKeyDown/onKeyUp (Activity 레벨)에서 triggerBack()을 호출하므로
    // 컨트롤 토글은 triggerBack() 내부에서 isVideoControlVisible로 처리됨

    // --- Auto-hide timer ---
    LaunchedEffect(isControlVisible, hideTimerKey) {
        if (isControlVisible) {
            delay(autoHideTime * 1000L)
            onControlVisibilityChange(false)
        }
    }

    // --- Position update (500ms) ---
    LaunchedEffect(exoPlayer, useVlcFallback, isControlVisible, isCasting, isLongPressing, isInPipMode) {
        while (true) {
            val shouldUpdate = isControlVisible || isInPipMode || isCasting || isLongPressing
            if (shouldUpdate) {
                if (useVlcFallback) {
                    // VLC 재생 시 VLC에서 위치/재생시간 읽기
                    currentPosition = vlcPlayer.getCurrentPosition().coerceAtLeast(0L)
                    val vlcDur = vlcPlayer.getDuration()
                    if (vlcDur > 0L) totalDuration = vlcDur
                    isPlaying = vlcPlayer.isPlaying()
                } else {
                    currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                    totalDuration = exoPlayer.duration.coerceAtLeast(1L)
                    isPlaying = exoPlayer.isPlaying
                }
            } else {
                // 화면 갱신이 불필요한 상황에서는 isPlaying 상태만 최소한으로 갱신
                isPlaying = if (useVlcFallback) vlcPlayer.isPlaying() else exoPlayer.isPlaying
            }
            delay(500L)
        }
    }

    LaunchedEffect(isInPipMode, isPlaying) {
        if (isInPipMode) mainActivity?.updatePipActions(isPlaying)
    }

    LaunchedEffect(lastSeekTriggerTime) {
        if (lastSeekTriggerTime > 0L) {
            delay(400L) // 400ms 디바운스
            vlcTargetSeekPosition?.let {
                if (useVlcFallback) {
                    vlcPlayer.seekTo(it)
                }
            }
            vlcTargetSeekPosition = null
        }
    }

    fun resetHideTimer() { hideTimerKey++; onControlVisibilityChange(true) }

    fun executeButton(index: Int) {
        when (index) {
            0 -> { // 이전 동영상
                if (hasPrevious) {
                    val prevItem = playlist[currentIndex - 1]
                    android.util.Log.d("AutoPlay", "Manual previous: ${prevItem.title} (index=${currentIndex - 1})")
                    onPlayPrevious?.invoke(prevItem)
                    return
                }
            }
            1 -> {
                if (useVlcFallback) {
                    vlcPlayer.seekTo((vlcPlayer.getCurrentPosition() - seekTime * 1000L).coerceAtLeast(0L))
                } else {
                    exoPlayer.seekTo((exoPlayer.currentPosition - seekTime * 1000L).coerceAtLeast(0L))
                }
            }
            2 -> {
                val currentlyPlaying = if (useVlcFallback) vlcPlayer.isPlaying() else exoPlayer.isPlaying
                if (currentlyPlaying) {
                    showCenterPauseIcon = true
                    if (useVlcFallback) vlcPlayer.pause() else exoPlayer.pause()
                } else {
                    if (useVlcFallback) vlcPlayer.resume() else exoPlayer.play()
                }
            }
            3 -> {
                if (useVlcFallback) {
                    val dur = vlcPlayer.getDuration().coerceAtLeast(0L)
                    vlcPlayer.seekTo((vlcPlayer.getCurrentPosition() + seekTime * 1000L).coerceAtMost(dur))
                } else {
                    exoPlayer.seekTo((exoPlayer.currentPosition + seekTime * 1000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                }
            }
            4 -> { // 다음 동영상
                if (hasNext) {
                    val nextItem = playlist[currentIndex + 1]
                    android.util.Log.d("AutoPlay", "Manual next: ${nextItem.title} (index=${currentIndex + 1})")
                    onPlayNext?.invoke(nextItem, currentIndex + 1)
                    return
                }
            }
            5 -> subtitleScale = maxOf(0.5f, subtitleScale - 0.15f)
            6 -> subtitleScale = minOf(3.0f, subtitleScale + 0.15f)
            7 -> { // 속도 +0.1
                currentSpeed = (kotlin.math.round((currentSpeed + 0.1f) * 10f) / 10f).coerceIn(0.1f, 3.0f)
                if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed)
            }
            8 -> { // 속도 초기화 (1.0x)
                currentSpeed = 1.0f
                if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed)
            }
            9 -> { // 속도 -0.1
                currentSpeed = (kotlin.math.round((currentSpeed - 0.1f) * 10f) / 10f).coerceIn(0.1f, 3.0f)
                if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed)
            }
            10 -> isOrientationLocked = !isOrientationLocked // 회전 잠금/해제 토글
            11 -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    mainActivity?.enterPipMode()
                } else if (Settings.canDrawOverlays(context)) {
                    val videoSize = videoSizeState
                    val started = mainActivity?.showFloatingPlayer(
                        useVlc = useVlcFallback,
                        title = title,
                        seekSeconds = seekTime,
                        videoWidth = videoSize?.width?.takeIf { it > 0 } ?: 16,
                        videoHeight = videoSize?.height?.takeIf { it > 0 } ?: 9
                    ) == true
                    if (!started) mainActivity?.enterPipMode()
                } else {
                    showFloatingPlayerPermissionDialog = true
                }
                return
            }
            12 -> { onClose(); return }
            13 -> { showRendererDialog = true } // 캐스트 버튼
            14 -> subtitleOffsetMs = subtitleOffsetAfterSyncButton(subtitleOffsetMs, isPlusButton = false)
            15 -> subtitleOffsetMs = subtitleOffsetAfterSyncButton(subtitleOffsetMs, isPlusButton = true)
            -100 -> showSubtitleDialog = true
            -101 -> showPlayerSettingsDialog = true
        }
        resetHideTimer()
    }

    // PiP는 Compose의 앱 내부 버튼 터치를 전달하지 않으므로 OS가 제공하는 RemoteAction에 연결합니다.
    LaunchedEffect(mainActivity, exoPlayer, seekTime, useVlcFallback) {
        mainActivity?.setPipControlActions(
            seekIntervalSeconds = seekTime,
            seekBackward = {
                val offsetMs = seekTime * 1_000L
                if (useVlcFallback) {
                    vlcPlayer.seekTo((vlcPlayer.getCurrentPosition() - offsetMs).coerceAtLeast(0L))
                } else {
                    exoPlayer.seekTo((exoPlayer.currentPosition - offsetMs).coerceAtLeast(0L))
                }
            },
            togglePlayback = {
                if (useVlcFallback) {
                    if (vlcPlayer.isPlaying()) vlcPlayer.pause() else vlcPlayer.resume()
                    vlcPlayer.isPlaying()
                } else {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    exoPlayer.isPlaying
                }
            },
            seekForward = {
                val offsetMs = seekTime * 1_000L
                if (useVlcFallback) {
                    val duration = vlcPlayer.getDuration().coerceAtLeast(0L)
                    val target = vlcPlayer.getCurrentPosition() + offsetMs
                    vlcPlayer.seekTo(if (duration > 0L) target.coerceAtMost(duration) else target)
                } else {
                    val duration = exoPlayer.duration.coerceAtLeast(0L)
                    exoPlayer.seekTo((exoPlayer.currentPosition + offsetMs).coerceAtMost(duration))
                }
            }
        )
    }

    // --- Focus for key events ---
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (e: Exception) { /* ignore */ }
    }

    val currentViewConfig = androidx.compose.ui.platform.LocalViewConfiguration.current
    val customViewConfig = remember(currentViewConfig) {
        object : androidx.compose.ui.platform.ViewConfiguration by currentViewConfig {
            override val doubleTapTimeoutMillis: Long get() = 450L
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalViewConfiguration provides customViewConfig
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val released = tryAwaitRelease()
                        if (isLongPressing) {
                            isLongPressing = false
                            if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed)
                        }
                    },
                    onLongPress = { offset ->
                        if (currentIsControlVisible) return@detectTapGestures
                        isLongPressing = true
                        if (useVlcFallback) vlcPlayer.setSpeed(2.0f) else exoPlayer.setPlaybackSpeed(2.0f)
                    },
                    onTap = { offset ->
                        val screenWidth = size.width.toFloat()
                        val screenHeight = size.height.toFloat()
                        val isCenterArea = offset.x in (screenWidth * 0.25f)..(screenWidth * 0.75f) &&
                                           offset.y in (screenHeight * 0.20f)..(screenHeight * 0.80f)
                        if (currentIsControlVisible && isCenterArea) {
                            val currentlyPlaying = if (useVlcFallback) vlcPlayer.isPlaying() else exoPlayer.isPlaying
                            if (currentlyPlaying) {
                                showCenterPauseIcon = true
                                if (useVlcFallback) vlcPlayer.pause() else exoPlayer.pause()
                                onControlVisibilityChange(true)
                            } else {
                                if (useVlcFallback) vlcPlayer.resume() else exoPlayer.play()
                            }
                            resetHideTimer()
                        } else {
                            onControlVisibilityChange(!currentIsControlVisible)
                            if (!currentIsControlVisible) hideTimerKey++
                        }
                    },
                    onDoubleTap = { offset ->
                        if (currentIsControlVisible) return@detectTapGestures
                        if (zoomScale > 1.01f) {
                            // 줌 상태 → 1x로 리셋
                            zoomScale = 1f
                            zoomOffsetX = 0f
                            zoomOffsetY = 0f
                            zoomIndicatorText = "1.0x"
                            showZoomIndicator = true
                            zoomIndicatorTrigger++
                        } else {
                            // 기존 더블탭 탐색 동작 유지
                            val screenWidth = size.width
                            if (offset.x < screenWidth / 2f) {
                                val curPos = if (useVlcFallback) vlcPlayer.getCurrentPosition() else exoPlayer.currentPosition
                                val newPos = (curPos - doubleClickSeekTime * 1000L).coerceAtLeast(0L)
                                if (useVlcFallback) vlcPlayer.seekTo(newPos) else exoPlayer.seekTo(newPos)
                                seekIndicatorText = "-${doubleClickSeekTime}초"
                                showSeekIndicator = true
                            } else {
                                val curPos = if (useVlcFallback) vlcPlayer.getCurrentPosition() else exoPlayer.currentPosition
                                val duration = if (useVlcFallback) vlcPlayer.getDuration().coerceAtLeast(0L) else exoPlayer.duration.coerceAtLeast(0L)
                                val newPos = (curPos + doubleClickSeekTime * 1000L).coerceAtMost(duration)
                                if (useVlcFallback) vlcPlayer.seekTo(newPos) else exoPlayer.seekTo(newPos)
                                seekIndicatorText = "+${doubleClickSeekTime}초"
                                showSeekIndicator = true
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { _ ->
                        if (currentIsControlVisible || zoomScale > 1.01f) return@detectHorizontalDragGestures
                        isDraggingScreen = true
                        screenDragPosition = (if (useVlcFallback) vlcPlayer.getCurrentPosition() else exoPlayer.currentPosition).coerceAtLeast(0L)
                        showSeekIndicator = true
                    },
                    onDragEnd = {
                        if (!isDraggingScreen) return@detectHorizontalDragGestures
                        isDraggingScreen = false
                        if (useVlcFallback) vlcPlayer.seekTo(screenDragPosition) else exoPlayer.seekTo(screenDragPosition)
                    },
                    onDragCancel = {
                        if (!isDraggingScreen) return@detectHorizontalDragGestures
                        isDraggingScreen = false
                        showSeekIndicator = false
                    },
                    onHorizontalDrag = { change: androidx.compose.ui.input.pointer.PointerInputChange, dragAmount: Float ->
                        if (!isDraggingScreen) return@detectHorizontalDragGestures
                        val duration = (if (useVlcFallback) vlcPlayer.getDuration() else exoPlayer.duration).coerceAtLeast(1L)
                        val deltaMs = (dragAmount * 150).toLong()
                        screenDragPosition = (screenDragPosition + deltaMs).coerceIn(0L, duration)
                        seekIndicatorText = "${formatSrtTime(screenDragPosition).substringBefore(",")} / ${formatSrtTime(duration).substringBefore(",")}"
                    }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        if (currentIsControlVisible || zoomScale > 1.01f) return@detectVerticalDragGestures
                        val screenWidth = size.width
                        if (offset.x > screenWidth * 0.6f) { // 오른쪽 40% 영역: 밝기
                            isDraggingBrightness = true
                            showBrightnessIndicator = true
                            if (activity != null) {
                                val lp = activity.window.attributes
                                var current = lp.screenBrightness
                                if (current < 0f) {
                                    try {
                                        current = android.provider.Settings.System.getInt(
                                            context.contentResolver, 
                                            android.provider.Settings.System.SCREEN_BRIGHTNESS
                                        ) / 255f
                                    } catch (e: Exception) { current = 0.5f }
                                    lp.screenBrightness = current
                                    activity.window.attributes = lp
                                }
                                brightnessText = "☀ ${(current * 100).toInt()}%"
                            }
                        } else if (offset.x < screenWidth * 0.4f) { // 왼쪽 40% 영역: 볼륨
                            isDraggingVolume = true
                            showVolumeIndicator = true
                            val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                            val currentVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                            val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                            currentVolumeFloat = currentVol.toFloat()
                            volumeText = "🔊 ${(currentVol.toFloat() / maxVol * 100).toInt()}%"
                        }
                    },
                    onDragEnd = { 
                        isDraggingBrightness = false 
                        isDraggingVolume = false
                    },
                    onDragCancel = { 
                        isDraggingBrightness = false 
                        isDraggingVolume = false
                    },
                    onVerticalDrag = { _: androidx.compose.ui.input.pointer.PointerInputChange, dragAmount: Float ->
                        if (currentIsControlVisible) return@detectVerticalDragGestures
                        val screenHeight = size.height
                        if (isDraggingBrightness && activity != null) {
                            // 위로 스크롤하면 dragAmount가 음수이므로 밝기 증가
                            val deltaBrightness = -(dragAmount / screenHeight) * 1.5f
                            val lp = activity.window.attributes
                            var current = lp.screenBrightness
                            if (current < 0f) current = 0.5f
                            val newBrightness = (current + deltaBrightness).coerceIn(0.01f, 1f)
                            lp.screenBrightness = newBrightness
                            activity.window.attributes = lp
                            brightnessText = "☀ ${(newBrightness * 100).toInt()}%"
                        } else if (isDraggingVolume) {
                            val audioManager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                            val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                            
                            val deltaVol = -(dragAmount / screenHeight) * maxVol * 1.5f
                            currentVolumeFloat = (currentVolumeFloat + deltaVol).coerceIn(0f, maxVol.toFloat())
                            
                            val newVolInt = currentVolumeFloat.toInt()
                            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, newVolInt, 0)
                            
                            volumeText = "🔊 ${(newVolInt.toFloat() / maxVol * 100).toInt()}%"
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointers = event.changes.filter { it.pressed }
                        
                        // 2손가락 이상일 때만 핀치줌 처리
                        if (pointers.size >= 2) {
                            val p1 = pointers[0]
                            val p2 = pointers[1]
                            
                            val prevDist = kotlin.math.sqrt(
                                (p1.previousPosition.x - p2.previousPosition.x).let { it * it } +
                                (p1.previousPosition.y - p2.previousPosition.y).let { it * it }
                            )
                            val currentDist = kotlin.math.sqrt(
                                (p1.position.x - p2.position.x).let { it * it } +
                                (p1.position.y - p2.position.y).let { it * it }
                            )
                            
                            if (prevDist > 0f) {
                                val gestureZoom = currentDist / prevDist
                                val newScale = (zoomScale * gestureZoom).coerceIn(1f, 4f)
                                
                                // 패닝 (두 손가락 중심점 이동)
                                val prevCenter = androidx.compose.ui.geometry.Offset(
                                    (p1.previousPosition.x + p2.previousPosition.x) / 2f,
                                    (p1.previousPosition.y + p2.previousPosition.y) / 2f
                                )
                                val currentCenter = androidx.compose.ui.geometry.Offset(
                                    (p1.position.x + p2.position.x) / 2f,
                                    (p1.position.y + p2.position.y) / 2f
                                )
                                val pan = currentCenter - prevCenter
                                
                                zoomScale = newScale
                                
                                if (zoomScale > 1.01f) {
                                    val maxOffsetX = (size.width * (zoomScale - 1f)) / 2f
                                    val maxOffsetY = (size.height * (zoomScale - 1f)) / 2f
                                    zoomOffsetX = (zoomOffsetX + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
                                    zoomOffsetY = (zoomOffsetY + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                } else {
                                    zoomOffsetX = 0f
                                    zoomOffsetY = 0f
                                }
                                
                                zoomIndicatorText = "${String.format("%.1f", zoomScale)}x"
                                showZoomIndicator = true
                                zoomIndicatorTrigger++
                            }
                            
                            // 2손가락일 때 이벤트 소비하여 다른 제스처 방지
                            pointers.forEach { it.consume() }
                        }
                    }
                }
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionCenter -> {
                            if (!isControlVisible) { onControlVisibilityChange(true); hideTimerKey++ }
                            else if (focusedButtonIndex != 100) executeButton(focusedButtonIndex)
                            true
                        }
                        Key.DirectionLeft -> {
                            if (isControlVisible) {
                                if (focusedButtonIndex == 100) {
                                    if (useVlcFallback) {
                                        val base = vlcTargetSeekPosition ?: vlcPlayer.getCurrentPosition()
                                        vlcTargetSeekPosition = (base - 5_000L).coerceAtLeast(0L)
                                        lastSeekTriggerTime = System.currentTimeMillis()
                                    } else {
                                        exoPlayer.seekTo((exoPlayer.currentPosition - 5_000L).coerceAtLeast(0L))
                                    }
                                } else {
                                    focusedButtonIndex = when (focusedButtonIndex) {
                                        6 -> 5
                                        15 -> 14
                                        7 -> 9
                                        12 -> -100 // Close -> Subtitle/Audio Settings
                                        1 -> 0
                                        2 -> 1
                                        3 -> 2
                                        4 -> 3
                                        0 -> 10
                                        11 -> 4
                                        13 -> 11
                                        else -> focusedButtonIndex
                                    }
                                }
                                resetHideTimer()
                            } else {
                                if (useVlcFallback) {
                                    val base = vlcTargetSeekPosition ?: vlcPlayer.getCurrentPosition()
                                    vlcTargetSeekPosition = (base - remoteSeekTime * 1000L).coerceAtLeast(0L)
                                    lastSeekTriggerTime = System.currentTimeMillis()
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - remoteSeekTime * 1000L).coerceAtLeast(0L))
                                }
                            }
                            true
                        }
                        Key.DirectionRight -> {
                            if (isControlVisible) {
                                if (focusedButtonIndex == 100) {
                                    if (useVlcFallback) {
                                        val base = vlcTargetSeekPosition ?: vlcPlayer.getCurrentPosition()
                                        val dur = vlcPlayer.getDuration().coerceAtLeast(0L)
                                        vlcTargetSeekPosition = (base + 5_000L).coerceAtMost(dur)
                                        lastSeekTriggerTime = System.currentTimeMillis()
                                    } else {
                                        exoPlayer.seekTo((exoPlayer.currentPosition + 5_000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                                    }
                                } else {
                                    focusedButtonIndex = when (focusedButtonIndex) {
                                        5 -> 6
                                        14 -> 15
                                        9 -> 7
                                        -100 -> 12 // Subtitle/Audio Settings -> Close
                                        6, 15, 7 -> 12 // Right from left panel -> Close
                                        10 -> 0
                                        0 -> 1
                                        1 -> 2
                                        2 -> 3
                                        3 -> 4
                                        4 -> 11
                                        11 -> 13
                                        else -> focusedButtonIndex
                                    }
                                }
                                resetHideTimer()
                            } else {
                                if (useVlcFallback) {
                                    val base = vlcTargetSeekPosition ?: vlcPlayer.getCurrentPosition()
                                    val dur = vlcPlayer.getDuration().coerceAtLeast(0L)
                                    vlcTargetSeekPosition = (base + remoteSeekTime * 1000L).coerceAtMost(dur)
                                    lastSeekTriggerTime = System.currentTimeMillis()
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + remoteSeekTime * 1000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                                }
                            }
                            true
                        }
                        Key.MediaPrevious -> {
                            if (useVlcFallback) {
                                vlcPlayer.seekTo((vlcPlayer.getCurrentPosition() - bluetoothSeekTime * 1000L).coerceAtLeast(0L))
                            } else {
                                exoPlayer.seekTo((exoPlayer.currentPosition - bluetoothSeekTime * 1000L).coerceAtLeast(0L))
                            }
                            true
                        }
                        Key.MediaNext -> {
                            if (useVlcFallback) {
                                val dur = vlcPlayer.getDuration().coerceAtLeast(0L)
                                vlcPlayer.seekTo((vlcPlayer.getCurrentPosition() + bluetoothSeekTime * 1000L).coerceAtMost(dur))
                            } else {
                                exoPlayer.seekTo((exoPlayer.currentPosition + bluetoothSeekTime * 1000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (isControlVisible) {
                                focusedButtonIndex = when (focusedButtonIndex) {
                                    10, 11 -> 1 // lock/resize -> -10s
                                    13 -> 3 // speed -> +10s
                                    0, 1, 2, 3, 4 -> 100 // Top bottom row -> Slider
                                    100 -> 9 // Slider -> Speed Minus
                                    9, 7 -> 14 // Speed -> Sync
                                    14, 15 -> 5 // Sync -> Size
                                    5, 6 -> -100 // Size -> Subtitle/Audio Settings
                                    -100 -> -101 // Subtitle/Audio Settings -> Player Settings
                                    12 -> 12 // Close stays
                                    else -> focusedButtonIndex
                                }
                                resetHideTimer()
                            } else {
                                subtitleScale = minOf(3.0f, subtitleScale + 0.15f)
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            if (isControlVisible) {
                                focusedButtonIndex = when (focusedButtonIndex) {
                                    -101 -> -100 // Player Settings -> Subtitle/Audio Settings
                                    -100 -> 5 // Subtitle/Audio Settings -> Size Minus
                                    12 -> 100 // Close -> Slider
                                    5, 6 -> 14 // Size -> Sync
                                    14, 15 -> 9 // Sync -> Speed
                                    9, 7 -> 100 // Speed -> Slider
                                    100 -> 2 // Slider -> Play/Pause
                                    0 -> 10 // Prev -> Lock
                                    1, 2 -> 11 // -10s, Play -> Resize
                                    3, 4 -> 13 // +10s, Next -> Speed toggle
                                    else -> focusedButtonIndex
                                }
                                resetHideTimer()
                            } else {
                                subtitleScale = maxOf(0.5f, subtitleScale - 0.15f)
                            }
                            true
                        }
                        Key.Back -> { 
                            // onKeyDown/onKeyUp에서 triggerBack()이 컨트롤하므로 여기서는 처리 안 함
                            false 
                        }
                        else -> {
                            when (event.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_BUTTON_L1 -> {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - bluetoothSeekTime * 1000L).coerceAtLeast(0L))
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_BUTTON_R1 -> {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + bluetoothSeekTime * 1000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                } else false
            }
    ) {
        // --- Video surface ---
        val useTextureView = remember { SettingsStore.getUseTextureView(context) }
        val isAudioFile = remember(videoUrl, isAudio) {
            isAudio || 
            videoUrl.lowercase().let { url ->
                url.endsWith(".mp3") || url.endsWith(".flac") || url.endsWith(".ape") ||
                url.endsWith(".m4a") || url.endsWith(".wav") || url.endsWith(".ogg") ||
                url.endsWith(".aac")
            } || 
            title.lowercase().let { name ->
                name.endsWith(".mp3") || name.endsWith(".flac") || name.endsWith(".ape") ||
                name.endsWith(".m4a") || name.endsWith(".wav") || name.endsWith(".ogg") ||
                name.endsWith(".aac")
            }
        }

        if (isAudioFile && !useVlcFallback) {
            AudioPlayerOverlay(
                modifier = Modifier.fillMaxSize(),
                audioUrl = videoUrl,
                title = title,
                player = exoPlayer,
                vlcPlayer = null,
                useVlcFallback = false
            )
        } else if (!isAudioFile) {
            if (!isSubReady) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.7f)),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            AndroidView(
                factory = { ctx ->
                    val playerView = if (useTextureView) {
                        android.view.LayoutInflater.from(ctx).inflate(R.layout.player_view_texture, null) as androidx.media3.ui.PlayerView
                    } else {
                        androidx.media3.ui.PlayerView(ctx)
                    }
                    
                    playerView.apply {
                        PlayerSingleton.activityPlayerView = this
                        player = exoPlayer
                        useController = false // Use custom TV controller
                        keepScreenOn = true // 재생 중 화면 꺼짐 방지
                        subtitleView?.visibility = android.view.View.VISIBLE
                        subtitleView?.setStyle(
                            androidx.media3.ui.CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                android.graphics.Color.BLACK,
                                null
                            )
                        )
                        exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
                            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                android.util.Log.e("VideoPlayerScreen", "ExoPlayer Error: ${error.errorCode} ${error.message}", error)
                            }
                            
                            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                                videoSizeState = videoSize
                            }
                            
                            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                                var foundAss = false
                                for (group in tracks.groups) {
                                    if (group.type == androidx.media3.common.C.TRACK_TYPE_TEXT && group.isSelected) {
                                        for (i in 0 until group.mediaTrackGroup.length) {
                                            if (group.isTrackSelected(i)) {
                                                val format = group.mediaTrackGroup.getFormat(i)
                                                val mime = format.sampleMimeType?.lowercase() ?: ""
                                                if (mime.contains("ssa") || mime.contains("ass")) {
                                                    foundAss = true
                                                    break
                                                }
                                            }
                                        }
                                    }
                                }
                                if (foundAss && !useVlcFallback) {
                                    android.util.Log.i("ExoPlayer_Debug", "📝 내장 ASS 자막 감지 → ExoPlayer 렌더링 한계로 인해 즉시 VLC로 폴백합니다.")
                                    isAssFallback = true
                                    useVlcFallback = true
                                }
                            }
                        })
                    }
                },
                update = { playerView ->
                    val subExt = subtitleExtension
                    val subUrl = subtitleUrl
                    val isAss = isAssTrack ||
                                subExt?.equals("ass", ignoreCase = true) == true || 
                                subExt?.equals("ssa", ignoreCase = true) == true ||
                                subUrl?.lowercase()?.endsWith(".ass") == true ||
                                subUrl?.lowercase()?.endsWith(".ssa") == true
                                
                    playerView.subtitleView?.setViewType(
                        if (isAss) androidx.media3.ui.SubtitleView.VIEW_TYPE_WEB
                        else androidx.media3.ui.SubtitleView.VIEW_TYPE_CANVAS
                    )
                    
                    val pipSubtitleMultiplier = if (isInPipMode) 2.0f else 1.0f
                    playerView.subtitleView?.setFractionalTextSize(
                        androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale * pipSubtitleMultiplier
                    )
                    
                    val showOverlay = isControlVisible && !isInPipMode
                    playerView.subtitleView?.setBottomPaddingFraction(
                        if (showOverlay) 0.45f else androidx.media3.ui.SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
                    )
                    
                    if (isAss) {
                        val offset = if (showOverlay) -(playerView.height * 0.30f) else 0f
                        playerView.subtitleView?.translationY = offset
                    } else {
                        playerView.subtitleView?.translationY = 0f
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = zoomOffsetX
                        translationY = zoomOffsetY
                    }
            )

        }

        // ── VLC LibVLC 폴백 플레이어 ─────────────────────────────────
        // AVI+Xvid/DivX 파일은 VLC가 직접 재생
        // surfaceChanged에서 실제 화면 크기를 받은 후 재생 시작 → 전체 화면 보장
        if (useVlcFallback) {
            vlcPlayer.isAssSubtitleActive = isAssFallback
            vlcPlayer.isEmbeddedSubtitleActive = useVlcNativeSubtitle
            
            // VLC 내장 ASS 렌더러(libass)는 자막을 영상 위에 직접 합성하므로 자막만 따로 움직일 수 없습니다.
            // 컨트롤바가 나오면 영상 자체를 위로 살짝 올려 자막이 가리지 않도록 합니다.
            val showOverlay = isControlVisible && !isInPipMode
            val targetVlcYOffset = if (showOverlay && isAssFallback) (-100).dp else 0.dp
            val vlcYOffset = androidx.compose.animation.core.animateDpAsState(
                targetValue = targetVlcYOffset,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 300)
            ).value
            
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = vlcYOffset)
            ) {
                AndroidView(
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).also { sv ->
                            sv.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                override fun surfaceCreated(h: android.view.SurfaceHolder) {
                                    android.util.Log.d("ExoPlayer_Debug", "📐 VLC Surface 생성됨")
                                }
                                override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w: Int, h2: Int) {
                                    // ★ 핵심: 실제 화면 크기(w, h2)가 확정된 후 재생/크기 업데이트
                                    android.util.Log.i("ExoPlayer_Debug", "📐 VLC surfaceChanged: ${w}x${h2}")
                                    PlayerSingleton.activityVlcSurface = sv
                                    PlayerSingleton.activityVlcSurfaceWidth = w
                                    PlayerSingleton.activityVlcSurfaceHeight = h2
                                    if (!PlayerSingleton.isFloatingPlayerActive) {
                                        vlcPlayer.onSurfaceReady(sv, w, h2)
                                    }
                                }
                                override fun surfaceDestroyed(h: android.view.SurfaceHolder) {
                                    if (PlayerSingleton.activityVlcSurface === sv) {
                                        PlayerSingleton.activityVlcSurface = null
                                        PlayerSingleton.activityVlcSurfaceWidth = 0
                                        PlayerSingleton.activityVlcSurfaceHeight = 0
                                    }
                                    if (!PlayerSingleton.isFloatingPlayerActive) {
                                        vlcPlayer.releaseMediaPlayer()
                                    }
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // VLC 재생 시 Compose 기반 자막 오버레이 추가 (ASS/SSA는 제외)
                if (!finalSubtitleUrl.isNullOrEmpty()) {
                    val isAssOverlay = finalSubtitleExt?.equals("ass", ignoreCase = true) == true || 
                                       finalSubtitleExt?.equals("ssa", ignoreCase = true) == true ||
                                       finalSubtitleUrl!!.lowercase().endsWith(".ass") || 
                                       finalSubtitleUrl!!.lowercase().endsWith(".ssa")
                    if (!isAssOverlay) {
                        VlcSubtitleOverlay(
                            subtitleUrl = finalSubtitleUrl!!,
                            subtitleExt = finalSubtitleExt,
                            vlcPlayer = vlcPlayer,
                            subtitleScale = subtitleScale,
                            subtitleOffsetMs = subtitleOffsetMs,
                            isControlVisible = isControlVisible && (mainActivity?.isInPipMode?.value != true),
                            isInPipMode = isInPipMode
                        )
                    }
                }

                // 오디오 파일인 경우 VLC SurfaceView 위에 덮어씌움
                if (isAudioFile) {
                    AudioPlayerOverlay(
                        modifier = Modifier.fillMaxSize(),
                        audioUrl = videoUrl,
                        title = title,
                        player = null,
                        vlcPlayer = vlcPlayer,
                        useVlcFallback = true
                    )
                }
            }
            DisposableEffect(Unit) {
                onDispose {
                    if (!PlayerSingleton.isFloatingPlayerActive) vlcPlayer.releaseMediaPlayer()
                }
            }
        }

        // --- Zoom Indicator (상단 중앙) ---

        androidx.compose.animation.AnimatedVisibility(
            visible = showZoomIndicator,
            enter = androidx.compose.animation.fadeIn(tween(200)),
            exit = androidx.compose.animation.fadeOut(tween(400)),
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.TopCenter)
                .padding(top = 60.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Color.Black.copy(alpha = 0.65f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "🔍 $zoomIndicatorText",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val showOverlay = isControlVisible && !isInPipMode

        // --- Title Overlay (Top Center) ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showOverlay,
            enter = androidx.compose.animation.fadeIn(tween(250)) + androidx.compose.animation.slideInVertically(tween(300)) { -it },
            exit = androidx.compose.animation.fadeOut(tween(250)) + androidx.compose.animation.slideOutVertically(tween(300)) { -it },
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 16.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // --- TV Control Overlay (bottom) ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showOverlay,
            enter = androidx.compose.animation.fadeIn(tween(250)),
            exit = androidx.compose.animation.fadeOut(tween(250)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
        ) {
            val progress = (currentPosition.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
            val configuration = androidx.compose.ui.platform.LocalConfiguration.current
            val isPortrait = configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6180F23), Color(0xFF180F23)))
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 72.dp, end = 72.dp, top = 20.dp, bottom = if (isPortrait) 56.dp else 16.dp)
            ) {
                // Progress Slider (Interactive)
                if (showProgressBar) {
                    if (isDragging) {
                        Box(
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.CenterHorizontally)
                                .padding(bottom = 6.dp)
                                .background(Color.Black.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .border(1.dp, PrimaryColor, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${formatSrtTime(dragPosition).substringBefore(",")} / ${formatSrtTime(totalDuration).substringBefore(",")}",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    Slider(
                        value = if (isDragging) dragPosition.toFloat() else if (vlcTargetSeekPosition != null) vlcTargetSeekPosition!!.toFloat() else currentPosition.toFloat(),
                        enabled = !useVlcFallback || totalDuration > 1000L,
                        onValueChange = { 
                            isDragging = true
                            dragPosition = it.toLong()
                            resetHideTimer()
                        },
                        onValueChangeFinished = {
                            if (useVlcFallback) vlcPlayer.seekTo(dragPosition) else exoPlayer.seekTo(dragPosition)
                            isDragging = false
                        },
                        valueRange = 0f..totalDuration.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = if (!useVlcFallback || totalDuration > 1000L) PrimaryColor else Color.Gray,
                            activeTrackColor = if (!useVlcFallback || totalDuration > 1000L) PrimaryColor else Color.Gray,
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 0.dp)
                            .border(
                                width = if (focusedButtonIndex == 100) 3.dp else 0.dp,
                                color = if (focusedButtonIndex == 100) PrimaryColor else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                            )
                    )
                }
                
                if (showPlayTime) {
                    val displayCurrentTime = if (isDragging) dragPosition else (vlcTargetSeekPosition ?: currentPosition)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatSrtTime(displayCurrentTime).substringBefore(","), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                        Text(formatSrtTime(totalDuration).substringBefore(","), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
                    }
                }

                // Control buttons row
                if (isPortrait) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            TvControlButton(label = "⏮\n이전", isFocused = focusedButtonIndex == 0, highlightColor = PrimaryColor, onClick = { executeButton(0) }, enabled = hasPrevious)
                            Spacer(Modifier.width(8.dp))
                            TvControlButton(label = "◀◀\n-${seekTime}초", isFocused = focusedButtonIndex == 1, highlightColor = PrimaryColor, onClick = { executeButton(1) })
                            Spacer(Modifier.width(8.dp))
                            TvControlButton(label = if (isPlaying) "⏸" else "▶", isFocused = focusedButtonIndex == 2, highlightColor = PrimaryColor, isLarge = true, onClick = { executeButton(2) })
                            Spacer(Modifier.width(8.dp))
                            TvControlButton(label = "+${seekTime}초\n▶▶", isFocused = focusedButtonIndex == 3, highlightColor = PrimaryColor, onClick = { executeButton(3) })
                            Spacer(Modifier.width(8.dp))
                            TvControlButton(label = "⏭\n다음", isFocused = focusedButtonIndex == 4, highlightColor = PrimaryColor, onClick = { executeButton(4) }, enabled = hasNext)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            TvControlButton(label = if (isOrientationLocked) "회전\n잠금" else "회전\n해제", isFocused = focusedButtonIndex == 10, highlightColor = PrimaryColor, onClick = { executeButton(10) })
                            Spacer(Modifier.width(16.dp))
                            TvControlButton(label = "PIP\n재생", isFocused = focusedButtonIndex == 11, highlightColor = PrimaryColor, onClick = { executeButton(11) })
                            Spacer(Modifier.width(16.dp))
                            TvControlButton(label = if (isCasting) "📺\n연결✓" else "📺\n캐스트", isFocused = focusedButtonIndex == 13, highlightColor = if (isCasting) Color(0xFF4CAF50) else PrimaryColor, onClick = { executeButton(13) })
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        TvControlButton(label = "⏮\n이전", isFocused = focusedButtonIndex == 0, highlightColor = PrimaryColor, onClick = { executeButton(0) }, enabled = hasPrevious)
                        Spacer(Modifier.width(8.dp))
                        TvControlButton(label = "◀◀\n-${seekTime}초", isFocused = focusedButtonIndex == 1, highlightColor = PrimaryColor, onClick = { executeButton(1) })
                        Spacer(Modifier.width(8.dp))
                        TvControlButton(label = if (isPlaying) "⏸" else "▶", isFocused = focusedButtonIndex == 2, highlightColor = PrimaryColor, isLarge = true, onClick = { executeButton(2) })
                        Spacer(Modifier.width(8.dp))
                        TvControlButton(label = "+${seekTime}초\n▶▶", isFocused = focusedButtonIndex == 3, highlightColor = PrimaryColor, onClick = { executeButton(3) })
                        Spacer(Modifier.width(8.dp))
                        TvControlButton(label = "⏭\n다음", isFocused = focusedButtonIndex == 4, highlightColor = PrimaryColor, onClick = { executeButton(4) }, enabled = hasNext)
                        Spacer(Modifier.width(16.dp))
                        TvControlButton(label = if (isOrientationLocked) "회전\n잠금" else "회전\n해제", isFocused = focusedButtonIndex == 10, highlightColor = PrimaryColor, onClick = { executeButton(10) })
                        Spacer(Modifier.width(16.dp))
                        TvControlButton(label = "PIP\n재생", isFocused = focusedButtonIndex == 11, highlightColor = PrimaryColor, onClick = { executeButton(11) })
                        Spacer(Modifier.width(16.dp))
                        TvControlButton(label = if (isCasting) "📺\n연결✓" else "📺\n캐스트", isFocused = focusedButtonIndex == 13, highlightColor = if (isCasting) Color(0xFF4CAF50) else PrimaryColor, onClick = { executeButton(13) })
                    }
                }

            }
        }

        androidx.compose.animation.AnimatedVisibility(
            // 현재 위치 표시는 유지하고, 조작 버튼은 시스템 PiP 메뉴의 RemoteAction으로 제공합니다.
            visible = isInPipMode,
            enter = androidx.compose.animation.fadeIn(tween(120)),
            exit = androidx.compose.animation.fadeOut(tween(120)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xD9161020), Color(0xF5161020))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                val displayedPosition = when {
                    isDragging -> dragPosition
                    useVlcFallback && vlcTargetSeekPosition != null -> vlcTargetSeekPosition!!
                    else -> currentPosition
                }.coerceIn(0L, totalDuration.coerceAtLeast(1L))

                // 현재/전체 시간과 진행 표시를 한 줄에 배치해 작은 PiP에서도 위치를 쉽게 확인합니다.
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .pointerInput(totalDuration) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                fun updatePosition(x: Float) {
                                    val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    dragPosition = (totalDuration.coerceAtLeast(1L) * fraction).toLong()
                                }
                                val dragStart = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                                    isDragging = true
                                    updatePosition(change.position.x)
                                    change.consume()
                                }
                                if (dragStart == null) {
                                    // 손가락을 끌지 않고 탭한 경우에도 해당 위치로 이동합니다.
                                    updatePosition(down.position.x)
                                } else {
                                    drag(down.id) { change ->
                                        updatePosition(change.position.x)
                                        change.consume()
                                    }
                                }
                                val target = dragPosition.coerceIn(0L, totalDuration.coerceAtLeast(1L))
                                if (useVlcFallback) vlcPlayer.seekTo(target) else exoPlayer.seekTo(target)
                                isDragging = false
                            }
                        }
                ) {
                    val progress = (displayedPosition.toFloat() / totalDuration.coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    val progressTrackWidth = (maxWidth - 16.dp).coerceAtLeast(14.dp)
                    val thumbOffset = ((progressTrackWidth - 14.dp) * progress)
                        .coerceIn(0.dp, progressTrackWidth - 14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(androidx.compose.ui.Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatCompactPipTime(displayedPosition, totalDuration),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Start
                        )
                        Text(
                            text = formatCompactPipTime(totalDuration, totalDuration),
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 20.sp,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(progressTrackWidth)
                            .height(14.dp)
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .align(androidx.compose.ui.Alignment.Center)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.42f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress)
                                    .background(PrimaryColor)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.CenterStart)
                                .offset(x = thumbOffset)
                                .size(14.dp)
                                .border(
                                    width = 2.dp,
                                    color = Color.White,
                                    shape = androidx.compose.foundation.shape.CircleShape
                                )
                                .background(
                                    PrimaryColor,
                                    shape = androidx.compose.foundation.shape.CircleShape
                                )
                        )
                    }
                }

                if (!isInPipMode) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    PipControlButton(
                        modifier = Modifier.weight(1f),
                        label = "↶ ${seekTime}s",
                        actionLabel = "${seekTime}초 되감기",
                        onClick = { executeButton(1) }
                    )
                    PipControlButton(
                        modifier = Modifier.weight(1f),
                        label = if (isPlaying) "Ⅱ" else "▶",
                        actionLabel = if (isPlaying) "일시정지" else "재생",
                        onClick = { executeButton(2) }
                    )
                    PipControlButton(
                        modifier = Modifier.weight(1f),
                        label = "${seekTime}s ↷",
                        actionLabel = "${seekTime}초 빨리감기",
                        onClick = { executeButton(3) }
                    )
                }
            }
        }

        // --- Seek Indicator Overlay ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showSeekIndicator,
            enter = androidx.compose.animation.fadeIn(tween(150)),
            exit = androidx.compose.animation.fadeOut(tween(300)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = seekIndicatorText,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // --- Center Pause Indicator ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showCenterPauseIcon,
            enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
            exit = androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), androidx.compose.foundation.shape.CircleShape)
                    .padding(32.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = "⏸",
                    color = Color.White,
                    fontSize = 64.sp
                )
            }
        }

        // --- Long Press 2X Indicator ---
        androidx.compose.animation.AnimatedVisibility(
            visible = isLongPressing,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = "2X ▶ ${formatSrtTime(currentPosition).substringBefore(",")}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // --- Brightness Indicator Overlay ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showBrightnessIndicator,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd).padding(end = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = brightnessText,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // --- Volume Indicator Overlay ---
        androidx.compose.animation.AnimatedVisibility(
            visible = showVolumeIndicator,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(150)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.CenterStart).padding(start = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text(
                    text = volumeText,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        // ── 왼쪽 통합 패널: 설정 버튼 + 자막/재생 조절 ──────────────
        androidx.compose.animation.AnimatedVisibility(
            visible = showOverlay,
            enter = androidx.compose.animation.fadeIn(tween(250)) + androidx.compose.animation.slideInHorizontally(tween(300)) { -it },
            exit = androidx.compose.animation.fadeOut(tween(250)) + androidx.compose.animation.slideOutHorizontally(tween(300)) { -it },
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(top = 8.dp, start = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { resetHideTimer() },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // ── 설정 버튼 그룹 ──
                // 플레이 설정 버튼
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .border(1.dp, if (focusedButtonIndex == -101) PrimaryColor else Color.White.copy(alpha = 0.25f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .clickable(
                            indication = null,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        ) {
                            showPlayerSettingsDialog = true
                            resetHideTimer()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = "플레이설정",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 자막/음성 설정 버튼
                if (subtitleTrackLabels.isNotEmpty() || audioTrackLabels.size > 1) {
                    Box(
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .border(1.dp, if (focusedButtonIndex == -100) PrimaryColor else Color.White.copy(alpha = 0.25f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .clickable(
                                indication = null,
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            ) {
                                showSubtitleDialog = true
                                resetHideTimer()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Text(
                            text = "자막/음성",
                            color = if (isSubtitleDisabled) Color.White.copy(alpha = 0.4f) else Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // ── 자막 & 재생속도 조절 컨트롤 ──
                Column(
                    modifier = Modifier
                        .wrapContentWidth()
                        .background(Color.Black.copy(alpha = 0.7f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // ─── 자막크기: 100% [－][＋] ───
                    Text("자막크기", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 5) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { subtitleScale = maxOf(0.5f, subtitleScale - 0.15f); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("－", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                        Text("${(subtitleScale * 100).toInt()}%", color = if (subtitleScale != 1.0f) Color(0xFF80D8FF) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 6) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { subtitleScale = minOf(3.0f, subtitleScale + 0.15f); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("＋", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }

                    Box(Modifier.width(110.dp).height(1.dp).background(Color.White.copy(alpha = 0.12f)))

                    // ─── 자막싱크: 0s [－][＋] ───
                    Text("자막싱크", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 14) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { subtitleOffsetMs = subtitleOffsetAfterSyncButton(subtitleOffsetMs, isPlusButton = false); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("－", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                        Text(if (subtitleOffsetMs == 0L) "0s" else "${if (subtitleOffsetMs > 0) "+" else ""}${subtitleOffsetMs / 1000f}s", color = if (subtitleOffsetMs != 0L) Color(0xFFFFD54F) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 15) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { subtitleOffsetMs = subtitleOffsetAfterSyncButton(subtitleOffsetMs, isPlusButton = true); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("＋", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }

                    Box(Modifier.width(110.dp).height(1.dp).background(Color.White.copy(alpha = 0.12f)))

                    // ─── 재생속도: 1.0x [－][＋] ───
                    Text("재생속도", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 9) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { currentSpeed = (kotlin.math.round((currentSpeed - 0.1f) * 10f) / 10f).coerceIn(0.1f, 3.0f); if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("－", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                        Text("${currentSpeed}x", color = if (currentSpeed != 1.0f) Color(0xFFA5D6A7) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Box(Modifier.size(28.dp).background(if (focusedButtonIndex == 7) PrimaryColor else Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape).clickable { currentSpeed = (kotlin.math.round((currentSpeed + 0.1f) * 10f) / 10f).coerceIn(0.1f, 3.0f); if (useVlcFallback) vlcPlayer.setSpeed(currentSpeed) else exoPlayer.setPlaybackSpeed(currentSpeed); resetHideTimer() }, contentAlignment = androidx.compose.ui.Alignment.Center) { Text("＋", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // ── 종료(닫기) 플로팅 버튼 (오른쪽 상단) ──────────────────────
        androidx.compose.animation.AnimatedVisibility(
            visible = showOverlay,
            enter = androidx.compose.animation.fadeIn(tween(250)),
            exit = androidx.compose.animation.fadeOut(tween(250)),
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(top = 48.dp, end = 56.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.CircleShape)
                    .border(2.dp, if (focusedButtonIndex == 12) PrimaryColor else Color.White.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape)
                    .clickable { executeButton(12) },
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text("✕", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        // ── 캐스팅 오버레이 ──────────────────────────────────────────
        if (isCasting && currentRenderer != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f)),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                // X 종료 버튼 (우측 상단)
                Box(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.TopEnd)
                        .padding(16.dp)
                        .size(44.dp)
                        .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape)
                        .clickable { onStopCasting() },
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text("✕", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Text("📺", style = MaterialTheme.typography.displayLarge)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "\"${currentRenderer.details?.friendlyName ?: "스마트 TV"}\"에서 재생 중",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = title,
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))

                    // Slider 드래그 상태 관리
                    var isCastDragging by remember { mutableStateOf(false) }
                    var castDragValue by remember { mutableFloatStateOf(0f) }
                    val castProgress = if (isCastDragging) castDragValue else (castPosition.toFloat() / castDuration.toFloat()).coerceIn(0f, 1f)
                    val currentCastDragTime = (castDragValue * castDuration).toLong()

                    if (isCastDragging) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 6.dp)
                                .background(Color.Black.copy(alpha = 0.85f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFF4CAF50), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${formatSrtTime(currentCastDragTime).substringBefore(",")} / ${formatSrtTime(castDuration).substringBefore(",")}",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Slider(
                        value = castProgress,
                        onValueChange = { newVal ->
                            isCastDragging = true
                            castDragValue = newVal
                        },
                        onValueChangeFinished = {
                            val seekMs = (castDragValue * castDuration).toLong()
                            onCastSeek(seekMs)
                            castPosition = seekMs
                            isCastDragging = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF4CAF50),
                            activeTrackColor = Color(0xFF4CAF50),
                            inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier.fillMaxWidth(0.8f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(0.8f),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatSrtTime(if (isCastDragging) currentCastDragTime else castPosition).substringBefore(","), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                        Text(formatSrtTime(castDuration).substringBefore(","), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                    }

                    Spacer(Modifier.height(20.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape)
                                .clickable { onCastSeek((castPosition - 10000L).coerceAtLeast(0L)) },
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text("◀◀", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }

                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(Color(0xFF4CAF50), androidx.compose.foundation.shape.CircleShape)
                                .clickable { if (castIsPlaying) onCastPause() else onCastResume() },
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text(
                                text = if (castIsPlaying) "⏸" else "▶",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape)
                                .clickable { onCastSeek((castPosition + 10000L).coerceAtMost(castDuration)) },
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text("▶▶", color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    Box(
                        modifier = Modifier
                            .background(Color(0x44FF5252), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .clickable { onStopCasting() }
                            .padding(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Text("연결 해제", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // ── 캐스트 에러 메시지 ──
        castErrorMessage?.let { msg ->
            LaunchedEffect(msg) {
                delay(3000L)
                castErrorMessage = null
            }
            Box(
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopCenter)
                    .padding(top = 60.dp)
                    .background(Color(0xCC333333), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(msg, color = Color(0xFFFF5252), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    } // End of CompositionLocalProvider

    if (showFloatingPlayerPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showFloatingPlayerPermissionDialog = false },
            title = { Text("플로팅 플레이어 권한 안내") },
            text = {
                Text(
                    "다른 앱 위에 동영상을 띄우고 진행 막대를 직접 드래그해 탐색하려면 ‘다른 앱 위에 표시’ 권한이 필요합니다. " +
                        "권한은 이 기능을 선택했을 때만 요청됩니다. 허용하지 않아도 시스템 PiP로 시청할 수 있지만, 시스템 PiP에서는 진행 막대 드래그가 지원되지 않습니다."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showFloatingPlayerPermissionDialog = false
                    val videoSize = videoSizeState
                    mainActivity?.openFloatingPlayerPermissionSettings(
                        useVlc = useVlcFallback,
                        title = title,
                        seekSeconds = seekTime,
                        videoWidth = videoSize?.width?.takeIf { it > 0 } ?: 16,
                        videoHeight = videoSize?.height?.takeIf { it > 0 } ?: 9
                    )
                }) { Text("권한 설정") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFloatingPlayerPermissionDialog = false
                    mainActivity?.enterPipMode()
                }) { Text("시스템 PiP 사용") }
            }
        )
    }

    // ── 렌더러 선택 다이얼로그 ──────────────────────────────────────
    if (showRendererDialog) {
        LaunchedEffect(Unit) { onSearchRenderers() }

        AlertDialog(
            onDismissRequest = { showRendererDialog = false },
            title = {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("📺 ", style = MaterialTheme.typography.headlineSmall)
                    Text("스마트 TV로 전송", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    if (finalSubtitleUrl != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    castSubtitleBurnIn = !castSubtitleBurnIn
                                    SettingsStore.saveCastSubtitleBurnInEnabled(context, castSubtitleBurnIn)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("외장 자막을 영상에 입혀서 재생", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "(내장 자막으로 나올 시 외장 자막을 입혀서 제공합니다.)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                                Text(
                                    if (castSubtitleBurnIn) "현재 ON · 변환 완료 후 재생됩니다."
                                    else "현재 OFF · 기존 DLNA 전송 방식을 사용합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                            Switch(
                                checked = castSubtitleBurnIn,
                                onCheckedChange = { enabled ->
                                    castSubtitleBurnIn = enabled
                                    SettingsStore.saveCastSubtitleBurnInEnabled(context, enabled)
                                }
                            )
                        }
                        if (castSubtitleBurnIn) {
                            Text(
                                "파일 전체를 변환하므로 초기 대기시간과 임시 저장공간이 필요합니다. 변환 중에는 재생이 시작되지 않으며, 실패하면 기존 방식으로 전환합니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Divider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    if (isCasting && currentRenderer != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF4CAF50).copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text("✅ ", style = MaterialTheme.typography.bodyLarge)
                                Column {
                                    Text(
                                        text = currentRenderer.details?.friendlyName ?: "TV",
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF4CAF50)
                                    )
                                    Text("연결됨", style = MaterialTheme.typography.bodySmall, color = Color(0xFF4CAF50).copy(alpha = 0.7f))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Divider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))
                    }

                    if (rendererDevices.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(12.dp))
                                Text("같은 네트워크의 TV를 검색 중...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                        }
                    } else {
                        Text("발견된 기기:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        Spacer(Modifier.height(8.dp))
                        rendererDevices.forEach { device ->
                            val isCurrentDevice = currentRenderer?.identity?.udn == device.identity.udn
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(
                                        if (isCurrentDevice) Color(0xFF4CAF50).copy(alpha = 0.1f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        showRendererDialog = false
                                        // ASS/SSA playback is handled by LibVLC, so ExoPlayer can remain at 0.
                                        // Always read the position from the player that currently owns playback.
                                        val currentPos = if (useVlcFallback) {
                                            vlcPlayer.getCurrentPosition()
                                        } else {
                                            exoPlayer.currentPosition
                                        }.coerceAtLeast(0L)
                                        castPreparationInProgress = castSubtitleBurnIn && finalSubtitleUrl != null
                                        castPreparationProgress = null
                                        castPreparationElapsedSeconds = 0L
                                        castPreparationStartedAt = android.os.SystemClock.elapsedRealtime()
                                        onCastToDevice(
                                            device,
                                            finalSubtitleUrl,
                                            currentPos,
                                            castSubtitleBurnIn,
                                            subtitleOffsetMs,
                                            { progress -> castPreparationProgress = progress }
                                        ) {
                                            castPreparationInProgress = false
                                        }
                                    }
                                    .padding(12.dp)
                            ) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text("📺 ", style = MaterialTheme.typography.bodyLarge)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = device.details?.friendlyName ?: device.displayString,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        val model = device.details?.modelDetails?.modelName ?: ""
                                        if (model.isNotBlank()) {
                                            Text(model, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                        }
                                    }
                                    if (isCurrentDevice) {
                                        Text("✓", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isCasting) {
                        TextButton(onClick = {
                            showRendererDialog = false
                            onStopCasting()
                        }) {
                            Text("연결 해제", color = Color(0xFFFF5252))
                        }
                    }
                    TextButton(onClick = { onSearchRenderers() }) {
                        Text("새로고침")
                    }
                    TextButton(onClick = { showRendererDialog = false }) {
                        Text("닫기")
                    }
                }
            }
        )
    }

    if (castPreparationInProgress) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("전송 준비 중") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        castPreparationProgress?.let { "변환 진행률: $it%" } ?: "영상 분석 및 변환을 준비하고 있습니다…",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (castPreparationProgress == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { (castPreparationProgress!! / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val elapsed = castPreparationElapsedSeconds
                    val hours = elapsed / 3600L
                    val minutes = (elapsed % 3600L) / 60L
                    val seconds = elapsed % 60L
                    Text(
                        String.format(java.util.Locale.US, "경과 시간: %02d:%02d:%02d", hours, minutes, seconds),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "파일 전체를 변환하므로 수분에서 수십 분 걸릴 수 있습니다. 영상 길이·기기 성능·네트워크 속도에 따라 더 오래 걸릴 수 있으며, 변환이 끝나면 재생이 시작됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            },
            confirmButton = {}
        )
    }

    // ── 자막/음성 통합 설정 다이얼로그 ──────────────────────────────────────
    if (showSubtitleDialog) {
        var selectedTab by remember { mutableIntStateOf(0) } // 0: 자막, 1: 음성
        val hasAudioTracks = audioTrackLabels.size > 1

        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = {
                if (hasAudioTracks) {
                    // 탭 UI
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        // 자막 탭
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selectedTab == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    else Color.Transparent,
                                    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
                                )
                                .clickable { selectedTab = 0 }
                                .padding(vertical = 10.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text(
                                "자막 (${subtitleTrackLabels.size})",
                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 15.sp
                            )
                        }
                        // 음성 탭
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selectedTab == 1) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    else Color.Transparent,
                                    androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
                                )
                                .clickable { selectedTab = 1 }
                                .padding(vertical = 10.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text(
                                "음성 (${audioTrackLabels.size})",
                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    // 음성 트랙이 1개 이하면 탭 없이 기존 자막 전용 헤더
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("자막설정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${subtitleTrackLabels.size}개", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (selectedTab == 0 || !hasAudioTracks) {
                        // ── 자막 탭 ──
                        // 끄기 옵션
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(
                                    if (isSubtitleDisabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    userManuallySelectedSubtitle = true
                                    trackSelector.setParameters(
                                        trackSelector.buildUponParameters()
                                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                                    )
                                    isSubtitleDisabled = true
                                    showSubtitleDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("끄기", fontWeight = if (isSubtitleDisabled) FontWeight.Bold else FontWeight.Normal)
                                if (isSubtitleDisabled) {
                                    Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Divider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(4.dp))

                        // 자막 트랙 목록
                        subtitleTrackLabels.forEachIndexed { index, (label, isSelected, mediaTrackGroup) ->
                            val isActive = !isSubtitleDisabled && isSelected
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        userManuallySelectedSubtitle = true
                                        trackSelector.setParameters(
                                            trackSelector.buildUponParameters()
                                                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                                                .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                                                .setOverrideForType(
                                                    androidx.media3.common.TrackSelectionOverride(mediaTrackGroup, 0)
                                                )
                                        )
                                        isSubtitleDisabled = false
                                        showSubtitleDialog = false
                                        android.util.Log.d("VideoPlayerScreen", "User manually selected subtitle track: $label")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(label, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                    if (isActive) {
                                        Text(" ✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        // ── 음성 탭 ──
                        audioTrackLabels.forEachIndexed { index, (label, isSelected, mediaTrackGroup) ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        trackSelector.setParameters(
                                            trackSelector.buildUponParameters()
                                                .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                                                .setOverrideForType(
                                                    androidx.media3.common.TrackSelectionOverride(mediaTrackGroup, 0)
                                                )
                                        )
                                        showSubtitleDialog = false
                                        android.util.Log.d("VideoPlayerScreen", "User selected audio track: $label")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                                    if (isSelected) {
                                        Text(" ✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) {
                    Text("닫기")
                }
            }
        )
    }

    // ── 플레이 설정 다이얼로그 ──────────────────────────────────────
    if (showPlayerSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showPlayerSettingsDialog = false },
            title = {
                Text("플레이설정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // 프로그래스 바 토글
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                                .clickable { 
                                    showProgressBar = !showProgressBar
                                    SettingsStore.saveShowProgressBar(context, showProgressBar)
                                },
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("진행 바 표시", style = MaterialTheme.typography.bodyLarge)
                            androidx.compose.material3.Switch(
                                checked = showProgressBar,
                                onCheckedChange = null
                            )
                        }
                    }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // 플레이 시간 표시 토글
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                                .clickable { 
                                    showPlayTime = !showPlayTime
                                    SettingsStore.saveShowPlayTime(context, showPlayTime)
                                },
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("플레이 시간 표시", style = MaterialTheme.typography.bodyLarge)
                            androidx.compose.material3.Switch(
                                checked = showPlayTime,
                                onCheckedChange = null
                            )
                        }
                    }

                    item { Divider(color = MaterialTheme.colorScheme.outlineVariant) }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // UI 자동 숨김 시간 조절
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("메뉴 자동 숨김", style = MaterialTheme.typography.bodyLarge)
                                Text("${autoHideTime}초", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = autoHideTime.toFloat(),
                                onValueChange = { 
                                    autoHideTime = it.toInt()
                                    SettingsStore.saveAutoHideTime(context, autoHideTime)
                                },
                                valueRange = 1f..10f,
                                steps = 8,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionLeft -> {
                                                if (autoHideTime > 1) {
                                                    autoHideTime -= 1
                                                    SettingsStore.saveAutoHideTime(context, autoHideTime)
                                                }
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (autoHideTime < 10) {
                                                    autoHideTime += 1
                                                    SettingsStore.saveAutoHideTime(context, autoHideTime)
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            )
                        }
                    }

                    item { Divider(color = MaterialTheme.colorScheme.outlineVariant) }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // 버튼 이동 시간 조절
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("하단 버튼 Seek", style = MaterialTheme.typography.bodyLarge)
                                Text("${seekTime}초", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = seekTime.toFloat(),
                                onValueChange = { 
                                    seekTime = it.toInt()
                                    SettingsStore.saveSeekTime(context, seekTime)
                                },
                                valueRange = 1f..30f,
                                steps = 28,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionLeft -> {
                                                if (seekTime > 1) {
                                                    seekTime -= 1
                                                    SettingsStore.saveSeekTime(context, seekTime)
                                                }
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (seekTime < 30) {
                                                    seekTime += 1
                                                    SettingsStore.saveSeekTime(context, seekTime)
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            )
                        }
                    }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // 더블클릭 이동 시간 조절
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("더블클릭 Seek", style = MaterialTheme.typography.bodyLarge)
                                Text("${doubleClickSeekTime}초", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = doubleClickSeekTime.toFloat(),
                                onValueChange = { 
                                    doubleClickSeekTime = it.toInt()
                                    SettingsStore.saveDoubleClickSeekTime(context, doubleClickSeekTime)
                                },
                                valueRange = 1f..30f,
                                steps = 28,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionLeft -> {
                                                if (doubleClickSeekTime > 1) {
                                                    doubleClickSeekTime -= 1
                                                    SettingsStore.saveDoubleClickSeekTime(context, doubleClickSeekTime)
                                                }
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (doubleClickSeekTime < 30) {
                                                    doubleClickSeekTime += 1
                                                    SettingsStore.saveDoubleClickSeekTime(context, doubleClickSeekTime)
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            )
                        }
                    }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // TV 리모컨 좌/우 이동 시간 조절
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("리모컨 Seek", style = MaterialTheme.typography.bodyLarge)
                                Text("${remoteSeekTime}초", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = remoteSeekTime.toFloat(),
                                onValueChange = { 
                                    remoteSeekTime = it.toInt()
                                    SettingsStore.saveRemoteSeekTime(context, remoteSeekTime)
                                },
                                valueRange = 1f..30f,
                                steps = 28,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionLeft -> {
                                                if (remoteSeekTime > 1) {
                                                    remoteSeekTime -= 1
                                                    SettingsStore.saveRemoteSeekTime(context, remoteSeekTime)
                                                }
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (remoteSeekTime < 30) {
                                                    remoteSeekTime += 1
                                                    SettingsStore.saveRemoteSeekTime(context, remoteSeekTime)
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            )
                        }
                    }

                    item {
                        var isFocused by remember { mutableStateOf(false) }
                        // 블루투스 컨트롤러 L/R 이동 시간 조절
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .border(2.dp, if (isFocused) PrimaryColor else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("블투 Seek", style = MaterialTheme.typography.bodyLarge)
                                Text("${bluetoothSeekTime}초", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = bluetoothSeekTime.toFloat(),
                                onValueChange = { 
                                    bluetoothSeekTime = it.toInt()
                                    SettingsStore.saveBluetoothSeekTime(context, bluetoothSeekTime)
                                },
                                valueRange = 1f..30f,
                                steps = 28,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionLeft -> {
                                                if (bluetoothSeekTime > 1) {
                                                    bluetoothSeekTime -= 1
                                                    SettingsStore.saveBluetoothSeekTime(context, bluetoothSeekTime)
                                                }
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (bluetoothSeekTime < 30) {
                                                    bluetoothSeekTime += 1
                                                    SettingsStore.saveBluetoothSeekTime(context, bluetoothSeekTime)
                                                }
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlayerSettingsDialog = false }) {
                    Text("닫기")
                }
            }
        )
    }
}

@Composable
fun TvControlButton(
    label: String,
    isFocused: Boolean,
    highlightColor: Color,
    isLarge: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    val size = if (isLarge) 47.dp else 36.dp
    val alpha = if (enabled) 1f else 0.35f
    // Match Stitch design: Large play button is fully colored, others are slightly translucent
    val isPrimaryFilled = isLarge
    val bgColor = if (isPrimaryFilled) highlightColor else (if (isFocused && enabled) Color.White.copy(alpha = 0.22f) else Color(0x661E293B)) // slate-800/40 equivalent
    val textColor = if (isPrimaryFilled) Color(0xFF180F23) else (if (isFocused && enabled) highlightColor else Color.White)
    val borderColor = if (isFocused && !isPrimaryFilled && enabled) highlightColor else Color.White.copy(alpha = 0.1f)
    val borderWidth = if (isFocused && !isPrimaryFilled && enabled) 2.dp else 1.dp
    val fontSize = if (isLarge) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelSmall
    val shape = androidx.compose.foundation.shape.CircleShape // Stitch design uses rounded-full for buttons

    Box(
        modifier = Modifier
            .size(size)
            .alpha(alpha)
            .border(borderWidth, borderColor, shape)
            .background(bgColor, shape)
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { if (enabled) onClick() },
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            style = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/** 자막 트랙 라벨 생성 (언어코드 → 한글 언어명 + 부가정보) */
fun buildSubtitleLabel(language: String?, id: String?, mimeType: String?, trackLabel: String? = null): String {
    val langName = when (language?.lowercase()) {
        "ko", "kor" -> "한국어"
        "en", "eng" -> "영어"
        "ja", "jpn" -> "일본어"
        "zh", "zho", "chi", "cmn", "yue" -> "중국어"
        "fr", "fre", "fra" -> "프랑스어"
        "de", "ger", "deu" -> "독일어"
        "es", "spa" -> "스페인어"
        "pt", "por" -> "포르투갈어"
        "ru", "rus" -> "러시아어"
        "ar", "ara" -> "아랍어"
        "th", "tha" -> "태국어"
        "vi", "vie" -> "베트남어"
        "id", "ind" -> "인도네시아어"
        "ms", "msa", "may" -> "말레이어"
        "it", "ita" -> "이탈리아어"
        "nl", "nld", "dut" -> "네덜란드어"
        "pl", "pol" -> "폴란드어"
        "tr", "tur" -> "튀르키예어"
        "uk", "ukr" -> "우크라이나어"
        "sv", "swe" -> "스웨덴어"
        "da", "dan" -> "덴마크어"
        "fi", "fin" -> "핀란드어"
        "no", "nor", "nob", "nno" -> "노르웨이어"
        "el", "gre", "ell" -> "그리스어"
        "cs", "cze", "ces" -> "체코어"
        "hu", "hun" -> "헝가리어"
        "ro", "rum", "ron" -> "루마니아어"
        "bg", "bul" -> "불가리아어"
        "hr", "hrv" -> "크로아티아어"
        "sk", "slk", "slo" -> "슬로바키아어"
        "sl", "slv" -> "슬로베니아어"
        "sr", "srp" -> "세르비아어"
        "he", "heb" -> "히브리어"
        "hi", "hin" -> "힌디어"
        "bn", "ben" -> "벵골어"
        "ta", "tam" -> "타밀어"
        "te", "tel" -> "텔루구어"
        "ml", "mal" -> "말라얄람어"
        "ur", "urd" -> "우르두어"
        "fa", "per", "fas" -> "페르시아어"
        "sw", "swa" -> "스와힐리어"
        "tl", "fil" -> "필리핀어"
        "ca", "cat" -> "카탈루냐어"
        "eu", "eus", "baq" -> "바스크어"
        "gl", "glg" -> "갈리시아어"
        "lt", "lit" -> "리투아니아어"
        "lv", "lav" -> "라트비아어"
        "et", "est" -> "에스토니아어"
        "ka", "kat", "geo" -> "조지아어"
        "km", "khm" -> "크메르어"
        "my", "mya", "bur" -> "미얀마어"
        "mn", "mon" -> "몽골어"
        "ne", "nep" -> "네팔어"
        "si", "sin" -> "싱할라어"
        "lo", "lao" -> "라오어"
        "mk", "mkd", "mac" -> "마케도니아어"
        "sq", "sqi", "alb" -> "알바니아어"
        "bs", "bos" -> "보스니아어"
        "af", "afr" -> "아프리칸스어"
        null, "und", "" -> null
        else -> language
    }
    
    // 부가 정보 (SDH, Forced 등 format.label에서 추출)
    val extraInfo = when {
        id == "jsplayer_external_sub" -> "외부"
        trackLabel != null && (trackLabel.contains("SDH", ignoreCase = true) ||
            trackLabel.contains("CC", ignoreCase = true)) -> "SDH"
        trackLabel != null && trackLabel.contains("Forced", ignoreCase = true) -> "강제"
        trackLabel != null && trackLabel.contains("Commentary", ignoreCase = true) -> "코멘터리"
        trackLabel != null && trackLabel.contains("Sign", ignoreCase = true) -> "수화"
        else -> null
    }
    
    return buildString {
        append(langName ?: trackLabel ?: "자막")
        if (extraInfo != null) append(" ($extraInfo)")
    }
}


fun buildAudioTrackLabel(format: androidx.media3.common.Format): String {
    val lang = format.language?.lowercase()
    val langName = when (lang) {
        "ko", "kor" -> "한국어"
        "en", "eng" -> "영어"
        "ja", "jpn" -> "일본어"
        "zh", "zho", "chi", "cmn", "yue" -> "중국어"
        "fr", "fre", "fra" -> "프랑스어"
        "de", "ger", "deu" -> "독일어"
        "es", "spa" -> "스페인어"
        "pt", "por" -> "포르투갈어"
        "ru", "rus" -> "러시아어"
        "ar", "ara" -> "아랍어"
        "th", "tha" -> "태국어"
        "vi", "vie" -> "베트남어"
        "id", "ind" -> "인도네시아어"
        "it", "ita" -> "이탈리아어"
        "hi", "hin" -> "힌디어"
        null, "und", "" -> null
        else -> lang
    }

    val codecName = format.sampleMimeType?.let { mime ->
        when {
            mime.contains("ac4", ignoreCase = true) -> "AC4"
            mime.contains("eac3", ignoreCase = true) || mime.contains("e-ac3", ignoreCase = true) -> "EAC3"
            mime.contains("ac3", ignoreCase = true) -> "AC3"
            mime.contains("truehd", ignoreCase = true) -> "TrueHD"
            mime.contains("dts", ignoreCase = true) -> "DTS"
            mime.contains("flac", ignoreCase = true) -> "FLAC"
            mime.contains("opus", ignoreCase = true) -> "Opus"
            mime.contains("vorbis", ignoreCase = true) -> "Vorbis"
            mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC"
            mime.contains("mp3", ignoreCase = true) || mime == "audio/mpeg" -> "MP3"
            mime.contains("pcm", ignoreCase = true) || mime.contains("raw", ignoreCase = true) -> "PCM"
            else -> mime.substringAfterLast("/").uppercase()
        }
    }

    val channelInfo = when (format.channelCount) {
        1 -> "모노"
        2 -> "스테레오"
        6 -> "5.1ch"
        8 -> "7.1ch"
        else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
    }

    val trackLabel = format.label

    return buildString {
        append(langName ?: trackLabel ?: "오디오")
        val details = listOfNotNull(codecName, channelInfo).joinToString(", ")
        if (details.isNotEmpty()) append(" ($details)")
    }
}


fun getSafeEncodedUrl(url: String): String {
    try {
        val schemeIndex = url.indexOf("://")
        if (schemeIndex == -1) {
            return url
        }
        val scheme = url.substring(0, schemeIndex)
        val remainder = url.substring(schemeIndex + 3)

        var endOfAuthority = remainder.length
        for (i in 0 until remainder.length) {
            val c = remainder[i]
            if (c == '/' || c == '?' || c == '#') {
                endOfAuthority = i
                break
            }
        }
        val authority = remainder.substring(0, endOfAuthority)
        val rest = remainder.substring(endOfAuthority)

        val atIndex = authority.lastIndexOf('@')
        val userInfoStr: String
        val hostPort: String
        if (atIndex != -1) {
            val rawUserInfo = authority.substring(0, atIndex)
            hostPort = authority.substring(atIndex + 1)

            val colonIndex = rawUserInfo.indexOf(':')
            userInfoStr = if (colonIndex != -1) {
                val user = rawUserInfo.substring(0, colonIndex)
                val pass = rawUserInfo.substring(colonIndex + 1)
                val decUser = android.net.Uri.decode(user)
                val decPass = android.net.Uri.decode(pass)
                val encUser = android.net.Uri.encode(decUser)
                val encPass = android.net.Uri.encode(decPass)
                "$encUser:$encPass@"
            } else {
                val decUser = android.net.Uri.decode(rawUserInfo)
                val encUser = android.net.Uri.encode(decUser)
                "$encUser@"
            }
        } else {
            userInfoStr = ""
            hostPort = authority
        }

        var path = ""
        var query = ""
        var fragment = ""

        var tempRest = rest
        val hashIndex = tempRest.indexOf('#')
        if (hashIndex != -1) {
            fragment = tempRest.substring(hashIndex)
            tempRest = tempRest.substring(0, hashIndex)
        }

        val questionIndex = tempRest.indexOf('?')
        if (questionIndex != -1) {
            query = tempRest.substring(questionIndex)
            path = tempRest.substring(0, questionIndex)
        } else {
            path = tempRest
        }

        val encodedPath = if (path.isNotEmpty()) {
            val decodedPath = android.net.Uri.decode(path)
            val segments = decodedPath.split("/")
            segments.joinToString("/") { segment ->
                android.net.Uri.encode(segment, "=+")
            }
        } else {
            ""
        }

        val encodedQuery = if (query.length > 1) {
            val queryContent = query.substring(1)
            "?" + queryContent.split("&").joinToString("&") { pair ->
                val eqIndex = pair.indexOf('=')
                if (eqIndex != -1) {
                    val key = pair.substring(0, eqIndex)
                    val value = pair.substring(eqIndex + 1)
                    val decKey = android.net.Uri.decode(key)
                    val decValue = android.net.Uri.decode(value)
                    "${android.net.Uri.encode(decKey)}=${android.net.Uri.encode(decValue)}"
                } else {
                    val decPair = android.net.Uri.decode(pair)
                    android.net.Uri.encode(decPair)
                }
            }
        } else {
            query
        }

        val encodedFragment = if (fragment.length > 1) {
            val fragContent = fragment.substring(1)
            "#" + android.net.Uri.encode(android.net.Uri.decode(fragContent))
        } else {
            fragment
        }

        return "$scheme://$userInfoStr$hostPort$encodedPath$encodedQuery$encodedFragment"
    } catch (e: Exception) {
        return url
    }
}

fun looksLikeValidKorean(text: String): Boolean {
    val koreanChars = text.filter { it in '\uAC00'..'\uD7A3' }
    if (koreanChars.isEmpty()) {
        return false
    }
    
    val commonKoreanSyllables = setOf(
        '은', '는', '이', '가', '을', '를', '다', '하', '에', '의', '한', 
        '기', '고', '있', '없', '것', '지', '되', '어', '도', '면', '게', 
        '해', '스', '러', '움', '적', '성', '식', '제', '과', '와', '로', '으'
    )
    
    val matchCount = koreanChars.count { it in commonKoreanSyllables }
    val ratio = matchCount.toFloat() / koreanChars.length
    
    android.util.Log.d("SubtitleSearch", "looksLikeValidKorean: koreanCount=${koreanChars.length}, matchCount=$matchCount, ratio=$ratio")
    return if (koreanChars.length <= 15) {
        true
    } else {
        ratio >= 0.05f
    }
}

suspend fun downloadAndProcessSubtitle(context: android.content.Context, subtitleUrl: String, ftpEncoding: String = "AUTO", httpHeaders: Map<String, String>? = null, providedExtension: String? = null): Pair<String?, String?> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    try {
        // Clean up old cached_sub files (older than 24 hours) to prevent storage bloat
        context.cacheDir.listFiles()?.forEach {
            if (it.isFile && it.name.startsWith("cached_sub_") && System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000) {
                it.delete()
            }
        }

        val bytes = if (subtitleUrl.startsWith("smb://")) {
            val encodedUrl = getSafeEncodedUrl(subtitleUrl)
            val uri = android.net.Uri.parse(encodedUrl)
            val userInfo = uri.userInfo
            val userName = android.net.Uri.decode(userInfo?.substringBefore(":") ?: "")
            val password = android.net.Uri.decode(userInfo?.substringAfter(":") ?: "")
            
            try {
                val ctx = SmbManager.buildContext(userName, password)
                val cleanUrl = encodedUrl.replaceFirst(Regex("(?<=smb://).*?@"), "")
                val file = SmbManager.createSafeSmbFile(cleanUrl, ctx)
                val stream = file.inputStream
                val b = stream.readBytesWithLimit()
                stream.close()
                b
            } catch (e: Exception) {
                android.util.Log.e("SubtitleSearch", "SMB subtitle read failed: ${e.message}", e)
                null
            }
        } else if (subtitleUrl.startsWith("http")) {
            val encodedUrl = getSafeEncodedUrl(subtitleUrl)
            val uri = android.net.Uri.parse(encodedUrl)
            val creds = HttpBasicDigestAuthenticator.parseCredentialsFromUri(uri)
            val encodedUserInfo = uri.encodedUserInfo
            val urlStr = if (!encodedUserInfo.isNullOrBlank()) encodedUrl.replaceFirst("://$encodedUserInfo@", "://") else encodedUrl

            val clientBuilder = okhttp3.OkHttpClient.Builder()
                .ignoreSslErrors()
                .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            if (creds != null && httpHeaders?.keys?.none { it.equals("Authorization", ignoreCase = true) } != false) {
                clientBuilder.authenticator(HttpBasicDigestAuthenticator(creds.first, creds.second))
            }
            val requestBuilder = okhttp3.Request.Builder().url(urlStr).get()
            httpHeaders?.forEach { (k, v) ->
                requestBuilder.header(k, v)
            }
            clientBuilder.build().newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null to null
                response.body?.byteStream()?.readBytesWithLimit()
            }
        } else if (subtitleUrl.startsWith("sftp://")) {
            val uri = android.net.Uri.parse(subtitleUrl)
            val userInfo = uri.userInfo
            val username = userInfo?.substringBefore(":") ?: ""
            val password = userInfo?.substringAfter(":", "") ?: ""
            val host = uri.host ?: ""
            val port = if (uri.port > 0) uri.port else 22
            val remotePath = android.net.Uri.decode(uri.path ?: "")
            
            SftpManager.getFileBytes(host, port, username, password, remotePath).getOrNull()
        } else if (subtitleUrl.startsWith("ftp://")) {
            val uri = android.net.Uri.parse(subtitleUrl)
            val userInfo = uri.userInfo
            val username = userInfo?.substringBefore(":") ?: ""
            val password = userInfo?.substringAfter(":", "") ?: ""
            val host = uri.host ?: ""
            val port = if (uri.port > 0) uri.port else 21
            val remotePath = android.net.Uri.decode(uri.path ?: "")
            
            FtpManager.getFileBytes(host, port, username, password, remotePath, ftpEncoding).getOrNull()
        } else {
            val rawPath = subtitleUrl.replace("file://", "")
            val decodedPath = try { android.net.Uri.decode(rawPath) } catch (_: Exception) { rawPath }
            val file = java.io.File(decodedPath)
            if (file.exists()) {
                if (file.length() > 10 * 1024 * 1024) throw Exception("Local file exceeds subtitle size limit (10MB).")
                file.readBytes()
            } else {
                val fallbackFile = java.io.File(rawPath)
                if (fallbackFile.exists()) {
                    if (fallbackFile.length() > 10 * 1024 * 1024) throw Exception("Local file exceeds subtitle size limit (10MB).")
                    fallbackFile.readBytes()
                } else {
                    android.util.Log.e("SubtitleSearch", "Local subtitle file not found at: $decodedPath (raw: $rawPath)")
                    null
                }
            }
        }
        
        if (bytes == null || bytes.isEmpty()) {
            android.util.Log.e("SubtitleSearch", "Downloaded bytes is null or empty.")
            return@withContext null to null
        }
        android.util.Log.d("SubtitleSearch", "Downloaded bytes size: ${bytes.size}")
        
        val sniffEnd = Math.min(bytes.size, 4096)
        val sniffText = String(bytes.copyOfRange(0, sniffEnd), kotlin.text.Charsets.UTF_8).lowercase()
        val isLikelySubtitle = sniffText.contains("<sami") || sniffText.contains("-->") || sniffText.contains("[script info]") || sniffText.contains("dialogue:") || sniffText.contains("webvtt")
        android.util.Log.d("SubtitleSearch", "Sniff test: isLikelySubtitle=$isLikelySubtitle, sniffTextLength=${sniffText.length}")
        if (!isLikelySubtitle && bytes.size > 1024 * 1024) {
            android.util.Log.e("SubtitleSearch", "Not likely a subtitle and size exceeds 1MB. Aborting.")
            return@withContext null to null
        }
        
        var text = ""
        val b0 = if (bytes.isNotEmpty()) bytes[0].toInt() and 0xFF else 0
        val b1 = if (bytes.size > 1) bytes[1].toInt() and 0xFF else 0
        val ext = (providedExtension ?: subtitleUrl.substringAfterLast('.')).lowercase()
        android.util.Log.d("SubtitleSearch", "BOM check: b0=0x${Integer.toHexString(b0)}, b1=0x${Integer.toHexString(b1)}, ext=$ext")
        
        if (b0 == 0xFF && b1 == 0xFE) {
            text = String(bytes, kotlin.text.Charsets.UTF_16LE)
        } else if (b0 == 0xFE && b1 == 0xFF) {
            text = String(bytes, kotlin.text.Charsets.UTF_16BE)
        } else if (b0 == 0x3C && b1 == 0x00) {
            text = String(bytes, kotlin.text.Charsets.UTF_16LE)
        } else if (b0 == 0x00 && b1 == 0x3C) {
            text = String(bytes, kotlin.text.Charsets.UTF_16BE)
        } else {
            android.util.Log.d("SubtitleSearch", "Encoding trying UTF-8 first")
            val utf8Text = String(bytes, kotlin.text.Charsets.UTF_8)
            val hasGarbled = utf8Text.contains("\uFFFD")
            val isSmiMissingSami = !utf8Text.contains("<sami", true) && ext == "smi"
            
            // 만약 UTF-8 디코딩 결과에 한글이 존재하지만 유효한 한국어로 보이지 않는다면 깨진 것으로 간주
            val hasKorean = utf8Text.any { it in '\uAC00'..'\uD7A3' }
            val isKoreanValid = if (hasKorean) looksLikeValidKorean(utf8Text) else true
            
            if (hasGarbled || isSmiMissingSami || !isKoreanValid) {
                android.util.Log.d(
                    "SubtitleSearch", 
                    "UTF-8 decode failure (garbled=$hasGarbled, missingSami=$isSmiMissingSami, validKorean=$isKoreanValid). Fallback to EUC-KR."
                )
                text = String(bytes, java.nio.charset.Charset.forName("EUC-KR"))
            } else {
                android.util.Log.d("SubtitleSearch", "Encoding auto-detected as UTF-8")
                text = utf8Text
            }
        }
        
        android.util.Log.d("SubtitleSearch", "Decoded text snippet: ${text.take(300).replace("\n", " ")}")
        
        text = text.replace(Regex("charset=euc-kr", RegexOption.IGNORE_CASE), "charset=utf-8")
        text = text.replace(Regex("charset=\"euc-kr\"", RegexOption.IGNORE_CASE), "charset=\"utf-8\"")
        text = text.replace(Regex("charset=cp949", RegexOption.IGNORE_CASE), "charset=utf-8")
        
        val lowerText = text.lowercase()
        val isSmi = lowerText.contains("<sami")
        val isSrt = lowerText.contains("-->")
        val isAss = lowerText.contains("[script info]") || lowerText.contains("dialogue:") || ext == "ass"
        android.util.Log.d("SubtitleSearch", "Format check: isSmi=$isSmi, isSrt=$isSrt, isAss=$isAss")
        
        val uniqueSuffix = System.currentTimeMillis()
        if ((ext == "smi" && isSmi) || isSmi) {
            android.util.Log.d("SubtitleSearch", "Converting SMI to SRT...")
            val srtText = convertSmiToSrt(text)
            android.util.Log.d("SubtitleSearch", "Converted SRT snippet: ${srtText.take(300).replace("\n", " ")}")
            val cacheFile = java.io.File(context.cacheDir, "cached_sub_${uniqueSuffix}.srt")
            cacheFile.writeText(srtText, kotlin.text.Charsets.UTF_8)
            android.util.Log.d("SubtitleSearch", "Saved converted SRT to ${cacheFile.absolutePath}")
            return@withContext "file://" + cacheFile.absolutePath to "srt"
        } else if ((ext == "srt" && isSrt) || isSrt) {
            val cacheFile = java.io.File(context.cacheDir, "cached_sub_${uniqueSuffix}.srt")
            cacheFile.writeText(text, kotlin.text.Charsets.UTF_8)
            return@withContext "file://" + cacheFile.absolutePath to "srt"
        } else if (isAss) {
            val cacheFile = java.io.File(context.cacheDir, "cached_sub_${uniqueSuffix}.ass")
            cacheFile.writeText(text, kotlin.text.Charsets.UTF_8)
            return@withContext "file://" + cacheFile.absolutePath to "ass"
        } else {
            val cacheFile = java.io.File(context.cacheDir, "cached_sub_${uniqueSuffix}." + ext)
            cacheFile.writeBytes(bytes)
            return@withContext "file://" + cacheFile.absolutePath to ext
        }
    } catch (e: Exception) {
        android.util.Log.e("SubtitleSearch", "Process failed", e)
        null to null
    }
}

fun convertSmiToSrt(smiText: String): String {
    val srt = StringBuilder()
    var counter = 1
    
    // 단순히 스타일 시트에 .KRCC 정의만 있는 것이 아니라, 실제 본문 내용 중에 <P Class=KRCC> 태그가 존재할 때만 한국어 필터 활성화
    val hasKrcc = smiText.contains(Regex("(?i)<P[^>]*Class\\s*=\\s*[\"']?KRCC[\"']?[^>]*>"))
    android.util.Log.d("SubtitleSearch", "convertSmiToSrt: hasKrcc=$hasKrcc")
    
    val parts = smiText.split(Regex("(?i)<SYNC"))
    android.util.Log.d("SubtitleSearch", "convertSmiToSrt: Total SYNC parts: ${parts.size}")
    
    var currentStart = -1L
    var currentText = ""
    var skippedPartsCount = 0
    var blankTextCount = 0
    
    for (i in 1 until parts.size) {
        val part = parts[i]
        val startMatch = Regex("(?i)\\s*Start\\s*=\\s*[\"']?([0-9]+)[\"']?").find(part)
        
        if (startMatch != null) {
            val timeMs = startMatch.groupValues[1].toLong()
            
            val textStart = part.indexOf('>')
            var rawText = if (textStart != -1) part.substring(textStart + 1) else ""
            
            // 멀티 클래스 SMI: KRCC 클래스의 텍스트만 추출 (성능 최적화 버전 - Catastrophic Backtracking 방지)
            if (hasKrcc) {
                val pParts = rawText.split(Regex("(?i)<P\\b"))
                var krccText = ""
                for (pPart in pParts) {
                    val match = Regex("(?i)^[^>]*Class\\s*=\\s*[\"']?KRCC[\"']?[^>]*>(.*)", RegexOption.DOT_MATCHES_ALL).find(pPart)
                    if (match != null) {
                        krccText += (if (krccText.isEmpty()) "" else "\n") + match.groupValues[1]
                    }
                }
                rawText = if (krccText.isNotEmpty()) {
                    krccText
                } else {
                    if (rawText.contains("Class=", ignoreCase = true) || rawText.contains("Class\\s*=", ignoreCase = true)) {
                        ""
                    } else {
                        rawText
                    }
                }
            }
            
            var cleanText = rawText.replace(Regex("(?i)<br[^>]*>"), "\n")
            cleanText = cleanText.replace(Regex("<[^>]+>"), "")
            // HTML 엔티티 처리 (다양한 공백 변형 포함)
            cleanText = cleanText.replace("&nbsp;", " ")
            cleanText = cleanText.replace("&#160;", " ")
            cleanText = cleanText.replace("\u00A0", " ")  // non-breaking space
            cleanText = cleanText.replace("&amp;", "&")
            cleanText = cleanText.replace("&lt;", "<")
            cleanText = cleanText.replace("&gt;", ">")
            cleanText = cleanText.replace("&quot;", "\"")
            cleanText = cleanText.replace("\r\n", "\n").replace(Regex("\n{2,}"), "\n")
            cleanText = cleanText.trim()
            
            if (cleanText.isBlank()) {
                blankTextCount++
            }
            
            if (currentStart != -1L && currentText.isNotBlank()) {
                srt.append(counter++).append("\n")
                srt.append(formatSrtTime(currentStart)).append(" --> ").append(formatSrtTime(timeMs)).append("\n")
                srt.append(currentText).append("\n\n")
            }
            
            currentStart = timeMs
            currentText = cleanText
        } else {
            skippedPartsCount++
        }
    }
    
    if (currentStart != -1L && currentText.isNotBlank()) {
        srt.append(counter++).append("\n")
        srt.append(formatSrtTime(currentStart)).append(" --> ").append(formatSrtTime(currentStart + 5000)).append("\n")
        srt.append(currentText).append("\n\n")
    }
    
    android.util.Log.d("SubtitleSearch", "convertSmiToSrt completed. Generated $counter SRT entries. Skipped parts (no start): $skippedPartsCount, Blank texts: $blankTextCount")
    return srt.toString()
}

/** Converts ASS/SSA dialogue events to the SRT format supported by most DLNA TVs. */
fun convertAssToSrt(assText: String): String {
    val defaultEventFormat = listOf(
        "layer", "start", "end", "style", "name",
        "marginl", "marginr", "marginv", "effect", "text"
    )
    var eventFormat = defaultEventFormat
    val cues = mutableListOf<SubtitleCue>()

    fun parseAssTime(value: String): Long? {
        val match = Regex("""^(\d+):(\d{2}):(\d{2})[.](\d{1,3})$""").matchEntire(value.trim()) ?: return null
        val hours = match.groupValues[1].toLongOrNull() ?: return null
        val minutes = match.groupValues[2].toLongOrNull() ?: return null
        val seconds = match.groupValues[3].toLongOrNull() ?: return null
        val fraction = match.groupValues[4]
        val millis = when (fraction.length) {
            1 -> fraction.toLongOrNull()?.times(100L)
            2 -> fraction.toLongOrNull()?.times(10L)
            else -> fraction.take(3).toLongOrNull()
        } ?: return null
        return ((hours * 60L + minutes) * 60L + seconds) * 1000L + millis
    }

    assText.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.startsWith("Format:", ignoreCase = true)) {
            val fields = line.substringAfter(':').split(',').map { it.trim().lowercase() }
            if (fields.any { it == "start" } && fields.any { it == "end" } && fields.any { it == "text" }) {
                eventFormat = fields
            }
            return@forEach
        }
        if (!line.startsWith("Dialogue:", ignoreCase = true)) return@forEach

        // Keep commas in the final Text field while still honoring a custom [Events] Format line.
        val fields = line.substringAfter(':').split(',', limit = eventFormat.size)
        if (fields.size < eventFormat.size) return@forEach
        val startIndex = eventFormat.indexOf("start")
        val endIndex = eventFormat.indexOf("end")
        val textIndex = eventFormat.indexOf("text")
        if (startIndex < 0 || endIndex < 0 || textIndex < 0) return@forEach

        val startMs = parseAssTime(fields[startIndex]) ?: return@forEach
        val endMs = parseAssTime(fields[endIndex]) ?: return@forEach
        val subtitleText = fields[textIndex]
            // Android's ICU regex engine rejects an unescaped closing brace, unlike some JVMs.
            .replace(Regex("""\{[^}]*\}"""), "")
            .replace(Regex("\\\\[Nn]"), "\n")
            .replace(Regex("\\\\h"), " ")
            .trim()
        if (subtitleText.isNotEmpty() && endMs > startMs) {
            cues += SubtitleCue(startMs, endMs, subtitleText)
        }
    }

    return cues.mapIndexed { index, cue ->
        "${index + 1}\n${formatSrtTime(cue.startTimeMs)} --> ${formatSrtTime(cue.endTimeMs)}\n${cue.text}"
    }.joinToString("\n\n", postfix = if (cues.isEmpty()) "" else "\n\n")
}

fun formatSrtTime(ms: Long): String {
    val h = ms / 3600000
    val m = (ms % 3600000) / 60000
    val s = (ms % 60000) / 1000
    val msRem = ms % 1000
    return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", h, m, s, msRem)
}

fun formatCompactPipTime(ms: Long, totalMs: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val totalDurationSeconds = (totalMs / 1000L).coerceAtLeast(0L)
    val s = totalSeconds % 60
    val m = (totalSeconds / 60) % 60
    val h = totalSeconds / 3600
    val totalH = totalDurationSeconds / 3600
    return if (totalH > 0 || h > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }
}

/** The sync controls intentionally use reversed +/- behavior: plus advances, minus delays. */
fun subtitleOffsetAfterSyncButton(offsetMs: Long, isPlusButton: Boolean): Long {
    val delta = if (isPlusButton) -500L else 500L
    return (offsetMs + delta).coerceIn(-30000L, 30000L)
}

/** External subtitle sync must not react to transient embedded-track list changes. */
fun shouldUseNativeEmbeddedSubtitleForSync(
    subtitleUrl: String?,
    selectedEmbeddedSubtitle: Boolean
): Boolean = subtitleUrl == null && selectedEmbeddedSubtitle

/**
 * SRT 자막의 모든 타임스탬프에 오프셋을 적용합니다.
 * @param srtText 원본 SRT 텍스트
 * @param offsetMs 오프셋(ms). 양수=자막 늦게, 음수=자막 빨리
 */
fun adjustSrtTimestamps(srtText: String, offsetMs: Long): String {
    if (offsetMs == 0L) return srtText
    val timePattern = Regex("(\\d{1,2}):(\\d{2}):(\\d{2})[,\\.](\\d{3})")
    return timePattern.replace(srtText) { match ->
        val h = match.groupValues[1].toLong()
        val m = match.groupValues[2].toLong()
        val s = match.groupValues[3].toLong()
        val ms = match.groupValues[4].toLong()
        val totalMs = (h * 3600000 + m * 60000 + s * 1000 + ms + offsetMs).coerceAtLeast(0L)
        formatSrtTime(totalMs)
    }
}

fun adjustAssTimestamps(assText: String, offsetMs: Long): String {
    if (offsetMs == 0L) return assText
    val timePattern = Regex("(\\d{1,2}):(\\d{2}):(\\d{2})[\\.,](\\d{2})")
    return timePattern.replace(assText) { match ->
        val h = match.groupValues[1].toLong()
        val m = match.groupValues[2].toLong()
        val s = match.groupValues[3].toLong()
        val cs = match.groupValues[4].toLong()
        val totalMs = (h * 3600000 + m * 60000 + s * 1000 + cs * 10 + offsetMs).coerceAtLeast(0L)
        formatAssTime(totalMs)
    }
}

fun formatAssTime(ms: Long): String {
    val h = ms / 3600000
    val m = (ms % 3600000) / 60000
    val s = (ms % 60000) / 1000
    val cs = (ms % 1000) / 10
    return String.format(java.util.Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
}

fun adjustVttTimestamps(vttText: String, offsetMs: Long): String {
    if (offsetMs == 0L) return vttText
    val timePattern = Regex("(?:(\\d{1,2}):)?(\\d{2}):(\\d{2})[\\.,](\\d{3})")
    return timePattern.replace(vttText) { match ->
        val hStr = match.groupValues[1]
        val h = if (hStr.isNotEmpty()) hStr.toLong() else 0L
        val m = match.groupValues[2].toLong()
        val s = match.groupValues[3].toLong()
        val ms = match.groupValues[4].toLong()
        val totalMs = (h * 3600000 + m * 60000 + s * 1000 + ms + offsetMs).coerceAtLeast(0L)
        formatVttTime(totalMs)
    }
}

fun formatVttTime(ms: Long): String {
    val h = ms / 3600000
    val m = (ms % 3600000) / 60000
    val s = (ms % 60000) / 1000
    val msRem = ms % 1000
    return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", h, m, s, msRem)
}

fun java.io.InputStream.readBytesWithLimit(limit: Int = 10 * 1024 * 1024): ByteArray {
    val out = java.io.ByteArrayOutputStream(Math.max(8192, this.available().coerceAtMost(limit)))
    val buffer = ByteArray(8192)
    var bytesRead: Int
    var totalBytes = 0
    while (this.read(buffer).also { bytesRead = it } != -1) {
        totalBytes += bytesRead
        if (totalBytes > limit) {
            throw java.io.IOException("File exceeds subtitle size limit (${limit / (1024 * 1024)}MB).")
        }
        out.write(buffer, 0, bytesRead)
    }
    return out.toByteArray()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LocalBrowserScreen(
    padding: PaddingValues,
    isTvMode: Boolean = false,
    initialSelectedIndex: Int = 0,
    sortOrder: SortOrder,
    onSortOrderChange: (SortOrder) -> Unit,
    viewMode: LocalViewMode,
    onViewModeChange: (LocalViewMode) -> Unit,
    selectedFolder: String?,
    onSelectedFolderChange: (String?) -> Unit,
    onBackClick: () -> Unit,
    onItemClick: (LocalVideoItem, Int, List<LocalVideoItem>) -> Unit
) {
    var videos by remember { mutableStateOf<List<LocalVideoItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    
    var selectedVideoForAction by remember { mutableStateOf<LocalVideoItem?>(null) }
    var showActionDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var refreshTrigger by remember { mutableStateOf(0) }
    
    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            pendingAction?.invoke()
            pendingAction = null
        } else {
            Toast.makeText(context, "작업 권한이 거부되었습니다.", Toast.LENGTH_SHORT).show()
            pendingAction = null
        }
    }
    
    val coroutineScope = rememberCoroutineScope()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    val showListPlayHistory = SettingsStore.getShowListPlayHistory(context)
    val showListFileInfo = SettingsStore.getShowListFileInfo(context)

    // 폴더 목록 추출 (videos가 바뀔 때마다 계산)
    val folders = remember(videos, searchQuery) {
        val baseFolders = videos.mapNotNull { it.path?.substringBeforeLast("/") }
            .distinct()
            .map { fullPath -> 
                val name = fullPath.substringAfterLast("/")
                name to fullPath
            }
        
        if (searchQuery.isNotEmpty()) {
            baseFolders.filter { it.first.contains(searchQuery, ignoreCase = true) }
                .sortedBy { it.first.lowercase() }
        } else {
            baseFolders.sortedBy { it.first.lowercase() }
        }
    }

    // 현재 뷰모드와 선택된 폴더에 따라 보여줄 목록 필터링
    val displayVideos = remember(videos, viewMode, selectedFolder, searchQuery) {
        val base = if (viewMode == LocalViewMode.FOLDERS && selectedFolder != null) {
            videos.filter { it.path?.startsWith(selectedFolder) == true }
        } else {
            videos
        }
        if (searchQuery.isNotEmpty()) {
            base.filter { it.title.contains(searchQuery, ignoreCase = true) }
        } else {
            base
        }
    }

    LaunchedEffect(viewMode, selectedFolder) {
        searchQuery = ""
        isSearchActive = false
    }

    LaunchedEffect(displayVideos, isLoading) {
        if (!isLoading && displayVideos.isNotEmpty()) {
            if (initialSelectedIndex in displayVideos.indices) {
                listState.scrollToItem(initialSelectedIndex)
            }
        }
    }

    LaunchedEffect(sortOrder, refreshTrigger) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                isLoading = true
                val videoList = mutableListOf<LocalVideoItem>()
                
                val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL)
                } else {
                    android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }

                val projection = arrayOf(
                    android.provider.MediaStore.Video.Media._ID,
                    android.provider.MediaStore.Video.Media.DISPLAY_NAME,
                    android.provider.MediaStore.Video.Media.DURATION,
                    android.provider.MediaStore.Video.Media.SIZE,
                    android.provider.MediaStore.Video.Media.DATA,
                    android.provider.MediaStore.Video.Media.DATE_ADDED
                )

                val mediaStoreSortOrder = when (sortOrder) {
                    SortOrder.NAME_ASC -> "${android.provider.MediaStore.Video.Media.DISPLAY_NAME} ASC"
                    SortOrder.NAME_DESC -> "${android.provider.MediaStore.Video.Media.DISPLAY_NAME} DESC"
                    SortOrder.DATE_DESC -> "${android.provider.MediaStore.Video.Media.DATE_ADDED} DESC"
                    SortOrder.DATE_ASC -> "${android.provider.MediaStore.Video.Media.DATE_ADDED} ASC"
                    SortOrder.PLAYED_DESC -> "${android.provider.MediaStore.Video.Media.DATE_ADDED} DESC"
                }

                context.contentResolver.query(
                    collection,
                    projection,
                    null,
                    null,
                    mediaStoreSortOrder
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                    val durationColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DURATION)
                    val sizeColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.SIZE)
                    val dataColumn = cursor.getColumnIndex(android.provider.MediaStore.Video.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val name = cursor.getString(nameColumn) ?: "Unknown"
                        val duration = cursor.getLong(durationColumn)
                        val size = cursor.getLong(sizeColumn)
                        val path = if (dataColumn != -1) cursor.getString(dataColumn) else null
                        
                        val contentUri = android.content.ContentUris.withAppendedId(collection, id)
                        
                        videoList.add(LocalVideoItem(id, contentUri, name, duration, size, path))
                    }
                }
                
                if (sortOrder == SortOrder.PLAYED_DESC) {
                    videoList.sortByDescending { PlayHistoryStore.getLastPlayed(context, it.uri.toString()) }
                }
                
                videos = videoList
            } catch (e: Exception) {
                errorMessage = e.message
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(padding)
    ) {
        TopAppBar(
            title = { 
                if (isSearchActive) {
                    androidx.compose.material3.TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("이름 검색...", style = MaterialTheme.typography.bodyMedium) },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        singleLine = true,
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                } else {
                    Column {
                        Text(
                            text = if (viewMode == LocalViewMode.ALL_VIDEOS) "로컬 동영상 (전체)" 
                                   else if (selectedFolder == null) "로컬 동영상 (폴더별)"
                                   else "폴더: ${selectedFolder?.substringAfterLast("/")}",
                            color = MaterialTheme.colorScheme.onBackground,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = sortOrder.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
            },
            actions = {
                if (isSearchActive) {
                    IconButton(onClick = { 
                        searchQuery = ""
                        isSearchActive = false 
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "닫기", tint = MaterialTheme.colorScheme.onBackground)
                    }
                } else {
                    IconButton(onClick = { isSearchActive = true }) {
                        Icon(Icons.Default.Search, contentDescription = "검색", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }

                // 뷰 모드 전환 버튼
                IconButton(onClick = {
                    onViewModeChange(
                        if (viewMode == LocalViewMode.ALL_VIDEOS) LocalViewMode.FOLDERS 
                        else LocalViewMode.ALL_VIDEOS
                    )
                    onSelectedFolderChange(null)
                }) {
                    Icon(
                        imageVector = if (viewMode == LocalViewMode.ALL_VIDEOS) Icons.Default.Folder else Icons.Default.List,
                        contentDescription = "Toggle View Mode",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                // 정렬 메뉴
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortOrder.values().forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.displayName) },
                                onClick = {
                                    onSortOrderChange(order)
                                    SettingsStore.saveSortOrder(context, order)
                                    sortMenuExpanded = false
                                },
                                leadingIcon = {
                                    if (sortOrder == order) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }
                }
                
                ExitAppButton()
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
        
        val firstItemFocusRequester = remember { FocusRequester() }

        // Removed initial requestFocus as it's handled in LazyColumn items

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (errorMessage != null) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text("에러: $errorMessage", color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = {
                        val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        val uri = android.net.Uri.fromParts("package", context.packageName, null)
                        intent.data = uri
                        context.startActivity(intent)
                    }) {
                        Text("앱 설정으로 이동하여 미디어 권한을 확인하세요")
                    }
                }
            }
        } else if (videos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("기기에 동영상이 없거나 접근 권한이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (viewMode == LocalViewMode.FOLDERS && selectedFolder == null) {
                    items(folders) { (name, fullPath) ->
                        var isFocused by remember { mutableStateOf(false) }
                        val itemFocusRequester = remember { FocusRequester() }
                        val PrimaryColor = MaterialTheme.colorScheme.primary

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(itemFocusRequester)
                                .onFocusChanged { isFocused = it.isFocused }
                                .focusable()
                                .onKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                        onSelectedFolderChange(fullPath)
                                        true
                                    } else false
                                }
                                .clickable { onSelectedFolderChange(fullPath) }
                                .border(
                                    width = if (isTvMode && isFocused) 3.dp else 0.dp,
                                    color = if (isTvMode && isFocused) PrimaryColor else Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                ),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f), shape = androidx.compose.foundation.shape.CircleShape),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name, 
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    val count = videos.count { it.path?.startsWith(fullPath) == true }
                                    Text(
                                        text = "동영상 ${count}개", 
                                        style = MaterialTheme.typography.bodySmall, 
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                // ★ 즐겨찾기 토글 아이콘
                                var isFolderFav by remember(fullPath) {
                                    mutableStateOf(FavoriteStore.isFavoritePath(context, fullPath))
                                }
                                IconButton(
                                    onClick = {
                                        val favItem = FavoriteItem(
                                            id = java.util.UUID.randomUUID().toString(),
                                            title = name,
                                            videoUrl = "",
                                            isDirectory = true,
                                            sourceType = "LOCAL",
                                            sourcePath = fullPath,
                                            addedAt = System.currentTimeMillis()
                                        )
                                        isFolderFav = FavoriteStore.toggle(context, favItem)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFolderFav) Icons.Filled.Star else Icons.Default.StarBorder,
                                        contentDescription = "즐겨찾기",
                                        tint = if (isFolderFav) Color(0xFFFFD700) else Color.Gray.copy(alpha = 0.5f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    itemsIndexed(displayVideos, key = { _, video -> video.id }) { index, video ->
                        var isFocused by remember { mutableStateOf(false) }
                        val itemFocusRequester = remember { FocusRequester() }
                        val PrimaryColor = MaterialTheme.colorScheme.primary

                        if (!isLoading && index == initialSelectedIndex) {
                            LaunchedEffect(Unit) {
                                try { itemFocusRequester.requestFocus() } catch(e:Exception){}
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(itemFocusRequester)
                                .onFocusChanged { isFocused = it.isFocused }
                                .focusable()
                                .onKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                        onItemClick(video, index, displayVideos)
                                        true
                                    } else false
                                }
                                .combinedClickable(
                                    onClick = { onItemClick(video, index, displayVideos) },
                                    onLongClick = {
                                        selectedVideoForAction = video
                                        renameInputText = video.title
                                        showActionDialog = true
                                    }
                                )
                                .border(
                                    width = if (isTvMode && isFocused) 3.dp else 0.dp,
                                    color = if (isTvMode && isFocused) PrimaryColor else Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                ),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape = androidx.compose.foundation.shape.CircleShape),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val isPlayed = PlayHistoryStore.getLastPlayed(context, video.uri.toString()) > 0L
                                    Text(
                                        text = video.title, 
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isPlayed) Color(0xFFA78BFA) else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    val sizeMb = video.size / (1024.0 * 1024.0)
                                    val durationText = formatSrtTime(video.duration).substringBefore(",") // Basic formatting
                                    if (showListFileInfo) {
                                        Text(
                                            text = String.format(java.util.Locale.US, "%.1f MB • %s", sizeMb, durationText), 
                                            style = MaterialTheme.typography.bodySmall, 
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                // 저장된 재생 위치 표시 (시간 + 프로그레스 바)
                                val savedPos = PlaybackPositionStore.getPosition(context, video.uri.toString())
                                if (savedPos > 0L && showListPlayHistory) {
                                    val savedDur = PlaybackPositionStore.getDuration(context, video.uri.toString())
                                    val effectiveDur = if (savedDur > 0L) savedDur else if (video.duration > 0) video.duration else 0L
                                    Column(
                                        horizontalAlignment = androidx.compose.ui.Alignment.End,
                                        modifier = Modifier.padding(start = 12.dp).width(72.dp)
                                    ) {
                                        Text(
                                            text = "▶ " + PlaybackPositionStore.formatPosition(savedPos),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                        )
                                        if (effectiveDur > 0L) {
                                            Spacer(Modifier.height(3.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceVariant,
                                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
                                                    )
                                            ) {
                                                val progress = (savedPos.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(progress)
                                                        .fillMaxHeight()
                                                        .background(
                                                            MaterialTheme.colorScheme.primary,
                                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                                // ★ 즐겨찾기 토글 아이콘
                                val favVideoUrl = video.uri.toString()
                                var isFav by remember(favVideoUrl) {
                                    mutableStateOf(FavoriteStore.isFavorite(context, favVideoUrl))
                                }
                                IconButton(
                                    onClick = {
                                        val favItem = FavoriteItem(
                                            id = java.util.UUID.randomUUID().toString(),
                                            title = video.title,
                                            videoUrl = favVideoUrl,
                                            isDirectory = false,
                                            sourceType = "LOCAL",
                                            sourcePath = video.path ?: "",
                                            addedAt = System.currentTimeMillis()
                                        )
                                        isFav = FavoriteStore.toggle(context, favItem)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Filled.Star else Icons.Default.StarBorder,
                                        contentDescription = "즐겨찾기",
                                        tint = if (isFav) Color(0xFFFFD700) else Color.Gray.copy(alpha = 0.5f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun getMimeTypeFromExtension(ext: String): String {
        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
            ?: "video/*"
    }

    fun renameFile(video: LocalVideoItem, newName: String) {
        val action: () -> Unit = {
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val newFileName = newName
                    val ext = newFileName.substringAfterLast(".", "")
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, newFileName)
                        if (ext.isNotEmpty()) {
                            put(android.provider.MediaStore.Video.Media.MIME_TYPE, getMimeTypeFromExtension(ext))
                        }
                    }
                    val rowsUpdated = context.contentResolver.update(video.uri, values, null, null)
                    if (rowsUpdated > 0) {
                        val oldPath = video.path
                        if (oldPath != null) {
                            val oldFile = java.io.File(oldPath)
                            val parent = oldFile.parentFile
                            val newFile = if (parent != null) java.io.File(parent, newFileName) else null
                            if (newFile != null) {
                                MediaScannerConnection.scanFile(
                                    context,
                                    arrayOf(oldFile.absolutePath, newFile.absolutePath),
                                    null
                                ) { _, _ -> }
                            }
                        }
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(context, "이름이 변경되었습니다.", Toast.LENGTH_SHORT).show()
                            refreshTrigger++
                        }
                    } else {
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(context, "이름 변경에 실패했습니다.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (securityException: SecurityException) {
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                        val recoverableSecurityException = securityException as? android.app.RecoverableSecurityException
                        if (recoverableSecurityException != null) {
                            pendingAction = { renameFile(video, newName); Unit }
                            val intentSender = recoverableSecurityException.getUserAction().getActionIntent().getIntentSender()
                            val intentSenderRequest = IntentSenderRequest.Builder(intentSender).build()
                            writePermissionLauncher.launch(intentSenderRequest)
                        } else {
                            Toast.makeText(context, "권한이 없습니다: ${securityException.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                        Toast.makeText(context, "오류가 발생했습니다: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            try {
                val pendingIntent = android.provider.MediaStore.createWriteRequest(context.contentResolver, listOf(video.uri))
                pendingAction = action
                val intentSenderRequest = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                writePermissionLauncher.launch(intentSenderRequest)
            } catch (e: Exception) {
                action()
            }
        } else {
            action()
        }
    }

    fun deleteFile(video: LocalVideoItem) {
        val action: () -> Unit = {
            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val rowsDeleted = context.contentResolver.delete(video.uri, null, null)
                    if (rowsDeleted > 0) {
                        video.path?.let {
                            MediaScannerConnection.scanFile(context, arrayOf(it), null) { _, _ -> }
                        }
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(context, "파일이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                            refreshTrigger++
                        }
                    } else {
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(context, "파일 삭제에 실패했습니다.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (securityException: SecurityException) {
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                        val recoverableSecurityException = securityException as? android.app.RecoverableSecurityException
                        if (recoverableSecurityException != null) {
                            pendingAction = { deleteFile(video); Unit }
                            val intentSender = recoverableSecurityException.getUserAction().getActionIntent().getIntentSender()
                            val intentSenderRequest = IntentSenderRequest.Builder(intentSender).build()
                            writePermissionLauncher.launch(intentSenderRequest)
                        } else {
                            Toast.makeText(context, "권한이 없습니다: ${securityException.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                        Toast.makeText(context, "오류가 발생했습니다: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            try {
                val pendingIntent = android.provider.MediaStore.createDeleteRequest(context.contentResolver, listOf(video.uri))
                pendingAction = {
                    video.path?.let {
                        MediaScannerConnection.scanFile(context, arrayOf(it), null) { _, _ -> }
                    }
                    Toast.makeText(context, "파일이 삭제되었습니다.", Toast.LENGTH_SHORT).show()
                    refreshTrigger++
                }
                val intentSenderRequest = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                writePermissionLauncher.launch(intentSenderRequest)
            } catch (e: Exception) {
                action()
            }
        } else {
            action()
        }
    }

    if (showActionDialog && selectedVideoForAction != null) {
        AlertDialog(
            onDismissRequest = { showActionDialog = false },
            title = { Text("파일 작업") },
            text = { Text("선택한 파일: ${selectedVideoForAction?.title}") },
            confirmButton = {
                TextButton(onClick = {
                    showActionDialog = false
                    showRenameDialog = true
                }) {
                    Text("이름 변경")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showActionDialog = false
                        showDeleteDialog = true
                    }) {
                        Text("삭제", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = { showActionDialog = false }) {
                        Text("취소")
                    }
                }
            }
        )
    }

    if (showRenameDialog && selectedVideoForAction != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("파일 이름 변경") },
            text = {
                Column {
                    Text("새 이름을 입력하세요:")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = renameInputText,
                        onValueChange = { renameInputText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameInputText.isNotBlank()) {
                        renameFile(selectedVideoForAction!!, renameInputText.trim())
                        showRenameDialog = false
                    } else {
                        Toast.makeText(context, "이름을 입력해야 합니다.", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("변경")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("취소")
                }
            }
        )
    }

    if (showDeleteDialog && selectedVideoForAction != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("파일 삭제") },
            text = { Text("정말로 이 파일을 삭제하시겠습니까?\n${selectedVideoForAction?.title}\n이 작업은 되돌릴 수 없습니다.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteFile(selectedVideoForAction!!)
                    showDeleteDialog = false
                }) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("취소")
                }
            }
        )
    }
}

@Composable
fun HomeScreen(
    padding: PaddingValues,
    onLocalClick: () -> Unit,
    onDlnaClick: () -> Unit,
    onSmbClick: () -> Unit = {},
    onWebDavClick: () -> Unit = {},
    onFtpSftpClick: () -> Unit = {},
    onGoogleDriveSuccess: (com.google.android.gms.auth.api.signin.GoogleSignInAccount) -> Unit = {},
    onOneDriveClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLicenseClick: () -> Unit = {},
    onSupportClick: () -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    isTvMode: Boolean = false,
    onZipClick: () -> Unit = {},
    codecInstallResultMessage: String? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    
    val googleSignInLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val account = GoogleDriveAuthManager.handleSignInResult(context, result.data)
        if (account != null) {
            onGoogleDriveSuccess(account)
        } else {
            val errorDetails = GoogleDriveAuthManager.consumeLastSignInErrorMessage()
                ?: "Google 로그인 실패: 상세 오류 정보가 전달되지 않았습니다.\nresultCode=${result.resultCode}"

            // Toast는 OS 버전에 따라 긴 문구가 잘릴 수 있어 전체 진단 내용도 상세 창에 표시합니다.
            android.widget.Toast.makeText(context, errorDetails, android.widget.Toast.LENGTH_LONG).show()
            if (!errorDetails.contains("SIGN_IN_CANCELLED")) {
                android.app.AlertDialog.Builder(context)
                    .setTitle("Google Drive 로그인 오류")
                    .setMessage(errorDetails)
                    .setPositiveButton("닫기", null)
                    .setNeutralButton("오류 복사") { _, _ ->
                        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            android.content.ClipData.newPlainText("Google Drive 로그인 오류", errorDetails)
                        )
                        android.widget.Toast.makeText(context, "오류 정보가 복사되었습니다.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }
    }

    var isLocalFocused by remember { mutableStateOf(false) }
    var isDlnaFocused by remember { mutableStateOf(false) }
    var isSmbFocused by remember { mutableStateOf(false) }
    var isWebDavFocused by remember { mutableStateOf(false) }
    var isFtpSftpFocused by remember { mutableStateOf(false) }
    var isGoogleDriveFocused by remember { mutableStateOf(false) }
    var isOneDriveFocused by remember { mutableStateOf(false) }
    var isSupportFocused by remember { mutableStateOf(false) }

    val card1BorderStart = Color(0xFFD280FF)
    val card1BorderEnd   = Color(0xFF7C3AED)
    val card1Bg          = Color(0xFF5B3F80)

    val card2BorderStart = Color(0xFF34D399)
    val card2BorderEnd   = Color(0xFF0EA5E9)
    val card2Bg          = Color(0xFF1A5F5F)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1122), Color(0xFF05070F))))
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 28.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
        ) {
            item {
                Spacer(modifier = Modifier.height(if (isTvMode) 96.dp else 48.dp))

                // Play Button Logo: Canvas-drawn ring + triangle
                androidx.compose.foundation.Canvas(modifier = Modifier.size(60.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = size.width / 2f - 3.dp.toPx()
                    val innerR = outerR - 4.dp.toPx()

                    drawCircle(
                        brush = Brush.linearGradient(
                            listOf(Color(0xFFCBD5E1), Color(0xFF64748B)),
                            start = androidx.compose.ui.geometry.Offset(cx - outerR, cy - outerR),
                            end   = androidx.compose.ui.geometry.Offset(cx + outerR, cy + outerR)
                        ),
                        radius = outerR,
                        center = androidx.compose.ui.geometry.Offset(cx, cy),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFF94A3B8).copy(alpha = 0.3f),
                        radius = innerR,
                        center = androidx.compose.ui.geometry.Offset(cx, cy),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                    )
                    val triSize = innerR * 0.55f
                    val triX = cx + triSize * 0.15f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(triX - triSize * 0.5f, cy - triSize)
                        lineTo(triX + triSize * 0.9f, cy)
                        lineTo(triX - triSize * 0.5f, cy + triSize)
                        close()
                    }
                    drawPath(
                        path = path,
                        brush = Brush.linearGradient(
                            listOf(Color.White, Color(0xFFCBD5E1)),
                            start = androidx.compose.ui.geometry.Offset(triX - triSize * 0.5f, cy - triSize),
                            end   = androidx.compose.ui.geometry.Offset(triX + triSize * 0.9f, cy + triSize)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                val ctx = androidx.compose.ui.platform.LocalContext.current
                val versionName = remember {
                    try {
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "unknown"
                    } catch (e: Exception) {
                        "unknown"
                    }
                }

                Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = 24.dp)
                ) {
                    Text(
                        text = "SVC PLAYER",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "(ver $versionName)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        color = Color(0xFF94A3B8)
                    )
                }

                // ── 주의사항 섹션 ─────────────────────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = "[주의사항]",
                        fontSize = 10.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = Color(0xFFE2E8F0)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "- 본 앱은 사용자분들의 편의를 돕기 위해 제작되었습니다. 앱 사용 중 기기 환경에 따라 예기치 못한 오류가 발생할 수 있으며, 이로 인한 문제에 대해서는 개발자가 책임을 지기 어려운 점 양해 부탁드립니다.",
                        fontSize = 8.sp,
                        color = Color.White.copy(alpha = 0.5f),
                        lineHeight = 12.sp
                    )
                }

                // ★ 즐겨찾기 Card
                val favCount = remember { FavoriteStore.count(context) }
                val cardFavBorderStart = Color(0xFFFFD700)
                val cardFavBorderEnd   = Color(0xFFFFA500)
                val cardFavBg          = Color(0xFF4A3B10)
                var isFavFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(cardFavBg, Color(0xFF2E2508)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isFavFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isFavFocused) Color.White else cardFavBorderStart,
                                cardFavBorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isFavFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onFavoritesClick(); true } else false
                        }
                        .clickable { onFavoritesClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Star, null, tint = Color(0xFFFFD700), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("즐겨찾기", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            if (favCount > 0) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFFFFD700).copy(alpha = 0.25f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "${favCount}개",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFD700),
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("자주 보는 영상과 폴더를 빠르게 재생하세요.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 로컬 디렉토리 Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card1Bg, Color(0xFF3B2060)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isLocalFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isLocalFocused) Color.White else card1BorderStart,
                                card1BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isLocalFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onLocalClick(); true } else false
                        }
                        .clickable { onLocalClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.List, null, tint = Color(0xFFE2C6FF), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("로컬 디렉토리", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("내부 및 외부 저장소의 동영상을 찾아보세요.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // DLNA 검색 Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card2Bg, Color(0xFF0C3B3B)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isDlnaFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isDlnaFocused) Color.White else card2BorderStart,
                                card2BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isDlnaFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onDlnaClick(); true } else false
                        }
                        .clickable { onDlnaClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.AccountBox, null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("DLNA 검색", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("홈 네트워크의 미디어 서버를 스캔합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // SMB 검색 Card
                val card3BorderStart = Color(0xFFFF9946)
                val card3BorderEnd   = Color(0xFFE05A00)
                val card3Bg          = Color(0xFF5C3010)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card3Bg, Color(0xFF3A1D08)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isSmbFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isSmbFocused) Color.White else card3BorderStart,
                                card3BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isSmbFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onSmbClick(); true } else false
                        }
                        .clickable { onSmbClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Storage, null, tint = Color(0xFFFFCA8A), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("SMB 접속", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("네트워크 공유 폴더(삼바)에 접속합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // WebDAV 접속 Card
                val card4BorderStart = Color(0xFF63B3ED)
                val card4BorderEnd   = Color(0xFF2B6CB0)
                val card4Bg          = Color(0xFF1A3B5C)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card4Bg, Color(0xFF0E2340)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isWebDavFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isWebDavFocused) Color.White else card4BorderStart,
                                card4BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isWebDavFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onWebDavClick(); true } else false
                        }
                        .clickable { onWebDavClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Cloud, null, tint = Color(0xFFBEE3F8), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("WebDAV 접속", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("WebDAV 서버(NAS, 클라우드)에 접속합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Spacer(Modifier.height(12.dp))

                // FTP / SFTP 접속 Card
                val card5BorderStart = Color(0xFF48BB78)
                val card5BorderEnd   = Color(0xFF2F855A)
                val card5Bg          = Color(0xFF1C4532)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card5Bg, Color(0xFF0F2F21)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isFtpSftpFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isFtpSftpFocused) Color.White else card5BorderStart,
                                card5BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isFtpSftpFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { onFtpSftpClick(); true } else false
                        }
                        .clickable { onFtpSftpClick() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Upload, null, tint = Color(0xFFB8E994), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("FTP / SFTP 접속", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("FTP 또는 SFTP 서버에 접속하여 영상을 스트리밍합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }
                
                Spacer(Modifier.height(12.dp))

                // 구글 드라이브 접속 Card
                val card6BorderStart = Color(0xFF4285F4)
                val card6BorderEnd   = Color(0xFF34A853)
                val card6Bg          = Color(0xFF0F224A)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card6Bg, Color(0xFF08122B)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isGoogleDriveFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isGoogleDriveFocused) Color.White else card6BorderStart,
                                card6BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isGoogleDriveFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { 
                                googleSignInLauncher.launch(GoogleDriveAuthManager.getSignInClient(context).signInIntent)
                                true 
                            } else false
                        }
                        .clickable { 
                            googleSignInLauncher.launch(GoogleDriveAuthManager.getSignInClient(context).signInIntent)
                        }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Cloud, null, tint = Color(0xFF90CAF9), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("구글 드라이브 (Google Drive)", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("구글 드라이브 계정에 로그인하여 영상을 스트리밍합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }


                Spacer(Modifier.height(12.dp))

                // 원드라이브 접속 Card
                val card7BorderStart = Color(0xFF0078D4)
                val card7BorderEnd   = Color(0xFF00BCF2)
                val card7Bg          = Color(0xFF0A1E3D)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(card7Bg, Color(0xFF061428)),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end   = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                            )
                        )
                        .border(
                            width = if (isTvMode && isOneDriveFocused) 2.5.dp else 1.dp,
                            brush = Brush.linearGradient(listOf(
                                if (isTvMode && isOneDriveFocused) Color.White else card7BorderStart,
                                card7BorderEnd
                            )),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        )
                        .onFocusChanged { isOneDriveFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) { 
                                onOneDriveClick()
                                true 
                            } else false
                        }
                        .clickable { 
                            onOneDriveClick()
                        }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                contentAlignment = androidx.compose.ui.Alignment.Center
                            ) {
                                Icon(Icons.Default.Cloud, null, tint = Color(0xFF00BCF2), modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text("원드라이브 (OneDrive)", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text(">", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("마이크로소프트 원드라이브 계정에 로그인하여 영상을 스트리밍합니다.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                val showSupportMenu = true
                if (showSupportMenu) {
                    Spacer(Modifier.height(12.dp))

                    // 원드라이브 바로 아래 커피 한잔 보내기 Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF713F63), Color(0xFF3E2458)),
                                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                                )
                            )
                            .border(
                                width = if (isTvMode && isSupportFocused) 2.5.dp else 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        if (isTvMode && isSupportFocused) Color.White else Color(0xFFFF9BCB),
                                        Color(0xFFC084FC)
                                    )
                                ),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                            )
                            .onFocusChanged { isSupportFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    onSupportClick()
                                    true
                                } else false
                            }
                            .clickable { onSupportClick() }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(Color.White.copy(alpha = 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Icon(Icons.Default.LocalCafe, null, tint = Color(0xFFFF9BCB), modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Text("커피 한잔 보내기", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text(">", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("개발자에게 커피 한잔 보내기", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                }

                Spacer(Modifier.height(32.dp))

                // ── 앱 접근 권한 안내 섹션 ──────────────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Column {
                        Text(
                            text = "【앱 사용 권한 안내】",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = Color(0xFFE2E8F0)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "사용자의 원활한 앱 이용을 위해 다음과 같은 권한을 요청합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Spacer(Modifier.height(14.dp))
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        Spacer(Modifier.height(14.dp))

                        // 권한 항목 1
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .background(Color(0xFFD280FF), androidx.compose.foundation.shape.CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "저장소(사진 및 동영상) 권한 (선택)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = Color(0xFFE2C6FF)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "기기 내부에 저장된 로컬 영상 파일을 불러오고 재생하기 위해 필요합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // 권한 항목 2
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .background(Color(0xFF34D399), androidx.compose.foundation.shape.CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "네트워크 및 Wi-Fi 연결 (필수)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = Color(0xFF6EE7B7)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "DLNA, SMB, WebDAV 서버를 검색하고 원격으로 영상을 스트리밍하기 위해 필요합니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // 안내 및 설정 버튼 1열
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    var isSettingsFocused by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = onSettingsClick,
                        modifier = Modifier
                            .onFocusChanged { isSettingsFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    onSettingsClick()
                                    true
                                } else false
                            }
                            .background(
                                color = if (isSettingsFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "[비디오,오디오 HW설정]",
                            color = if (isSettingsFocused) Color.White else Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // 안내 및 설정 버튼 2열
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    var showListViewSettings by remember { mutableStateOf(false) }
                    if (showListViewSettings) {
                        FileListViewSettingsDialog(
                            onDismiss = { showListViewSettings = false }, 
                            context = androidx.compose.ui.platform.LocalContext.current
                        )
                    }

                    var isListViewSettingsFocused by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = { showListViewSettings = true },
                        modifier = Modifier
                            .onFocusChanged { isListViewSettingsFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    showListViewSettings = true
                                    true
                                } else false
                            }
                            .background(
                                color = if (isListViewSettingsFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "[파일리스트 보기 설정]",
                            color = if (isListViewSettingsFocused) Color.White else Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    var isLicenseFocused by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = onLicenseClick,
                        modifier = Modifier
                            .onFocusChanged { isLicenseFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    onLicenseClick()
                                    true
                                } else false
                            }
                            .background(
                                color = if (isLicenseFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "[오픈라이센스 정책]",
                            color = if (isLicenseFocused) Color.White else Color(0xFF94A3B8),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun CodecInstallDialog(
    onDismiss: () -> Unit,
    onZipClick: () -> Unit = {},
    resultMessage: String? = null
) {
    val abi = FfmpegLoader.getRequiredAbi()
    val isLoaded = FfmpegLoader.isLoaded

    var isFocused by remember { mutableStateOf(false) }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = "추가 코덱 설치 안내",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(20.dp))

                if (isLoaded) {
                    Text(
                        text = "추가 코덱이 설치가 되어 있습니다.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "추가 코덱이 설치가 되어 있지 않습니다. 아래 버튼 눌러서 코덱이 있는 Zip 파일을 선택 완료 하시면 설치 됩니다.\n(Zip 파일 설치후 앱 종료 후 다시 실행하세요)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        lineHeight = 22.sp
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // 기기 정보 안내 (설치에 도움을 주므로 유지)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.3f), shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text(text = "▶ 설치 권장 파일: libffmpegJNI.so", color = Color(0xFFD280FF), style = MaterialTheme.typography.bodySmall)
                            Text(text = "▶ 현재 기기 아키텍처: $abi", color = Color(0xFFD280FF), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                val resultMsg = resultMessage
                if (resultMsg != null) {
                    Text(
                        text = resultMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFACC15),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, alignment = androidx.compose.ui.Alignment.End),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    var isZipFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onZipClick,
                        modifier = Modifier
                            .onFocusChanged { isZipFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    onZipClick()
                                    true
                                } else false
                            }
                            .border(
                                width = if (isZipFocused) 2.dp else 0.dp,
                                color = if (isZipFocused) Color.White else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                            ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF8B5CF6),
                            contentColor = Color.White
                        ),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Zip 파일로 코덱 설치",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .onFocusChanged { isFocused = it.isFocused }
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                    onDismiss()
                                    true
                                } else false
                            }
                            .border(
                                width = if (isFocused) 2.dp else 0.dp,
                                color = if (isFocused) Color.White else Color.Transparent,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                            ),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)), // Grayish Blue
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text("닫기", color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun PassthroughSettingsScreen(
    isTvMode: Boolean,
    onBackClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var isPassthroughEnabled by remember { mutableStateOf(SettingsStore.getAudioPassthroughEnabled(context)) }
    var isForceHwDecoderEnabled by remember { mutableStateOf(SettingsStore.getForceHwDecoder(context)) }
    var isUseTextureViewEnabled by remember { mutableStateOf(SettingsStore.getUseTextureView(context)) }
    
    // UI elements
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1122), Color(0xFF05070F))))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isTvMode) 32.dp else 16.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                var isBackFocused by remember { mutableStateOf(false) }
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .onFocusChanged { isBackFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                onBackClick()
                                true
                            } else false
                        }
                        .background(
                            color = if (isBackFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "뒤로가기",
                        tint = if (isBackFocused) Color.White else Color(0xFF94A3B8)
                    )
                }
                Text(
                    text = "비디오/오디오 고급 설정",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp)
                )
            }

            // Setting Item
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTvMode) 32.dp else 16.dp)
                    .padding(top = 16.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
            ) {
                var isRowFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isRowFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                val newVal = !isPassthroughEnabled
                                isPassthroughEnabled = newVal
                                SettingsStore.saveAudioPassthroughEnabled(context, newVal)
                                true
                            } else false
                        }
                        .clickable {
                            val newVal = !isPassthroughEnabled
                            isPassthroughEnabled = newVal
                            SettingsStore.saveAudioPassthroughEnabled(context, newVal)
                        }
                        .background(if (isRowFocused) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "하드웨어 오디오 패스스루 사용",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "기본값은 OFF입니다. 설정 시 비디오 오디오(DTS/AC3 등)를 디코딩하지 않고 외부 하드웨어(사운드바, AV 리시버 등)로 원본 형태로 전송(패스스루)합니다. 호환되지 않는 기기인 경우 오디오가 재생되지 않을 수 있습니다.",
                            color = Color.White.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = isPassthroughEnabled,
                        onCheckedChange = { newVal ->
                            isPassthroughEnabled = newVal
                            SettingsStore.saveAudioPassthroughEnabled(context, newVal)
                        },
                        modifier = Modifier.padding(start = 16.dp),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF8B5CF6),
                            uncheckedThumbColor = Color(0xFF94A3B8),
                            uncheckedTrackColor = Color(0xFF334155)
                        )
                    )
                }
            }
            
            // Setting Item: Force HW Decoder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTvMode) 32.dp else 16.dp)
                    .padding(top = 16.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
            ) {
                var isHwRowFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isHwRowFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                val newVal = !isForceHwDecoderEnabled
                                isForceHwDecoderEnabled = newVal
                                SettingsStore.saveForceHwDecoder(context, newVal)
                                true
                            } else false
                        }
                        .clickable {
                            val newVal = !isForceHwDecoderEnabled
                            isForceHwDecoderEnabled = newVal
                            SettingsStore.saveForceHwDecoder(context, newVal)
                        }
                        .background(if (isHwRowFocused) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "하드웨어 비디오 디코더 강제 사용",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "기본값은 OFF입니다. x265(HEVC) 등 고화질 영상 재생 시 기기의 내장 하드웨어 디코더를 강제로 우선 시도합니다. 영상이 버벅일 때 켜보세요.",
                            color = Color.White.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = isForceHwDecoderEnabled,
                        onCheckedChange = { newVal ->
                            isForceHwDecoderEnabled = newVal
                            SettingsStore.saveForceHwDecoder(context, newVal)
                        },
                        modifier = Modifier.padding(start = 16.dp),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF8B5CF6),
                            uncheckedThumbColor = Color(0xFF94A3B8),
                            uncheckedTrackColor = Color(0xFF334155)
                        )
                    )
                }
            }

            // Setting Item: Use TextureView
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTvMode) 32.dp else 16.dp)
                    .padding(top = 16.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
            ) {
                var isTexRowFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isTexRowFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                val newVal = !isUseTextureViewEnabled
                                isUseTextureViewEnabled = newVal
                                SettingsStore.saveUseTextureView(context, newVal)
                                true
                            } else false
                        }
                        .clickable {
                            val newVal = !isUseTextureViewEnabled
                            isUseTextureViewEnabled = newVal
                            SettingsStore.saveUseTextureView(context, newVal)
                        }
                        .background(if (isTexRowFocused) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "렌더링 뷰 호환 모드 (TextureView 사용)",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "기본값(SurfaceView) 재생 시 10-bit MP4 등 특정 영상이 깨지거나 버벅인다면 이 옵션을 켜서 TextureView 렌더링 방식으로 변경해보세요.",
                            color = Color.White.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = isUseTextureViewEnabled,
                        onCheckedChange = { newVal ->
                            isUseTextureViewEnabled = newVal
                            SettingsStore.saveUseTextureView(context, newVal)
                        },
                        modifier = Modifier.padding(start = 16.dp),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF8B5CF6),
                            uncheckedThumbColor = Color(0xFF94A3B8),
                            uncheckedTrackColor = Color(0xFF334155)
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    isTvMode: Boolean = false,
    onBackClick: () -> Unit,
    onPlayVideo: (FavoriteItem) -> Unit,
    onNavigateToFolder: (FavoriteItem) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var favorites by remember { mutableStateOf(FavoriteStore.getAll(context)) }
    var showDeleteDialog by remember { mutableStateOf<FavoriteItem?>(null) }
    val showListPlayHistory = SettingsStore.getShowListPlayHistory(context)

    // 삭제 확인 다이얼로그
    showDeleteDialog?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            title = { Text("즐겨찾기 삭제", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${itemToDelete.title}\"을(를) 즐겨찾기에서 삭제하시겠습니까?",
                    color = Color.White.copy(alpha = 0.8f)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    FavoriteStore.remove(context, itemToDelete.id)
                    favorites = FavoriteStore.getAll(context)
                    showDeleteDialog = null
                }) {
                    Text("삭제", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = null }) {
                    Text("취소", color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF1E293B),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1122), Color(0xFF05070F))))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isTvMode) 32.dp else 16.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                var isBackFocused by remember { mutableStateOf(false) }
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .onFocusChanged { isBackFocused = it.isFocused }
                        .focusable()
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionCenter) {
                                onBackClick()
                                true
                            } else false
                        }
                        .background(
                            color = if (isBackFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "뒤로가기",
                        tint = if (isBackFocused) Color.White else Color(0xFF94A3B8)
                    )
                }
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color(0xFFFFD700),
                    modifier = Modifier.padding(start = 12.dp).size(24.dp)
                )
                Text(
                    text = "즐겨찾기",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp)
                )
                if (favorites.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFFD700).copy(alpha = 0.2f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${favorites.size}개",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                }
            }

            // 안내 메시지
            Text(
                text = "구글드라이브, ONE드라이브는 동영상 플레이시 로딩이 길수 있습니다.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = if (isTvMode) 32.dp else 16.dp)
            )

            if (favorites.isEmpty()) {
                // 빈 상태 UI
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.StarBorder,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "즐겨찾기가 비어 있습니다",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "영상 목록에서 편집 모드를 활성화하고\n즐겨찾기를 추가하세요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF475569),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(favorites.size) { idx ->
                        val favItem = favorites[idx]
                        var isFocused by remember { mutableStateOf(false) }
                        val itemFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
                        val deleteFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.hasFocus }
                                .focusRequester(itemFocusRequester)
                                .then(
                                    if (isTvMode) {
                                        Modifier
                                            .onKeyEvent { event ->
                                                if (event.key == Key.DirectionCenter || event.key == Key.Enter) {
                                                    if (event.type == KeyEventType.KeyUp) {
                                                        if (favItem.isDirectory) onNavigateToFolder(favItem)
                                                        else onPlayVideo(favItem)
                                                    }
                                                    true
                                                } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                                    try { deleteFocusRequester.requestFocus() } catch (_: Exception) {}
                                                    true
                                                } else false
                                            }
                                            .focusable()
                                    } else {
                                        Modifier.clickable {
                                            if (favItem.isDirectory) onNavigateToFolder(favItem)
                                            else onPlayVideo(favItem)
                                        }
                                    }
                                )
                                .border(
                                    width = if (isTvMode && isFocused) 3.dp else 0.dp,
                                    color = if (isTvMode && isFocused) Color(0xFFFFD700) else Color.Transparent,
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                ),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                // 아이콘
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            if (favItem.isDirectory) Color(0xFF3B82F6).copy(alpha = 0.15f)
                                            else Color(0xFF8B5CF6).copy(alpha = 0.15f),
                                            shape = androidx.compose.foundation.shape.CircleShape
                                        ),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (favItem.isDirectory) Icons.Default.Folder else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = if (favItem.isDirectory) Color(0xFF60A5FA) else Color(0xFFA78BFA),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))

                                // 제목 + 소스 정보
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = favItem.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    // 출처 정보
                                    val sourceLabel = when (favItem.sourceType) {
                                        "LOCAL" -> "로컬"
                                        "SMB" -> "SMB"
                                        "WEBDAV" -> "WebDAV"
                                        "FTP", "FTPS" -> "FTP"
                                        "SFTP" -> "SFTP"
                                        "DLNA" -> "DLNA"
                                        "GOOGLE_DRIVE" -> "Google Drive"
                                        "ONEDRIVE" -> "OneDrive"
                                        else -> favItem.sourceType
                                    }
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    Color(0xFF334155),
                                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = sourceLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF94A3B8),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        // 재생 위치 (동영상만)
                                        if (!favItem.isDirectory && favItem.videoUrl.isNotEmpty() && showListPlayHistory) {
                                            val savedPos = PlaybackPositionStore.getPosition(context, favItem.videoUrl)
                                            if (savedPos > 0L) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "▶ ${PlaybackPositionStore.formatPosition(savedPos)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF8B5CF6),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    // 프로그레스 바
                                    if (!favItem.isDirectory && favItem.videoUrl.isNotEmpty() && showListPlayHistory) {
                                        val savedPos = PlaybackPositionStore.getPosition(context, favItem.videoUrl)
                                        val savedDur = PlaybackPositionStore.getDuration(context, favItem.videoUrl)
                                        if (savedPos > 0L && savedDur > 0L) {
                                            Spacer(Modifier.height(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .background(
                                                        Color.White.copy(alpha = 0.1f),
                                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
                                                    )
                                            ) {
                                                val progress = (savedPos.toFloat() / savedDur.toFloat()).coerceIn(0f, 1f)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(progress)
                                                        .fillMaxHeight()
                                                        .background(
                                                            Color(0xFF8B5CF6),
                                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(Modifier.width(8.dp))

                                // 삭제 버튼
                                var isDeleteFocused by remember { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            if (isDeleteFocused) Color(0xFFEF4444).copy(alpha = 0.3f) else Color.Transparent,
                                            androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            width = if (isDeleteFocused) 2.dp else 0.dp,
                                            color = if (isDeleteFocused) Color.White else Color.Transparent,
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                                        )
                                        .focusRequester(deleteFocusRequester)
                                        .onFocusChanged { isDeleteFocused = it.isFocused }
                                        .focusable()
                                        .onKeyEvent { event ->
                                            if (event.key == Key.DirectionCenter || event.key == Key.Enter) {
                                                if (event.type == KeyEventType.KeyUp) showDeleteDialog = favItem
                                                true
                                            } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                                                try { itemFocusRequester.requestFocus() } catch (_: Exception) {}
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                        .clickable { showDeleteDialog = favItem },
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = "즐겨찾기 삭제",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── VLC 재생 전용 Compose 기반 자막 오버레이 컴포넌트 ──

@androidx.compose.runtime.Composable
fun VlcSubtitleOverlay(
    subtitleUrl: String,
    subtitleExt: String?,
    vlcPlayer: VlcPlayerWrapper,
    subtitleScale: Float,
    subtitleOffsetMs: Long = 0L,
    isControlVisible: Boolean = false,
    isInPipMode: Boolean = false,
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier
) {
    var subtitleCues by androidx.compose.runtime.remember(subtitleUrl) { 
        androidx.compose.runtime.mutableStateOf<List<SubtitleCue>>(emptyList()) 
    }
    var currentText by androidx.compose.runtime.remember { 
        androidx.compose.runtime.mutableStateOf("") 
    }
    
    // 자막 파일 비동기 로드 및 파싱
    androidx.compose.runtime.LaunchedEffect(subtitleUrl) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val filePath = subtitleUrl.removePrefix("file://")
                val file = java.io.File(filePath)
                if (file.exists()) {
                    val bytes = file.readBytes()
                    var content = ""
                    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
                        content = String(bytes, 3, bytes.size - 3, kotlin.text.Charsets.UTF_8)
                    } else if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                        content = String(bytes, 2, bytes.size - 2, kotlin.text.Charsets.UTF_16LE)
                    } else if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                        content = String(bytes, 2, bytes.size - 2, kotlin.text.Charsets.UTF_16BE)
                    } else {
                        try {
                            val utf8String = String(bytes, kotlin.text.Charsets.UTF_8)
                            content = if (!utf8String.contains("\uFFFD")) {
                                utf8String
                            } else {
                                String(bytes, java.nio.charset.Charset.forName("EUC-KR"))
                            }
                        } catch (_: Exception) {
                            content = String(bytes, java.nio.charset.Charset.forName("EUC-KR"))
                        }
                    }
                    val parsed = parseSubtitleFile(content, subtitleExt)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        subtitleCues = parsed
                        android.util.Log.d("VlcSubtitleOverlay", "🎯 Compose 자막 오버레이: ${parsed.size}개 구간 파싱 성공.")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("VlcSubtitleOverlay", "❌ 자막 파싱 중 오류: ${e.message}", e)
            }
        }
    }
    
    // 100ms 주기로 재생 포지션을 확인하여 자막 갱신
    androidx.compose.runtime.LaunchedEffect(subtitleCues, subtitleOffsetMs) {
        if (subtitleCues.isEmpty()) {
            currentText = ""
            return@LaunchedEffect
        }
        while (true) {
            val pos = vlcPlayer.getCurrentPosition()
            val adjustedPos = pos - subtitleOffsetMs
            val cue = subtitleCues.find { adjustedPos in it.startTimeMs..it.endTimeMs }
            currentText = cue?.text ?: ""
            kotlinx.coroutines.delay(100)
        }
    }
    
    if (currentText.isNotEmpty()) {
        val targetBottomPadding = if (isInPipMode) 16.dp else if (isControlVisible) 180.dp else 64.dp
        val bottomPadding = androidx.compose.animation.core.animateDpAsState(
            targetValue = targetBottomPadding,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 300)
        ).value
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(bottom = bottomPadding),
            contentAlignment = androidx.compose.ui.Alignment.BottomCenter
        ) {
            Box(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth(0.85f)
                    .wrapContentWidth(androidx.compose.ui.Alignment.CenterHorizontally)
            ) {
                val pipScaleMultiplier = if (isInPipMode) 2.0f else 1.0f
                androidx.compose.material3.Text(
                    text = currentText,
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = (20 * subtitleScale * pipScaleMultiplier).sp,
                    lineHeight = 1.4.em,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                            includeFontPadding = false
                        ),
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None
                        ),
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = androidx.compose.ui.graphics.Color.Black,
                            offset = androidx.compose.ui.geometry.Offset(2f, 2f),
                            blurRadius = 4f
                        )
                    ),
                    softWrap = true,
                    modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.Center)
                )
            }
        }
    }
}

data class SubtitleCue(val startTimeMs: Long, val endTimeMs: Long, val text: String)

fun parseSubtitleFile(content: String, ext: String?): List<SubtitleCue> {
    val lowerExt = ext?.lowercase() ?: ""
    return if (lowerExt == "ass" || lowerExt == "ssa" || content.contains("[script info]", true)) {
        parseAssFile(content)
    } else {
        parseSrtFile(content)
    }
}

fun parseSrtFile(srtContent: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    val normalized = srtContent.replace("\r\n", "\n").replace("\r", "\n")
    val blocks = normalized.split("\n\n")
    val timePattern = java.util.regex.Pattern.compile("(\\d{2}):(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(\\d{2}):(\\d{2}):(\\d{2})[.,](\\d{3})")
    
    for (block in blocks) {
        val lines = block.trim().split("\n")
        if (lines.size < 2) continue
        val timeLine = lines.find { it.contains("-->") } ?: continue
        val timeIdx = lines.indexOf(timeLine)
        
        val matcher = timePattern.matcher(timeLine)
        if (matcher.find()) {
            val g1 = matcher.group(1)?.toLongOrNull() ?: 0L
            val g2 = matcher.group(2)?.toLongOrNull() ?: 0L
            val g3 = matcher.group(3)?.toLongOrNull() ?: 0L
            val g4 = matcher.group(4)?.toLongOrNull() ?: 0L
            val g5 = matcher.group(5)?.toLongOrNull() ?: 0L
            val g6 = matcher.group(6)?.toLongOrNull() ?: 0L
            val g7 = matcher.group(7)?.toLongOrNull() ?: 0L
            val g8 = matcher.group(8)?.toLongOrNull() ?: 0L

            val startMs = g1 * 3600000 + g2 * 60000 + g3 * 1000 + g4
            val endMs = g5 * 3600000 + g6 * 60000 + g7 * 1000 + g8
            
            val textLines = lines.subList(timeIdx + 1, lines.size)
            val text = textLines.joinToString("\n").trim()
            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs, endMs, text))
            }
        }
    }
    return cues
}

fun parseAssFile(assContent: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    val lines = assContent.split("\n")
    val pattern = java.util.regex.Pattern.compile("(?i)^Dialogue:\\s*[^,]+,\\s*(\\d+):(\\d{2}):(\\d{2})[.,](\\d{2})\\s*,\\s*(\\d+):(\\d{2}):(\\d{2})[.,](\\d{2})\\s*,(.*)")
    
    for (line in lines) {
        val matcher = pattern.matcher(line.trim())
        if (matcher.find()) {
            val g1 = matcher.group(1)?.toLongOrNull() ?: 0L
            val g2 = matcher.group(2)?.toLongOrNull() ?: 0L
            val g3 = matcher.group(3)?.toLongOrNull() ?: 0L
            val g4 = matcher.group(4)?.toLongOrNull() ?: 0L
            val g5 = matcher.group(5)?.toLongOrNull() ?: 0L
            val g6 = matcher.group(6)?.toLongOrNull() ?: 0L
            val g7 = matcher.group(7)?.toLongOrNull() ?: 0L
            val g8 = matcher.group(8)?.toLongOrNull() ?: 0L

            val startMs = g1 * 3600000 + g2 * 60000 + g3 * 1000 + g4 * 10
            val endMs = g5 * 3600000 + g6 * 60000 + g7 * 1000 + g8 * 10
            
            val rest = matcher.group(9) ?: ""
            val fields = rest.split(",")
            if (fields.size >= 9) {
                var text = fields.subList(8, fields.size).joinToString(",")
                // ASS 특수 태그 및 스타일 괄호 {} 제거
                text = text.replace(Regex("\\{[^\\}]+\\}"), "")
                text = text.replace("\\N", "\n").replace("\\n", "\n")
                text = text.trim()
                if (text.isNotEmpty()) {
                    cues.add(SubtitleCue(startMs, endMs, text))
                }
            }
        }
    }
    return cues
}
