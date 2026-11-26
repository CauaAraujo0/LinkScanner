package com.linkscanner.domain

/**
 * @property name nome da marca em minúsculas, apenas a-z (é o que se compara com o domínio).
 * @property officialDomains domínios oficiais; subdomínios deles também são considerados oficiais.
 */
data class Brand(val name: String, val officialDomains: List<String>)

object BrandCatalog {

    /** Ponto de partida: amplie ou carregue de configuração remota depois. */
    val default: List<Brand> = listOf(
        Brand("whatsapp", listOf("whatsapp.com", "whatsapp.net", "wa.me")),
        Brand("google", listOf("google.com", "google.com.br")),
        Brand("facebook", listOf("facebook.com", "fb.com", "fb.me")),
        Brand("instagram", listOf("instagram.com")),
        Brand("microsoft", listOf("microsoft.com", "live.com", "office.com", "outlook.com", "microsoftonline.com")),
        Brand("apple", listOf("apple.com", "icloud.com")),
        Brand("paypal", listOf("paypal.com", "paypal.me")),
        Brand("amazon", listOf("amazon.com", "amazon.com.br")),
        Brand("netflix", listOf("netflix.com")),
        Brand("nubank", listOf("nubank.com.br")),
        Brand("itau", listOf("itau.com.br")),
        Brand("bradesco", listOf("bradesco.com.br")),
        Brand("santander", listOf("santander.com.br")),
        Brand("caixa", listOf("caixa.gov.br")),
        Brand("bancodobrasil", listOf("bb.com.br")),
        Brand("sicredi", listOf("sicredi.com.br")),
        Brand("picpay", listOf("picpay.com")),
        Brand("correios", listOf("correios.com.br")),
        Brand("mercadolivre", listOf("mercadolivre.com.br", "mercadolivre.com", "mercadolibre.com", "mercadopago.com.br")),
        Brand("shopee", listOf("shopee.com.br")),
        Brand("govbr", listOf("gov.br")),
    )

    fun isOfficial(host: String, domains: List<String>): Boolean =
        domains.any { host == it || host.endsWith(".$it") }

    fun isOfficialHost(host: String, brands: List<Brand> = default): Boolean =
        brands.any { isOfficial(host, it.officialDomains) }
}
