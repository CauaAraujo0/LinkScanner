package com.linkscanner.data

import com.linkscanner.data.net.DefaultHostInspector
import com.linkscanner.data.net.JvmDnsResolver
import com.linkscanner.data.net.JvmTlsProbe
import com.linkscanner.data.net.OkHttpHttpTransport
import com.linkscanner.data.net.RdapClient
import com.linkscanner.data.net.RedirectExpander
import com.linkscanner.data.remote.SafeBrowsingApi
import com.linkscanner.data.remote.SafeBrowsingThreatSource
import com.linkscanner.domain.UrlClassifier
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Monta o [UrlClassifier] completo com as implementações reais: OkHttp (redirecionamentos e RDAP),
 * DNS e TLS do JDK, e Google Safe Browsing v5 via Retrofit.
 *
 * @param apiKey fornecedor da chave do Safe Browsing. Sem chave, a reputação fica indisponível
 * e nenhum link é classificado como Confiável.
 */
object LinkscannerFactory {

    private const val SAFE_BROWSING_BASE_URL = "https://safebrowsing.googleapis.com/"

    fun create(
        apiKey: () -> String,
        httpClient: OkHttpClient = OkHttpHttpTransport.defaultClient(),
    ): UrlClassifier {
        val transport = OkHttpHttpTransport(httpClient)

        val safeBrowsing = Retrofit.Builder()
            .baseUrl(SAFE_BROWSING_BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SafeBrowsingApi::class.java)

        return UrlClassifier(
            expander = RedirectExpander(transport),
            inspector = DefaultHostInspector(
                dns = JvmDnsResolver(),
                tls = JvmTlsProbe(),
                domainAge = RdapClient(transport),
            ),
            threatSource = SafeBrowsingThreatSource(safeBrowsing, apiKey),
        )
    }
}
