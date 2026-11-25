'use server'

import config from '@payload-config'
import { getPayload } from 'payload'
import { analyzeLinkLive, type ThreatIndicator } from '@/lib/link-security'

export async function scanLink(rawUrl: string) {
  if (typeof rawUrl !== 'string') return { ok: false as const, error: 'Endereço inválido.' }
  const value = rawUrl.trim()
  if (!value || value.length > 2048) return { ok: false as const, error: 'Informe um endereço com até 2.048 caracteres.' }

  try {
    const payload = await getPayload({ config })
    const known = await payload.find({
      collection: 'threat-indicators',
      where: { active: { equals: true } },
      limit: 500,
      overrideAccess: false,
      context: { internalScan: true },
    })
    const indicators: ThreatIndicator[] = known.docs.map((item) => ({
      value: item.value,
      matchType: item.matchType,
      category: item.category,
    }))
    const analysis = await analyzeLinkLive(value, indicators)

    await payload.create({
      collection: 'security-scans',
      data: {
        rawUrl: analysis.rawUrl,
        normalizedUrl: analysis.normalizedUrl,
        hostname: analysis.hostname,
        verdict: analysis.verdict === 'trusted' ? 'safe' : analysis.verdict,
        riskScore: analysis.riskScore,
        reasons: analysis.reasons.map(({ code, message, severity }) => ({ code, message, severity })),
      },
      overrideAccess: false,
      context: { internalScan: true },
    })

    return { ok: true as const, analysis }
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Não foi possível analisar o endereço.'
    return { ok: false as const, error: message }
  }
}