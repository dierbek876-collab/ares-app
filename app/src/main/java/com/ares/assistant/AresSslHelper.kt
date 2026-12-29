package com.ares.assistant

import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

object AresSslHelper {
    fun buildSocketFactory(vararg pemCertificates: String): Pair<SSLSocketFactory, X509TrustManager> {
        val cf = CertificateFactory.getInstance("X.509")
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
        }

        val defaultTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val defaultTm = defaultTmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        defaultTm.acceptedIssuers.forEachIndexed { idx, cert ->
            keyStore.setCertificateEntry("sys_$idx", cert)
        }

        pemCertificates.forEachIndexed { idx, pem ->
            val trimmed = pem.trim()
            if (trimmed.startsWith("-----BEGIN CERTIFICATE-----")) {
                ByteArrayInputStream(trimmed.toByteArray(Charsets.UTF_8)).use { stream ->
                    val cert = cf.generateCertificate(stream)
                    keyStore.setCertificateEntry("mincifry_$idx", cert)
                }
            }
        }

        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore)
        }
        val tm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(tm), null)
        }
        return sslContext.socketFactory to tm
    }
}
