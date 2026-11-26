package com.linkscanner.data.net

/** Resposta de uma única requisição, sem seguir redirecionamentos. */
data class HttpHop(val statusCode: Int, val location: String?) {
    val isRedirect: Boolean get() = statusCode in REDIRECT_CODES && !location.isNullOrBlank()

    companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

data class HttpText(val statusCode: Int, val body: String)

/**
 * Camada mínima de HTTP usada pelo motor. A implementação real usa OkHttp
 * ([OkHttpHttpTransport]); os testes usam versões falsas.
 *
 * Todos os métodos lançam [java.io.IOException] em falha de rede.
 */
interface HttpTransport {
    /** Uma requisição (HEAD, com GET como alternativa) **sem** seguir redirecionamentos. */
    suspend fun probe(url: String): HttpHop

    /** GET seguindo redirecionamentos. Lança IOException se a resposta passar de [maxBytes]. */
    suspend fun getText(url: String, maxBytes: Long = 200_000): HttpText
}
