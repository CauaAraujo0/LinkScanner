package com.linkscanner.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Google Safe Browsing API v5, método urls.search.
 * Base URL: https://safebrowsing.googleapis.com/
 * Máximo de 50 URLs por requisição.
 */
interface SafeBrowsingApi {
    @GET("v5/urls:search")
    suspend fun searchUrls(
        @Query("urls") urls: List<String>,
        @Query("key") apiKey: String,
    ): SearchUrlsResponse
}

/** Quando nada é encontrado, a API responde 200 com `threats` ausente/vazio. */
data class SearchUrlsResponse(
    val threats: List<ThreatUrlDto>? = null,
    /** Duração no formato "3.5s". */
    val cacheDuration: String? = null,
)

data class ThreatUrlDto(
    val url: String? = null,
    val threatTypes: List<String>? = null,
)
