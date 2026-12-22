package com.sv21c.jsplayer

import android.util.Log
import com.thegrizzlylabs.sardineandroid.DavResource
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine
import okhttp3.OkHttpClient
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebDavItem(
    val name: String,
    val href: String,       // Full URL
    val isDirectory: Boolean,
    val size: Long = 0L,
    val contentLength: Long = 0L,
    val lastModified: Long = 0L
)

object WebDavManager {
    private const val TAG = "WebDavManager"

    /**
     * 일반적인 WebDAV 시도 경로 목록.
     * 서버 루트(/)가 PROPFIND 405를 반환하는 경우 순서대로 시도함.
     * - Synology NAS: /webdav
     * - Nextcloud/ownCloud: /remote.php/webdav
     * - 공유기 등 일반 NAS: /dav, /webdav
     */
    private val WEBDAV_PATH_CANDIDATES = listOf(
        "",           // 원래 경로 그대로
        "/webdav",
        "/dav",
        "/remote.php/webdav",
        "/remote.php/dav/files",
        "/owncloud/remote.php/webdav",
        "/nextcloud/remote.php/webdav"
    )

    private fun buildHttpClient(username: String, password: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .ignoreSslErrors()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
        if (username.isNotBlank()) {
            // sardine.setCredentials()는 BasicAuthenticator만 등록하므로 Digest 미지원.
            // Basic + Digest 겸용 Authenticator를 OkHttpClient에 직접 설정한다.
            builder.authenticator(HttpBasicDigestAuthenticator(username, password))
        }
        return builder.build()
    }

    private fun buildSardine(client: OkHttpClient): OkHttpSardine {
        return OkHttpSardine(client)
    }

    /** URL의 기본 origin(protocol + host + port) 추출 */
    private fun originOf(url: String): String {
        return try {
            val parsed = java.net.URL(url)
            val port = parsed.port
            "${parsed.protocol}://${parsed.host}${if (port != -1) ":$port" else ""}"
        } catch (e: Exception) {
            url.trimEnd('/')
        }
    }

    /**
     * WebDAV URL의 파일/폴더 목록 반환.
     * 루트에서 405가 나올 경우 자동으로 다른 경로를 시도함.
     */
    fun listFiles(url: String, username: String, password: String): Result<List<WebDavItem>> {
        val httpClient = buildHttpClient(username, password)
        val sardine = buildSardine(httpClient)

        // url이 이미 하위 경로를 포함하고 있으면 그대로 시도
        val cleanUrl = if (url.endsWith("/")) url else "$url/"
        val origin = originOf(cleanUrl)

        // 1) 전달된 URL 그대로 먼저 시도
        val directResult = tryList(sardine, httpClient, cleanUrl)
        if (directResult.isSuccess) return directResult

        // 405 / 403 / 방법 없음 오류면 대체 경로 시도
        val directErr = directResult.exceptionOrNull()?.message ?: ""
        val isMethodError = directErr.contains("405") || directErr.contains("403")
            || directErr.contains("Not Allowed") || directErr.contains("Forbidden")
            || directErr.contains("Not a valid DAV response")
            || directErr.contains("Unexpected response")
            || directErr.contains("404")
        if (!isMethodError) return directResult  // 네트워크 오류 등은 바로 반환

        Log.w(TAG, "Root path failed ($directErr), trying fallback WebDAV paths...")

        // 2) 루트 origin에서 대체 경로 순차 시도
        var authFailedPath: String? = null
        for (candidate in WEBDAV_PATH_CANDIDATES) {
            if (candidate.isEmpty()) continue  // 빈 경로는 이미 시도함
            val candidateUrl = "$origin$candidate/"
            Log.d(TAG, "Trying WebDAV path: $candidateUrl")
            val res = tryList(sardine, httpClient, candidateUrl)
            if (res.isSuccess) {
                Log.d(TAG, "WebDAV found at: $candidateUrl")
                return res
            }
            val errMsg = res.exceptionOrNull()?.message ?: ""
            if (errMsg.contains("401") || errMsg.contains("Unauthorized", ignoreCase = true)) {
                authFailedPath = candidateUrl
            }
        }

        // 401 인증 실패 경로가 있었다면 경로 오류가 아닌 인증 오류로 안내
        if (authFailedPath != null) {
            return Result.failure(
                Exception("인증에 실패했습니다 (401 Unauthorized).\n아이디 또는 비밀번호를 확인해 주세요.\n(감지된 WebDAV 경로: $authFailedPath)")
            )
        }

        // 모든 경로 실패
        return Result.failure(
            Exception("서버를 찾을 수 없습니다.\n시도한 경로: /, /webdav, /dav, /remote.php/webdav\n\n서버 주소 입력 시 WebDAV 경로를 직접 포함해 주세요.\n예) http://192.168.1.1:5005/webdav")
        )
    }

