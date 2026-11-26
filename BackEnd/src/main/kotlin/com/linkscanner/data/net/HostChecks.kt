package com.linkscanner.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

interface DnsResolver {
    /** true = o domínio existe; false = não existe; null = não foi possível saber (ex.: sem internet). */
    suspend fun resolves(host: String): Boolean?
}

/**
 * @property valid true = certificado confiável e válido para o nome do site;
 * false = certificado com problema; null = não foi possível verificar (ex.: sem conexão).
 */
data class TlsResult(val valid: Boolean?, val certificateIssuedAt: Instant? = null)

interface TlsProbe {
    suspend fun check(host: String, port: Int = 443): TlsResult
}

class JvmDnsResolver(
    private val controlHost: String = "example.com",
    private val lookup: (String) -> Unit = { InetAddress.getAllByName(it) },
) : DnsResolver {

    override suspend fun resolves(host: String): Boolean? = withContext(Dispatchers.IO) {
        try {
            lookup(host)
            true
        } catch (_: UnknownHostException) {
            // Sem internet também gera UnknownHostException. Só dizemos "não existe" se um
            // domínio de controle resolver; senão a resposta é "não sei".
            try {
                lookup(controlHost)
                false
            } catch (_: Exception) {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Faz o handshake TLS e valida a cadeia de certificados, a data de validade e o nome do site.
 * Usa SNI (necessário para sites atrás de CDN) e `endpointIdentificationAlgorithm = "HTTPS"`
 * (Android 7.0 / API 24 ou superior).
 */
class JvmTlsProbe(
    private val socketFactory: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory,
    private val timeoutMs: Int = 1000,
) : TlsProbe {

    override suspend fun check(host: String, port: Int): TlsResult = withContext(Dispatchers.IO) {
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(host, port), timeoutMs)
            plain.soTimeout = timeoutMs
            val ssl = socketFactory.createSocket(plain, host, port, true) as SSLSocket
            ssl.use { socket ->
                val params = socket.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                socket.sslParameters = params
                socket.startHandshake()
                val cert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                TlsResult(valid = true, certificateIssuedAt = cert?.notBefore?.toInstant())
            }
        } catch (e: SSLException) {
            TlsResult(valid = if (isCertificateProblem(e)) false else null)
        } catch (_: IOException) {
            TlsResult(valid = null)
        } finally {
            runCatching { plain.close() }
        }
    }

    private fun isCertificateProblem(e: SSLException): Boolean =
        e is SSLPeerUnverifiedException ||
            generateSequence<Throwable>(e) { it.cause }.any { it is CertificateException }
}
