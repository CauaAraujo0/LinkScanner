import { domainToASCII } from 'node:url'
import { lookup } from 'node:dns/promises'
import { isIP } from 'node:net'
import tls from 'node:tls'

export type ThreatIndicator = {
  value: string
  matchType: 'exact' | 'domain' | 'contains'
  category: string
}

export type SecurityReason = {
  code: string
  message: string
  severity: 'low' | 'medium' | 'high' | 'critical'
  points: number
}

export type LinkAnalysis = {
  safe: boolean
  verdict: 'trusted' | 'suspicious' | 'fraud'
  riskScore: number
  riskLevel: 'baixo' | 'moderado' | 'alto' | 'crítico'
  rawUrl: string
  normalizedUrl: string
  hostname: string
  reputation: 'known' | 'unknown' | 'blocked'
  reasons: SecurityReason[]
  network: {
    dnsResolved: boolean
    tlsValid: boolean
    redirects: number
  }
}

const brands = [
  { name: 'whatsapp', domains: ['whatsapp.com'] },
  { name: 'google', domains: ['google.com', 'google.com.br'] },
  { name: 'facebook', domains: ['facebook.com'] },
  { name: 'instagram', domains: ['instagram.com'] },
  { name: 'microsoft', domains: ['microsoft.com', 'live.com', 'office.com'] },
  { name: 'apple', domains: ['apple.com', 'icloud.com'] },
  { name: 'paypal', domains: ['paypal.com'] },
  { name: 'nubank', domains: ['nubank.com.br'] },
  { name: 'itau', domains: ['itau.com.br'] },
  { name: 'bradesco', domains: ['bradesco.com.br'] },
  { name: 'santander', domains: ['santander.com.br'] },
  { name: 'caixa', domains: ['caixa.gov.br'] },
  { name: 'correios', domains: ['correios.com.br'] },
  { name: 'gov', domains: ['gov.br'] },
  { name: 'mercadolivre', domains: ['mercadolivre.com.br'] },
]

const suspiciousTlds = new Set(['zip', 'mov', 'top', 'xyz', 'click', 'cam', 'gq', 'tk', 'cf', 'ml', 'work', 'support'])
const shorteners = new Set(['bit.ly', 'tinyurl.com', 't.co', 'cutt.ly', 'is.gd', 'rebrand.ly', 'shorturl.at'])
const lurePattern = /(free[-_ ]?tickets?|gr[aá]tis|pr[eê]mio|urgente|bloquead[ao]|atualize|confirme|ganhe|gift|bonus|pix|login[-_ ]?seguro|verify[-_ ]?account)/i

function addReason(reasons: SecurityReason[], reason: SecurityReason) {
  if (!reasons.some((item) => item.code === reason.code)) reasons.push(reason)
}

function isOfficial(hostname: string, domains: string[]) {
  return domains.some((domain) => hostname === domain || hostname.endsWith(`.${domain}`))
}

function hasKnownReputation(hostname: string) {
  return brands.some((brand) => isOfficial(hostname, brand.domains))
}

function skeleton(value: string) {
  return value
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/0/g, 'o')
    .replace(/[1!|]/g, 'l')
    .replace(/3/g, 'e')
    .replace(/4/g, 'a')
    .replace(/5/g, 's')
    .replace(/7/g, 't')
    .replace(/[^a-z]/g, '')
}

function levenshtein(a: string, b: string) {
  const row = Array.from({ length: b.length + 1 }, (_, index) => index)
  for (let i = 1; i <= a.length; i++) {
    let diagonal = row[0]
    row[0] = i
    for (let j = 1; j <= b.length; j++) {
      const previous = row[j]
      row[j] = Math.min(row[j] + 1, row[j - 1] + 1, diagonal + (a[i - 1] === b[j - 1] ? 0 : 1))
      diagonal = previous
    }
  }
  return row[b.length]
}

