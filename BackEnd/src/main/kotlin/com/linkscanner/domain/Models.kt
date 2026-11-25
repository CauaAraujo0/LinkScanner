package com.linkscanner.domain

/** Os três únicos status possíveis (RF03). */
enum class SecurityStatus { TRUSTED, SUSPICIOUS, FRAUD }

enum class Severity { LOW, MEDIUM, HIGH, CRITICAL }

enum class RiskLevel { LOW, MODERATE, HIGH, CRITICAL }

/**
 * Um motivo que contribuiu para a classificação (RF04).
 *
 * @property code identificador estável (útil para testes, Room e analytics).
 * @property message texto em português exibido ao usuário.
 * @property points contribuição para o risco (0..100). Motivos com 0 ponto são apenas informativos.
 * @property confirmsFraud quando true, o link é classificado como FRAUDE independentemente da pontuação.
 */
data class SecurityReason(
    val code: String,
    val message: String,
    val severity: Severity,
    val points: Int,
    val confirmsFraud: Boolean = false,
)

/** O que foi (ou não) possível verificar durante a análise. Null = não foi possível determinar. */
data class VerificationInfo(
    val dnsResolved: Boolean?,
    val tlsValid: Boolean?,
    val threatDatabaseChecked: Boolean,
    val redirects: Int,
)

data class ScanResult(
    val originalUrl: String,
    /** Destino após expandir encurtadores/redirecionamentos (RF02). Igual a [originalUrl] se não houve redirecionamento. */
    val finalUrl: String,
    val hostname: String,
    val status: SecurityStatus,
    val riskScore: Int,
    val riskLevel: RiskLevel,
    /** Motivos ordenados do mais grave para o menos grave (RF04). */
    val reasons: List<SecurityReason>,
    val redirectChain: List<String>,
    val verification: VerificationInfo,
)