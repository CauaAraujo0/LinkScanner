package com.linkscanner.data.net

import com.linkscanner.domain.UrlExpander
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Implementação do [HttpTransport] com OkHttp.
 * Cancelar a coroutine cancela a requisição de rede (sem deixar conexão pendurada).
 */
class OkHttpHttpTransport(base: OkHttpClient = defaultClient()) : HttpTransport {

    private val noRedirects: OkHttpClient =
        base.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val withRedirects: OkHttpClient =
        base.newBuilder().followRedirects(true).followSslRedirects(true).build()

    override suspend fun probe(url: String): HttpHop {
        val head = noRedirects.newCall(request(url).head().build()).await()
            .use { HttpHop(it.code, it.header("Location")) }
        // Alguns servidores não aceitam HEAD: repete com GET (sem ler o corpo).
        if (head.statusCode != 405 && head.statusCode != 501) return head
        return noRedirects.newCall(request(url).get().build()).await()
            .use { HttpHop(it.code, it.header("Location")) }
    }

    override suspend fun getText(url: String, maxBytes: Long): HttpText {
        val call = withRedirects.newCall(
            request(url).header("Accept", "application/rdap+json, application/json").get().build(),
        )
        return call.await().use { response ->
            val body = response.body ?: throw IOException("Resposta sem corpo.")
            if (body.contentLength() > maxBytes) throw IOException("Resposta grande demais.")
            HttpText(response.code, body.string())
        }
    }

    private fun request(url: String): Request.Builder =
        Request.Builder().url(url).header("User-Agent", USER_AGENT)

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { this@await.cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }
        })
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android) Linkscanner/1.0"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(1500, TimeUnit.MILLISECONDS)
            .callTimeout(3000, TimeUnit.MILLISECONDS)
            .build()
    }
}

/** Expansor de links encurtados (RF02) pronto para uso: [RedirectExpander] sobre OkHttp. */
fun OkHttpUrlExpander(client: OkHttpClient = OkHttpHttpTransport.defaultClient()): UrlExpander =
    RedirectExpander(OkHttpHttpTransport(client))
