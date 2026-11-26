package com.linkscanner.data.remote

import com.linkscanner.domain.ThreatLookup
import com.linkscanner.domain.ThreatSource
import java.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import retrofit2.HttpException

/**
 * @param apiKey fornecedor da chave. Não escreva a chave no código: use BuildConfig
 * (lida de local.properties) no protótipo e um backend próprio em produção.
 */
class SafeBrowsingThreatSource(
    private val api: SafeBrowsingApi,
    private val apiKey: () -> String,
    private val clock: Clock = Clock.systemUTC(),
) : ThreatSource {

    private class CacheEntry(val result: ThreatLookup, val expiresAt: Instant)

    // A API exige cache do lote inteiro pelo tempo de `cacheDuration`, mesmo sem ameaças.
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    override suspend fun lookup(urls: List<String>): ThreatLookup {
        val key = apiKey()
        if (key.isBlank()) {
            return ThreatLookup.Unavailable(IllegalStateException("Chave da API do Safe Browsing não configurada."))
        }
        val batch = urls.distinct().take(MAX_URLS)
        if (batch.isEmpty()) return ThreatLookup.Clean

        val cacheKey = batch.sorted().joinToString("\n")
        val now = clock.instant()
        cache[cacheKey]?.let { if (it.expiresAt.isAfter(now)) return it.result }

        return try {
            val response = api.searchUrls(batch, key)
            val threats = response.threats.orEmpty()
            val result = if (threats.isEmpty()) {
                ThreatLookup.Clean
            } else {
                ThreatLookup.Matched(threats.flatMap { it.threatTypes.orEmpty() }.toSet())
            }
            parseDurationMillis(response.cacheDuration)
                ?.takeIf { it > 0 }
                ?.let { cache[cacheKey] = CacheEntry(result, now.plusMillis(it)) }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Não registre a URL da requisição: a chave da API é enviada como query parameter.
            val detail = if (e is HttpException) "HTTP ${e.code()}" else e::class.simpleName ?: "erro desconhecido"
            System.err.println("[SafeBrowsing] Falha na consulta: $detail")
            ThreatLookup.Unavailable(e)
        }
    }

    internal fun parseDurationMillis(value: String?): Long? {
        val seconds = value?.trim()?.removeSuffix("s")?.toDoubleOrNull() ?: return null
        return (seconds * 1000).toLong()
    }

    companion object {
        const val MAX_URLS = 50
    }
}
