package com.linkscanner.data.net

import java.io.IOException

/** Transporte HTTP falso para testes: cada função recebe a URL e devolve (ou lança) o que o teste quiser. */
class FakeTransport(
    private val onProbe: suspend (String) -> HttpHop = { throw IOException("sem rota para $it") },
    private val onGetText: suspend (String) -> HttpText = { throw IOException("sem rota para $it") },
) : HttpTransport {
    val probed = mutableListOf<String>()
    val fetched = mutableListOf<String>()

    override suspend fun probe(url: String): HttpHop {
        probed += url
        return onProbe(url)
    }

    override suspend fun getText(url: String, maxBytes: Long): HttpText {
        fetched += url
        return onGetText(url)
    }
}
