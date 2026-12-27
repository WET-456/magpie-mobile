package com.magpie.mobile.core

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.KeyStore

/**
 * Exports all X.509 certificates from AndroidCAStore (system + user + VPN roots)
 * into a single PEM bundle inside filesDir so both Go (SSL_CERT_FILE) and Bun
 * (NODE_EXTRA_CA_CERTS) trust the device's configured certificate authorities.
 */
object AndroidCaExporter {
    @Volatile
    private var cachedPath: String? = null

    fun ensureBundle(context: Context): String? {
        cachedPath?.let { p ->
            if (File(p).exists() && File(p).length() > 0L) return p
        }
        return synchronized(this) {
            val out = File(context.filesDir, "cacerts.pem")
            val tmp = File(context.filesDir, "cacerts.pem.tmp")
            try {
                val ks = KeyStore.getInstance("AndroidCAStore")
                ks.load(null, null)
                val sb = StringBuilder(256 * 1024)
                val aliases = ks.aliases()
                var count = 0
                while (aliases.hasMoreElements()) {
                    val alias = aliases.nextElement()
                    val cert = ks.getCertificate(alias) ?: continue
                    val der = cert.encoded ?: continue
                    sb.append("-----BEGIN CERTIFICATE-----\n")
                    val b64 = Base64.encodeToString(der, Base64.NO_WRAP)
                    var i = 0
                    while (i < b64.length) {
                        val end = minOf(i + 64, b64.length)
                        sb.append(b64, i, end).append('\n')
                        i = end
                    }
                    sb.append("-----END CERTIFICATE-----\n")
                    count++
                }
                if (count == 0) return null
                tmp.writeText(sb.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(out)) {
                    out.writeText(sb.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
                cachedPath = out.absolutePath
                out.absolutePath
            } catch (_: Exception) {
                tmp.delete()
                if (out.exists() && out.length() > 0L) out.absolutePath else null
            }
        }
    }
}