function extractTarget(input: string) {
  const html = input.match(/<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)<\/a>/i)
  if (html) return { target: html[1], visible: html[2].replace(/<[^>]+>/g, '').trim() }
  const markdown = input.match(/^\[([^\]]+)\]\((https?:\/\/[^)]+)\)$/i)
  if (markdown) return { target: markdown[2], visible: markdown[1].trim() }
  return { target: input.trim(), visible: '' }
}

function classify(reasons: SecurityReason[]) {
  const riskScore = Math.min(100, reasons.reduce((total, item) => total + item.points, 0))
  const hasConfirmedFraud = reasons.some((item) =>
    item.code === 'threat-database' ||
    item.code === 'unicode-confusable' ||
    item.code === 'misleading-anchor' ||
    item.code.startsWith('brand-impersonation-'),
  )
  const verdict: LinkAnalysis['verdict'] = hasConfirmedFraud || riskScore >= 70 ? 'fraud' : riskScore >= 25 ? 'suspicious' : 'trusted'
  const riskLevel = riskScore >= 80 ? 'crítico' : riskScore >= 50 ? 'alto' : riskScore >= 25 ? 'moderado' : 'baixo'
  return { riskScore, riskLevel: riskLevel as LinkAnalysis['riskLevel'], verdict }
}