    private fun normalizePath(urlOrPath: String): String {
        val rawPath = try {
            if (urlOrPath.startsWith("http://", ignoreCase = true) ||
                urlOrPath.startsWith("https://", ignoreCase = true)
            ) {
                java.net.URI(urlOrPath).rawPath ?: "/"
            } else {
                urlOrPath
            }
        } catch (_: Exception) {
            urlOrPath
        }
        val decoded = try {
            java.net.URLDecoder.decode(rawPath, "UTF-8")
        } catch (_: Exception) {
            rawPath
        }
        return decoded.trimEnd('/').ifEmpty { "/" }
    }

    private fun tryList(sardine: OkHttpSardine, httpClient: OkHttpClient, url: String): Result<List<WebDavItem>> {
        return try {
            val resources: List<DavResource> = sardine.list(url)
            val requestPath = normalizePath(url)
            Log.d(TAG, "tryList($url): sardine returned ${resources.size} resources (requestPath=$requestPath)")

            // 무조건 drop(1) 하지 않고, 요청 경로와 일치하는 자기 자신(self) 항목만 제외
            // (ipTIME NAS 등은 PROPFIND 응답에 자기 자신을 포함하지 않고 [0]부터 하위 폴더를 반환함)
            val items = resources.filter { res ->
                val resHref = res.href?.toString() ?: ""
                val resPath = normalizePath(resHref)
                resPath != requestPath
            }.map { res ->
                val resHref = res.href?.toString() ?: ""
                val fullUrl = if (resHref.startsWith("http")) resHref
                              else "${url.trimEnd('/')}/${res.name}"
                WebDavItem(
                    name = res.name ?: resHref.trimEnd('/').substringAfterLast('/').ifBlank { "unknown" },
                    href = fullUrl,
                    isDirectory = res.isDirectory,
                    size = res.contentLength ?: 0L,
                    contentLength = res.contentLength ?: 0L,
                    lastModified = res.modified?.time ?: 0L
                )
            }.sortedWith(compareByDescending<WebDavItem> { it.isDirectory }.thenBy { it.name })
            Result.success(items)
        } catch (e: Exception) {
            Log.d(TAG, "tryList failed for $url: ${e.message}")
            Result.failure(e)
        }
    }

    /** 비디오 확장자 여부 확인 */
    fun isVideoFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") ||
               lower.endsWith(".avi") || lower.endsWith(".mov") ||
               lower.endsWith(".wmv") || lower.endsWith(".flv") ||
               lower.endsWith(".m4v") || lower.endsWith(".ts") ||
               lower.endsWith(".m2ts") || lower.endsWith(".webm")
    }

    /** 오디오 확장자 여부 확인 */
    fun isAudioFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".flac") ||
               lower.endsWith(".ape") || lower.endsWith(".m4a") ||
               lower.endsWith(".wav") || lower.endsWith(".ogg") ||
               lower.endsWith(".aac")
    }

    /** WebDAV HTTP URL에 Basic Auth 정보를 포함한 ExoPlayer 재생 가능 URL 반환 */
    fun buildAuthUrl(url: String, username: String, password: String): String {
        if (username.isBlank()) return url
        return try {
            val parsed = java.net.URL(url)
            val encodedPass = URLEncoder.encode(password, "UTF-8")
            "${parsed.protocol}://$username:$encodedPass@${parsed.host}${if (parsed.port != -1) ":${parsed.port}" else ""}${parsed.path}${if (parsed.query != null) "?${parsed.query}" else ""}"
        } catch (e: Exception) {
            Log.w(TAG, "buildAuthUrl failed, using raw url: ${e.message}")
            url
        }
    }
}
