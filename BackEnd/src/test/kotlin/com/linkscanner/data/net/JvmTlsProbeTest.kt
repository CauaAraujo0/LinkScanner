package com.linkscanner.data.net

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.KeyStore
import java.time.Duration
import java.time.Instant
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** Testa o TLS de verdade contra um servidor HTTPS local com certificado autoassinado (gerado com keytool). */
class JvmTlsProbeTest {

    private class Server(val port: Int, val clientContext: SSLContext, private val server: HttpsServer) {
        fun stop() = server.stop(0)
    }

    private fun startServer(san: String): Server {
        val dir = Files.createTempDirectory("tls-test").toFile()
        val keystoreFile = File(dir, "ks.p12")
        val password = "changeit".toCharArray()

        val keytool = File(System.getProperty("java.home"), "bin/keytool").path
        val process = ProcessBuilder(
            keytool, "-genkeypair", "-alias", "t", "-keyalg", "RSA", "-keysize", "2048",
            "-storetype", "PKCS12", "-keystore", keystoreFile.path, "-storepass", "changeit",
            "-keypass", "changeit", "-dname", "CN=teste", "-ext", "san=$san", "-validity", "2",
        ).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes().decodeToString()
        check(process.waitFor() == 0) { "keytool falhou: $output" }

        val keyStore = KeyStore.getInstance("PKCS12").apply {
            FileInputStream(keystoreFile).use { load(it, password) }
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keyStore, password) }
        val serverContext = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }

        val server = HttpsServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.httpsConfigurator = HttpsConfigurator(serverContext)
        server.createContext("/") { it.sendResponseHeaders(200, -1); it.close() }
        server.start()

        // O cliente confia somente neste certificado.
        val trustStore = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setCertificateEntry("servidor", keyStore.getCertificate("t"))
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trustStore) }
        val clientContext = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }

        return Server(server.address.port, clientContext, server)
    }

    @Test fun trustedCertificateForTheRightNameIsValid() = runBlocking {
        val server = startServer("dns:localhost")
        try {
            val result = JvmTlsProbe(server.clientContext.socketFactory).check("localhost", server.port)
            assertEquals(true, result.valid)
            val issued = result.certificateIssuedAt
            assertNotNull(issued)
            assertTrue(Duration.between(issued, Instant.now()).abs() < Duration.ofDays(1))
        } finally {
            server.stop()
        }
    }

    @Test fun certificateNotTrustedBySystemIsInvalid() = runBlocking {
        val server = startServer("dns:localhost")
        try {
            // Fábrica padrão do sistema: não conhece o certificado autoassinado.
            val result = JvmTlsProbe().check("localhost", server.port)
            assertEquals(false, result.valid)
        } finally {
            server.stop()
        }
    }

    @Test fun certificateForAnotherNameIsInvalid() = runBlocking {
        val server = startServer("dns:outro.exemplo")
        try {
            // Confia no certificado, mas ele não vale para "localhost".
            val result = JvmTlsProbe(server.clientContext.socketFactory).check("localhost", server.port)
            assertEquals(false, result.valid)
        } finally {
            server.stop()
        }
    }

    @Test fun connectionRefusedIsUnknownNotInvalid() = runBlocking {
        val freePort = ServerSocket(0).use { it.localPort }
        val result = JvmTlsProbe().check("localhost", freePort)
        assertNull(result.valid)
    }
}
