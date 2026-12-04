package com.sv21c.jsplayer

import android.util.Log
import okhttp3.OkHttpClient
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import javax.net.ssl.HostnameVerifier
import java.security.cert.X509Certificate

/**
 * OkHttpClient.Builder의 SSL 인증서 및 호스트네임 검증을 우회하여
 * 사설 IP 대역이나 자가서명 인증서 접속 시 발생하는 에러를 방지하는 확장 함수입니다.
 */
fun OkHttpClient.Builder.ignoreSslErrors(): OkHttpClient.Builder {
    try {
        val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })

        val sslContext = SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, java.security.SecureRandom())
        val sslSocketFactory = sslContext.socketFactory

        this.sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
        this.hostnameVerifier(HostnameVerifier { _, _ -> true })
    } catch (e: Exception) {
        Log.e("NetworkUtils", "Failed to bypass SSL verification: ${e.message}", e)
    }
    return this
}