export function analyzeLink(input: string, indicators: ThreatIndicator[] = []): LinkAnalysis {
  const reasons: SecurityReason[] = []
  const { target, visible } = extractTarget(input)
  const withProtocol = /^[a-z][a-z\d+.-]*:\/\//i.test(target) ? target : `http://${target}`
  const rawAuthority = withProtocol.match(/^[a-z][a-z\d+.-]*:\/\/(?:[^@/\s]+@)?([^:/?#\s]+)/i)?.[1] ?? ''

  if (!rawAuthority) throw new Error('Não foi possível identificar o domínio do endereço.')

  const compatibilityHost = rawAuthority.normalize('NFKC').toLowerCase()
  const hasNonAscii = /[^\x00-\x7F]/.test(rawAuthority)
  if (hasNonAscii && compatibilityHost !== rawAuthority.toLowerCase()) {
    addReason(reasons, {
      code: 'unicode-confusable',
      message: `O domínio usa caracteres Unicode camuflados (“${rawAuthority}”) que se parecem com letras comuns.`,
      severity: 'critical',
      points: 90,
    })
  } else if (hasNonAscii) {
    addReason(reasons, {
      code: 'internationalized-domain',
      message: 'O domínio contém caracteres não ASCII e precisa de verificação adicional.',
      severity: 'high',
      points: 55,
    })
  }

  let parsed: URL
  try {
    parsed = new URL(withProtocol)
  } catch {
    throw new Error('O endereço informado não é uma URL válida.')
  }

  if (!['http:', 'https:'].includes(parsed.protocol)) throw new Error('Somente endereços HTTP ou HTTPS podem ser analisados.')
  const hostname = domainToASCII(parsed.hostname).toLowerCase().replace(/\.$/, '')
  if (!hostname || hostname.length > 253) throw new Error('O domínio informado é inválido.')

  if (parsed.protocol !== 'https:') addReason(reasons, { code: 'no-https', message: 'O endereço não utiliza HTTPS.', severity: 'high', points: 35 })
  if (parsed.username || parsed.password || target.includes('@')) addReason(reasons, { code: 'userinfo', message: 'O link usa “@” para ocultar o domínio real.', severity: 'critical', points: 70 })
  if (hostname.startsWith('xn--') || hostname.includes('.xn--')) addReason(reasons, { code: 'punycode', message: 'O domínio usa Punycode, técnica frequentemente explorada em ataques de homógrafos.', severity: 'high', points: 55 })
  if (/^(?:\d{1,3}\.){3}\d{1,3}$/.test(hostname)) addReason(reasons, { code: 'ip-host', message: 'O link usa um endereço IP em vez de um domínio reconhecível.', severity: 'high', points: 50 })
  if (shorteners.has(hostname)) addReason(reasons, { code: 'shortener', message: 'O encurtador esconde o destino final do link.', severity: 'high', points: 45 })

  const labels = hostname.split('.')
  const tld = labels.at(-1) ?? ''
  if (suspiciousTlds.has(tld)) addReason(reasons, { code: 'risky-tld', message: `A terminação .${tld} aparece com frequência em campanhas maliciosas.`, severity: 'medium', points: 30 })
  if (labels.length > 4) addReason(reasons, { code: 'excessive-subdomains', message: 'O endereço contém uma quantidade incomum de subdomínios.', severity: 'medium', points: 25 })
  if (lurePattern.test(`${parsed.pathname}${parsed.search}`)) addReason(reasons, { code: 'lure-language', message: 'O caminho contém termos de urgência, prêmio, login ou oferta usados como isca.', severity: 'high', points: 40 })

  for (const brand of brands) {
    if (isOfficial(hostname, brand.domains)) continue
    const hostSkeleton = skeleton(hostname)
    const labelsSkeleton = labels.map(skeleton)
    const closeMatch = labelsSkeleton.some((label) => label.length >= 4 && levenshtein(label, brand.name) <= (brand.name.length > 7 ? 2 : 1))
    if (hostSkeleton.includes(brand.name) || closeMatch) {
      addReason(reasons, {
        code: `brand-impersonation-${brand.name}`,
        message: `O domínio parece imitar a marca “${brand.name}”, mas não pertence a um domínio oficial.`,
        severity: 'critical',
        points: 75,
      })
    }
  }

  if (visible) {
    const visibleMatch = visible.match(/(?:https?:\/\/)?([a-z\d.-]+\.[a-z]{2,})/i)
    if (visibleMatch && !isOfficial(hostname, [visibleMatch[1].toLowerCase()])) {
      addReason(reasons, { code: 'misleading-anchor', message: 'O texto visível do hiperlink aponta para um domínio diferente do endereço real.', severity: 'critical', points: 85 })
    }
  }

  for (const indicator of indicators) {
    const value = indicator.value.trim().toLowerCase()
    const matched =
      indicator.matchType === 'exact'
        ? hostname === value
        : indicator.matchType === 'domain'
          ? hostname === value || hostname.endsWith(`.${value}`)
          : withProtocol.toLowerCase().includes(value)
    if (matched) addReason(reasons, { code: 'threat-database', message: `O endereço consta na base interna de ameaças (${indicator.category}).`, severity: 'critical', points: 100 })
  }

  const { riskScore, riskLevel, verdict } = classify(reasons)
  return {
    safe: verdict === 'trusted',
    verdict,
    riskScore,
    riskLevel,
    rawUrl: input,
    normalizedUrl: parsed.toString(),
    hostname,
    reputation: reasons.some((reason) => reason.code === 'threat-database') ? 'blocked' : hasKnownReputation(hostname) ? 'known' : 'unknown',
    reasons,
    network: { dnsResolved: false, tlsValid: false, redirects: 0 },
  }
}

function isPrivateAddress(address: string) {
  if (isIP(address) === 4) {
    const [a, b] = address.split('.').map(Number)
    return a === 10 || a === 127 || a === 0 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168)
  }
  const value = address.toLowerCase()
  return value === '::1' || value === '::' || value.startsWith('fc') || value.startsWith('fd') || value.startsWith('fe80:')
}

async function assertPublicHost(hostname: string) {
  if (isIP(hostname) && isPrivateAddress(hostname)) throw new Error('Endereços privados não podem ser analisados.')
  const addresses = await lookup(hostname, { all: true, verbatim: true })
  if (!addresses.length) throw new Error('O domínio não possui um endereço de rede válido.')
  if (addresses.some(({ address }) => isPrivateAddress(address))) throw new Error('O domínio aponta para uma rede privada e foi bloqueado.')
  return addresses
}

function inspectTls(hostname: string) {
  return new Promise<{ valid: boolean; issuedAt?: Date; expiresAt?: Date }>((resolve) => {
    const socket = tls.connect({ host: hostname, port: 443, servername: hostname, rejectUnauthorized: true, timeout: 2500 }, () => {
      const certificate = socket.getPeerCertificate()
      const result = {
        valid: socket.authorized,
        issuedAt: certificate.valid_from ? new Date(certificate.valid_from) : undefined,
        expiresAt: certificate.valid_to ? new Date(certificate.valid_to) : undefined,
      }
      socket.end()
      resolve(result)
    })
    socket.once('error', () => resolve({ valid: false }))
    socket.once('timeout', () => {
      socket.destroy()
      resolve({ valid: false })
    })
  })
}

async function inspectRedirects(startUrl: string) {
  let current = new URL(startUrl)
  let redirects = 0
  const initialHost = current.hostname
  for (let step = 0; step < 4; step++) {
    await assertPublicHost(current.hostname)
    const response = await fetch(current, {
      method: 'HEAD',
      redirect: 'manual',
      signal: AbortSignal.timeout(2500),
      headers: { 'user-agent': 'LinkGuard-Security-Scanner/1.0' },
    })
    const location = response.headers.get('location')
    if (!location || response.status < 300 || response.status >= 400) break
    current = new URL(location, current)
    redirects++
  }
  return { redirects, changedDomain: current.hostname !== initialHost }
}

export async function analyzeLinkLive(input: string, indicators: ThreatIndicator[] = []): Promise<LinkAnalysis> {
  const analysis = analyzeLink(input, indicators)
  const reasons = [...analysis.reasons]
  let dnsResolved = false
  let tlsValid = false
  let redirects = 0

  try {
    await assertPublicHost(analysis.hostname)
    dnsResolved = true
  } catch (error) {
    if (analysis.reputation !== 'known') {
      addReason(reasons, {
        code: 'dns-failure',
        message: error instanceof Error ? error.message : 'O domínio não pôde ser localizado na internet.',
        severity: 'high',
        points: 55,
      })
    }
  }

  if (dnsResolved) {
    const protocol = new URL(analysis.normalizedUrl).protocol
    const tlsPromise: Promise<{ valid: boolean; issuedAt?: Date; expiresAt?: Date }> =
      protocol === 'https:' ? inspectTls(analysis.hostname) : Promise.resolve({ valid: false })
    const [tlsResult, redirectResult] = await Promise.all([
      tlsPromise,
      inspectRedirects(analysis.normalizedUrl).catch(() => ({ redirects: 0, changedDomain: false })),
    ])
    tlsValid = tlsResult.valid
    redirects = redirectResult.redirects

    if (protocol === 'https:' && !tlsResult.valid) addReason(reasons, { code: 'invalid-tls', message: 'O certificado SSL/TLS não pôde ser validado.', severity: 'high', points: 50 })
    if (tlsResult.issuedAt && Date.now() - tlsResult.issuedAt.getTime() < 7 * 86400000) addReason(reasons, { code: 'recent-certificate', message: 'O certificado foi emitido há menos de sete dias.', severity: 'low', points: 15 })
    if (redirectResult.redirects >= 3) addReason(reasons, { code: 'excessive-redirects', message: 'O endereço realiza redirecionamentos excessivos antes do destino.', severity: 'medium', points: 30 })
    if (redirectResult.changedDomain) addReason(reasons, { code: 'cross-domain-redirect', message: 'O link redireciona para um domínio diferente do informado.', severity: 'medium', points: 20 })
  }

  const { riskScore, riskLevel, verdict } = classify(reasons)
  return {
    ...analysis,
    safe: verdict === 'trusted',
    verdict,
    riskScore,
    riskLevel,
    reasons,
    network: { dnsResolved, tlsValid, redirects },
  }
}