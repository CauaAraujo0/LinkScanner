package com.linkscanner.data.net

import com.linkscanner.domain.Expansion
import com.linkscanner.domain.LinkParser
import com.linkscanner.domain.UrlExpander
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.MalformedURLException
import java.net.URL
import java.util.concurrent.TimeoutException
import kotlin.coroutines.cancellation.CancellationException

/**
 * RF02: segue os redirecionamentos de um link (bit.ly, tinyurl...) um salto por vez,
 * sem baixar o conteúdo das páginas, até chegar ao destino final.
 *
 * Nunca lança exceção por falha de rede: devolve o caminho percorrido até ali e o erro em
 * [Expansion.error], para o classificador decidir o que fazer.
 *
 * @param maxHops máximo de saltos seguidos (proteção contra cadeias infinitas).
 * @param totalTimeoutMs prazo total da expansão (parte do orçamento de 2 s do RNF02).
 */
class RedirectExpander(
    private val transport: HttpTransport,
    private val maxHops: Int = 10,
    private val totalTimeoutMs: Long = 800,
) : UrlExpander {

    override suspend fun expand(url: String): Expansion {
        val chain = mutableListOf(normalize(url))
        var error: Throwable? = null
        val finished = withTimeoutOrNull(totalTimeoutMs) {
            error = follow(chain)
            true
        }
        if (finished == null) {
            error = TimeoutException("A expansão de redirecionamentos passou de $totalTimeoutMs ms.")
        }
        return Expansion(chain.toList(), error)
    }

    /** Preenche [chain] e devolve o motivo da parada, ou null se chegou ao destino final. */
    private suspend fun follow(chain: MutableList<String>): Throwable? {
        val visited = hashSetOf(chain.first())
        while (true) {
            val current = chain.last()
            val hop = try {
                transport.probe(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return e
            }
            if (!hop.isRedirect) return null

            if (chain.size - 1 >= maxHops) {
                return IOException("Mais de $maxHops redirecionamentos seguidos.")
            }
            val next = resolve(current, hop.location!!)
                ?: return IOException("Redirecionamento inválido ou para um esquema não suportado: ${hop.location}")
            if (!visited.add(next)) return IOException("Loop de redirecionamento detectado.")
            chain.add(next)
        }
    }

    /** Resolve um `Location` (absoluto ou relativo) contra a URL atual. Só aceita http e https. */
    @Suppress("DEPRECATION") // java.net.URL só é depreciado no JDK 20+; é a forma tolerante a Location mal formado
    internal fun resolve(base: String, location: String): String? = try {
        val resolved = URL(URL(base), location.trim())
        if (resolved.protocol.lowercase() in setOf("http", "https")) normalize(resolved.toString()) else null
    } catch (_: MalformedURLException) {
        null
    }

    private fun normalize(url: String): String = LinkParser.parseOrNull(url)?.normalized ?: url
}
