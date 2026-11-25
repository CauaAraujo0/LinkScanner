'use client'

import Image from 'next/image'
import { type FormEvent, type PointerEvent, useEffect, useMemo, useRef, useState } from 'react'
import { scanLink } from './actions'

type Page = 'Início' | 'LinKiller' | 'Histórico' | 'Alertas' | 'Configurações' | 'Ajuda'
type Analysis = Extract<Awaited<ReturnType<typeof scanLink>>, { ok: true }>['analysis']
type RecordItem = Analysis & { id: number; date: Date }
type AppAlert = { id: number; hostname: string; verdict: Analysis['verdict']; title: string; message: string; date: Date }

const nav: Page[] = ['Início', 'LinKiller', 'Histórico', 'Alertas']

function Icon({ name, size = 20 }: { name: 'shield' | 'home' | 'scan' | 'history' | 'bell' | 'settings' | 'help' | 'check' | 'alert' | 'link' | 'close' | 'menu' | 'arrow'; size?: number }) {
  const paths = {
    shield: <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" />,
    home: <><path d="m3 11 9-8 9 8" /><path d="M5 10v10h14V10M9 20v-6h6v6" /></>,
    scan: <><path d="M8 3H5a2 2 0 0 0-2 2v3M16 3h3a2 2 0 0 1 2 2v3M8 21H5a2 2 0 0 1-2-2v-3M16 21h3a2 2 0 0 0 2-2v-3" /><path d="M7 12h10" /></>,
    history: <><path d="M3 12a9 9 0 1 0 3-6.7L3 8" /><path d="M3 3v5h5M12 7v5l3 2" /></>,
    bell: <><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" /></>,
    settings: <><circle cx="12" cy="12" r="3" /><path d="M19 12a7 7 0 0 0-.1-1l2-1.5-2-3.4-2.4 1A8 8 0 0 0 15 6l-.3-2.6h-4L10.4 6A8 8 0 0 0 9 7l-2.4-1-2 3.4 2 1.5a7 7 0 0 0 0 2.2l-2 1.5 2 3.4L9 17a8 8 0 0 0 1.5.9l.3 2.7h4L15 18a8 8 0 0 0 1.5-.9l2.4 1 2-3.4-2-1.5a7 7 0 0 0 .1-1Z" /></>,
    help: <><circle cx="12" cy="12" r="9" /><path d="M9.8 9a2.3 2.3 0 1 1 3.3 2c-.8.4-1.1 1-1.1 2M12 17h.01" /></>,
    check: <path d="m5 12 4 4L19 6" />,
    alert: <><path d="M10.3 2.9 1.8 17a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 2.9a2 2 0 0 0-3.4 0Z" /><path d="M12 9v4M12 17h.01" /></>,
    link: <><path d="M10 13a5 5 0 0 0 7.1.1l2-2a5 5 0 0 0-7.1-7.1l-1.1 1.1" /><path d="M14 11a5 5 0 0 0-7.1-.1l-2 2A5 5 0 0 0 12 20l1.1-1.1" /></>,
    close: <path d="m6 6 12 12M18 6 6 18" />,
    menu: <path d="M4 7h16M4 12h16M4 17h16" />,
    arrow: <path d="m9 18 6-6-6-6" />,
  }
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>
}

function iconFor(page: Page) {
  return page === 'Início' ? 'home' : page === 'LinKiller' ? 'scan' : page === 'Histórico' ? 'history' : 'bell'
}

export default function LinkGuardApp() {
  const [page, setPage] = useState<Page>('Início')
  const [url, setUrl] = useState('')
  const [result, setResult] = useState<Analysis | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [records, setRecords] = useState<RecordItem[]>([])
  const [alerts, setAlerts] = useState<AppAlert[]>([])
  const [visibleAlert, setVisibleAlert] = useState<AppAlert | null>(null)
  const [notificationsEnabled, setNotificationsEnabled] = useState(false)
  const [notificationPermission, setNotificationPermission] = useState<NotificationPermission | 'unsupported'>(() => typeof Notification === 'undefined' ? 'unsupported' : Notification.permission)
  const [screenScanning, setScreenScanning] = useState(false)
  const [screenMessage, setScreenMessage] = useState('')
  const [menuOpen, setMenuOpen] = useState(false)
  const [protection, setProtection] = useState(true)
  const [assistant, setAssistant] = useState(true)
  const [agentMode, setAgentMode] = useState(false)
  const [orbOpen, setOrbOpen] = useState(false)
  const [orbAnimating, setOrbAnimating] = useState(false)
  const [orb, setOrb] = useState({ x: 0, y: 0 })
  const orbRef = useRef<HTMLDivElement>(null)
  const animationTimer = useRef<ReturnType<typeof setTimeout> | null>(null)
  const alertTimer = useRef<ReturnType<typeof setTimeout> | null>(null)
  const drag = useRef({ x: 0, y: 0, ox: 0, oy: 0, nx: 0, ny: 0, moved: false })

  const alertCount = alerts.length
  const suspiciousCount = records.filter((item) => !item.safe).length
  const greeting = useMemo(() => new Date().getHours() < 12 ? 'Bom dia' : new Date().getHours() < 18 ? 'Boa tarde' : 'Boa noite', [])

  useEffect(() => {
    const favicon = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (!favicon) return
    const original = favicon.dataset.baseIcon ?? favicon.href
    favicon.dataset.baseIcon = original
    favicon.href = agentMode ? '/linkkiller/app-agent.png' : original
  }, [agentMode])

  useEffect(() => () => {
    if (animationTimer.current) clearTimeout(animationTimer.current)
    if (alertTimer.current) clearTimeout(alertTimer.current)
  }, [])

  function publishAlert(analysis: Analysis) {
    const labels = {
      trusted: { title: 'Link confiável', message: 'As verificações técnicas não encontraram sinais de ameaça.' },
      suspicious: { title: 'Link suspeito', message: 'Foram encontradas inconsistências que exigem atenção.' },
      fraud: { title: 'Fraude detectada', message: 'Não acesse nem compartilhe este endereço.' },
    }
    const content = labels[analysis.verdict]
    const alert = { id: Date.now(), hostname: analysis.hostname, verdict: analysis.verdict, title: content.title, message: content.message, date: new Date() }
    setAlerts((current) => [alert, ...current])
    setVisibleAlert(alert)
    if (alertTimer.current) clearTimeout(alertTimer.current)
    alertTimer.current = setTimeout(() => setVisibleAlert(null), 6500)

    if (notificationsEnabled && typeof Notification !== 'undefined' && Notification.permission === 'granted') {
      new Notification(`LinKiller · ${content.title}`, {
        body: `${analysis.hostname}\n${content.message}`,
        icon: agentMode ? '/linkkiller/app-agent.png' : '/linkkiller/agent-base.png',
        tag: `linkkiller-${analysis.hostname}`,
      })
    }
  }

  async function performScan(value: string) {
    if (!value.trim()) return null
    setLoading(true)
    setError('')
    setResult(null)
    const response = await scanLink(value)
    if (response.ok) {
      setResult(response.analysis)
      setRecords((current) => [{ ...response.analysis, id: Date.now(), date: new Date() }, ...current])
      publishAlert(response.analysis)
      setLoading(false)
      return response.analysis
    } else {
      setError(response.error)
    }
    setLoading(false)
    return null
  }

  async function handleScan(event: FormEvent) {
    event.preventDefault()
    await performScan(url)
  }

  function changeProtection(enabled: boolean) {
    setProtection(enabled)
    setAssistant(enabled)
    if (!enabled) {
      setOrbOpen(false)
    }
  }

  function changeAgent(enabled: boolean) {
    setAssistant(enabled)
    if (enabled) setProtection(true)
    if (!enabled) setOrbOpen(false)
  }

  async function changeNotifications(enabled: boolean) {
    if (!enabled) {
      setNotificationsEnabled(false)
      return
    }
    if (typeof Notification === 'undefined') {
      setNotificationPermission('unsupported')
      return
    }
    const permission = await Notification.requestPermission()
    setNotificationPermission(permission)
    setNotificationsEnabled(permission === 'granted')
  }

  function goTo(next: Page) {
    setPage(next)
    setMenuOpen(false)
    if (next === 'LinKiller') setTimeout(() => document.querySelector<HTMLInputElement>('#url')?.focus(), 50)
  }

  function changeAgentMode(enabled: boolean) {
    setAgentMode(enabled)
    if (enabled) changeAgent(true)
  }

  async function analyzeVisibleScreen() {
    setScreenScanning(true)
    setScreenMessage('')
    const candidates = new Set<string>()
    document.querySelectorAll<HTMLAnchorElement>('a[href^="http"]').forEach((link) => candidates.add(link.href))
    const selected = window.getSelection()?.toString() ?? ''
    selected.match(/https?:\/\/[^\s<>"')]+/gi)?.forEach((link) => candidates.add(link))

    const Detector = (globalThis as unknown as { BarcodeDetector?: new (options: { formats: string[] }) => { detect: (source: CanvasImageSource) => Promise<{ rawValue?: string }[]> } }).BarcodeDetector
    if (Detector && navigator.mediaDevices?.getDisplayMedia) {
      let stream: MediaStream | null = null
      try {
        stream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false })
        const video = document.createElement('video')
        video.srcObject = stream
        video.muted = true
        await video.play()
        await new Promise((resolve) => setTimeout(resolve, 300))
        const canvas = document.createElement('canvas')
        canvas.width = video.videoWidth
        canvas.height = video.videoHeight
        canvas.getContext('2d')?.drawImage(video, 0, 0)
        const codes = await new Detector({ formats: ['qr_code'] }).detect(canvas)
        codes.forEach(({ rawValue }) => {
          if (rawValue?.startsWith('http')) candidates.add(rawValue)
        })
      } catch {
        setScreenMessage('A captura foi cancelada. Você ainda pode selecionar um link visível e tentar novamente.')
      } finally {
        stream?.getTracks().forEach((track) => track.stop())
      }
    }

    const links = [...candidates].slice(0, 5)
    if (!links.length) {
      setScreenMessage('Nenhum link ou QR code foi encontrado na tela autorizada.')
    } else {
      for (const candidate of links) await performScan(candidate)
      setScreenMessage(`${links.length} link${links.length > 1 ? 's' : ''} analisado${links.length > 1 ? 's' : ''} na tela.`)
    }
    setScreenScanning(false)
  }

  function dragStart(event: PointerEvent<HTMLButtonElement>) {
    event.currentTarget.setPointerCapture(event.pointerId)
    event.currentTarget.classList.add('agent-orb-dragging')
    drag.current = { x: event.clientX, y: event.clientY, ox: orb.x, oy: orb.y, nx: orb.x, ny: orb.y, moved: false }
  }

  function dragMove(event: PointerEvent<HTMLButtonElement>) {
    if (!event.currentTarget.hasPointerCapture(event.pointerId)) return
    const dx = event.clientX - drag.current.x
    const dy = event.clientY - drag.current.y
    if (Math.abs(dx) + Math.abs(dy) > 5) drag.current.moved = true
    drag.current.nx = Math.min(0, Math.max(-window.innerWidth + 84, drag.current.ox + dx))
    drag.current.ny = Math.min(0, Math.max(-window.innerHeight + 150, drag.current.oy + dy))
    if (orbRef.current) orbRef.current.style.transform = `translate3d(${drag.current.nx}px, ${drag.current.ny}px, 0)`
  }

  function dragEnd(event: PointerEvent<HTMLButtonElement>) {
    event.currentTarget.classList.remove('agent-orb-dragging')
    if (event.currentTarget.hasPointerCapture(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId)
    if (drag.current.moved) setOrb({ x: drag.current.nx, y: drag.current.ny })
  }

  function handleOrbClick() {
    if (drag.current.moved) {
      drag.current.moved = false
      return
    }
    setOrbAnimating(false)
    requestAnimationFrame(() => {
      setOrbAnimating(true)
      if (animationTimer.current) clearTimeout(animationTimer.current)
      animationTimer.current = setTimeout(() => setOrbAnimating(false), 560)
    })
    setOrbOpen((open) => !open)
  }

  return (
    <div className={`min-h-screen bg-[#f4f8f8] text-[#17343d] transition-colors duration-300 ${agentMode ? 'agent-mode' : ''}`}>
      <aside className={`fixed inset-y-0 left-0 z-50 flex w-64 flex-col border-r border-[#e0e9e9] bg-white p-5 transition-transform lg:translate-x-0 ${menuOpen ? 'translate-x-0 shadow-2xl' : '-translate-x-full'}`}>
        <div className="flex items-center gap-3 px-2 py-2 text-xl font-bold">
          {agentMode
            ? <span className="relative size-10 overflow-hidden rounded-xl border border-white/20"><Image src="/linkkiller/app-agent.png" alt="Ícone LinkGuard no Modo Agente" fill sizes="40px" className="object-cover" /></span>
            : <span className="grid size-10 place-items-center rounded-xl bg-[#087d78] text-white"><Icon name="shield" /></span>}
          LinkGuard
        </div>
        <button className="absolute right-4 top-7 lg:hidden" onClick={() => setMenuOpen(false)} aria-label="Fechar menu"><Icon name="close" /></button>
        <nav className="mt-10 space-y-1">
          <p className="mb-3 px-3 text-[10px] font-bold tracking-[.16em] text-slate-400">MENU</p>
          {nav.map((item) => <button key={item} onClick={() => goTo(item)} className={`flex h-12 w-full items-center gap-3 rounded-xl px-3 text-sm ${page === item ? 'nav-active bg-[#e7f4f2] font-semibold text-[#087d78]' : 'text-slate-500 hover:bg-slate-50'}`}><Icon name={iconFor(item)} /><span>{item}</span>{item === 'Alertas' && alertCount > 0 && <b className="ml-auto grid min-w-5 place-items-center rounded-full bg-red-500 px-1.5 py-0.5 text-[9px] text-white">{alertCount}</b>}</button>)}
        </nav>
        <div className="mt-auto space-y-3">
          <button onClick={() => goTo('Configurações')} className="flex h-12 w-full items-center gap-3 rounded-xl px-3 text-sm text-slate-500 hover:bg-slate-50"><Icon name="settings" />Configurações</button>
          <button onClick={() => goTo('Ajuda')} className="flex w-full items-center gap-3 rounded-xl bg-[#f1f7f6] p-4 text-left text-xs text-slate-600"><span className="grid size-8 place-items-center rounded-lg bg-white text-[#087d78]"><Icon name="help" size={18} /></span><span><b className="block text-[#29464d]">Precisa de ajuda?</b>Identifique golpes e fraudes</span></button>
          <div className="flex items-center gap-3 border-t border-slate-100 px-2 pt-4"><span className="grid size-9 place-items-center rounded-full bg-[#d9efed] text-xs font-bold text-[#176661]">AS</span><span className="text-xs"><b className="block">Amanda Silva</b><span className="text-slate-400">Conta protegida</span></span></div>
        </div>
      </aside>

      {menuOpen && <button className="fixed inset-0 z-40 bg-slate-900/30 lg:hidden" onClick={() => setMenuOpen(false)} aria-label="Fechar menu" />}

      <main className="min-h-screen lg:ml-64">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between border-b border-[#e0e9e9] bg-white/95 px-4 backdrop-blur lg:justify-end lg:px-8">
          <button className="lg:hidden" onClick={() => setMenuOpen(true)} aria-label="Abrir menu"><Icon name="menu" /></button>
          <div className="flex items-center gap-2 font-bold lg:hidden">
            {agentMode
              ? <span className="relative size-8 overflow-hidden rounded-lg"><Image src="/linkkiller/app-agent.png" alt="" fill sizes="32px" className="object-cover" /></span>
              : <span className="grid size-8 place-items-center rounded-lg bg-[#087d78] text-white"><Icon name="shield" size={17} /></span>}
            LinkGuard
          </div>
          <button onClick={() => goTo('Alertas')} className="relative text-slate-500" aria-label="Alertas"><Icon name="bell" />{alertCount > 0 && <span className="absolute -right-2 -top-2 grid min-w-4 place-items-center rounded-full bg-red-500 px-1 text-[8px] text-white">{alertCount}</span>}</button>
        </header>

        <div className="mx-auto max-w-6xl p-4 pb-16 sm:p-7 lg:p-10">
          {page === 'Início' && <>
            <div className="mb-7"><p className="mb-2 text-[10px] font-bold tracking-[.16em] text-[#087d78]">PAINEL DE SEGURANÇA</p><h1 className="text-3xl font-bold tracking-tight">{greeting}, Amanda.</h1><p className="mt-1 text-sm text-slate-500">Analise links antes de acessar, compartilhar ou informar seus dados.</p></div>

            <section className="mb-5 flex flex-col gap-6 rounded-2xl border border-[#cfe6e3] bg-[#e9f5f3] p-6 sm:flex-row sm:items-center sm:p-8">
              <span className="grid size-20 shrink-0 place-items-center rounded-3xl bg-[#087d78] text-white shadow-lg shadow-teal-900/15"><Icon name="shield" size={40} /></span>
              <div className="flex-1"><p className="text-[10px] font-bold tracking-widest text-[#087d78]">{protection ? 'PROTEÇÃO ATIVA' : 'PROTEÇÃO PAUSADA'}</p><h2 className="mt-2 text-2xl font-bold">{protection ? 'Você está protegido' : 'Ative sua proteção'}</h2><p className="mt-1 max-w-2xl text-xs leading-5 text-slate-600">Análise local no servidor com detecção de Unicode, Punycode, typosquatting, imitação de marcas e base interna de ameaças.</p></div>
              <label className="flex items-center gap-3 text-xs"><span>{protection ? 'Ligada' : 'Pausada'}</span><input type="checkbox" className="peer sr-only" checked={protection} onChange={(e) => changeProtection(e.target.checked)} /><span className="h-6 w-11 rounded-full bg-slate-300 p-1 after:block after:size-4 after:rounded-full after:bg-white after:transition peer-checked:bg-[#087d78] peer-checked:after:translate-x-5" /></label>
            </section>

            <div className="grid gap-5 lg:grid-cols-[1.15fr_.85fr]">
              <section className="rounded-2xl border border-[#e0e9e9] bg-white p-5 sm:p-7">
                <div className="mb-6 flex items-center gap-3"><span className="grid size-11 place-items-center rounded-xl bg-[#e7f4f2] text-[#087d78]"><Icon name="scan" /></span><div><h2 className="font-bold">Verificar um link</h2><p className="text-xs text-slate-400">A análise acontece no servidor, sem API externa.</p></div></div>
                <form onSubmit={handleScan}>
                  <label htmlFor="url" className="mb-2 block text-xs font-semibold text-slate-600">Endereço ou hiperlink</label>
                  <div className="flex h-12 items-center gap-2 rounded-xl border border-slate-200 px-3 focus-within:border-[#4daaa5] focus-within:ring-4 focus-within:ring-teal-50"><Icon name="link" size={18} /><input id="url" value={url} onChange={(e) => { setUrl(e.target.value); setResult(null); setError('') }} className="min-w-0 flex-1 bg-transparent text-sm outline-none" placeholder="https://exemplo.com.br" /><button type="button" onClick={() => setUrl('')} className="text-slate-400"><Icon name="close" size={16} /></button></div>
                  <button disabled={loading || !url.trim()} className="mt-3 flex h-12 w-full items-center justify-center gap-2 rounded-xl bg-[#087d78] text-sm font-semibold text-white disabled:opacity-50">{loading ? <span className="size-4 animate-spin rounded-full border-2 border-white/30 border-t-white" /> : <Icon name="scan" size={18} />}{loading ? 'Analisando profundamente...' : 'Analisar link'}</button>
                </form>
                {error && <div className="mt-4 rounded-xl bg-red-50 p-4 text-xs text-red-700">{error}</div>}
                {result && <ResultCard result={result} />}
              </section>

              <section className="rounded-2xl border border-[#e0e9e9] bg-white p-5 sm:p-7">
                <div className="mb-4 flex items-center justify-between"><div><h2 className="font-bold">Atividade recente</h2><p className="text-xs text-slate-400">Resultados desta sessão</p></div><button onClick={() => goTo('Histórico')} className="text-xs font-semibold text-[#087d78]">Ver tudo</button></div>
                {records.length ? <div>{records.slice(0, 4).map((item) => <RecordRow key={item.id} item={item} />)}</div> : <Empty title="Nenhum link analisado" text="Os resultados aparecerão aqui." />}
              </section>
            </div>
          </>}

          {page === 'LinKiller' && <LinKillerPage agentEnabled={assistant} setAgentEnabled={changeAgent} agentMode={agentMode} setAgentMode={changeAgentMode} url={url} setUrl={(value) => { setUrl(value); setResult(null); setError('') }} loading={loading} result={result} error={error} handleScan={handleScan} />}
          {page === 'Histórico' && <ListPage title="Histórico de análises" text="Todos os links verificados nesta sessão." records={records} />}
          {page === 'Alertas' && <AlertsPage alerts={alerts} enabled={notificationsEnabled} permission={notificationPermission} onToggle={changeNotifications} />}
          {page === 'Ajuda' && <HelpPage />}
          {page === 'Configurações' && <Settings protection={protection} setProtection={changeProtection} assistant={assistant} setAssistant={changeAgent} agentMode={agentMode} setAgentMode={changeAgentMode} />}
        </div>
      </main>

      {assistant && <div ref={orbRef} className="fixed bottom-6 right-4 z-50 will-change-transform sm:right-6" style={{ transform: `translate3d(${orb.x}px, ${orb.y}px, 0)` }}>
        {orbOpen && <div className={`agent-popover absolute w-80 rounded-2xl border border-slate-200 bg-white p-4 shadow-2xl ${orb.x < -window.innerWidth / 2 ? 'left-20' : 'right-20'} ${orb.y < -window.innerHeight / 2 ? 'top-0' : 'bottom-0'}`}>
          <p className="text-[9px] font-bold tracking-widest text-[#087d78]">LINKILLER</p>
          <h3 className="mt-1 text-sm font-bold">{agentMode ? 'Agente em modo tático' : 'Proteção rápida ativa'}</h3>
          <form onSubmit={handleScan} className="mt-4 flex gap-2"><input value={url} onChange={(event) => { setUrl(event.target.value); setResult(null) }} className="min-w-0 flex-1 rounded-lg border border-slate-200 bg-transparent px-3 text-[11px] outline-none" placeholder="Cole um link" /><button disabled={loading || !url.trim()} className="rounded-lg bg-[#087d78] px-3 py-2 text-[10px] font-bold text-white disabled:opacity-50">{loading ? '...' : 'Analisar'}</button></form>
          {result && <div className={`mt-2 rounded-lg p-2 text-[10px] font-semibold ${result.verdict === 'trusted' ? 'bg-emerald-50 text-emerald-700' : result.verdict === 'fraud' ? 'bg-red-50 text-red-700' : 'bg-amber-50 text-amber-700'}`}>{result.verdict === 'trusted' ? 'Confiável' : result.verdict === 'fraud' ? 'Fraude detectada' : 'Link suspeito'} · risco {result.riskScore}/100</div>}
          <button onClick={analyzeVisibleScreen} disabled={screenScanning} className="mt-2 flex w-full items-center gap-2 rounded-xl bg-[#e8f5f2] p-3 text-xs font-semibold text-[#087d78]"><Icon name="scan" size={18} />{screenScanning ? 'Analisando tela autorizada...' : 'Analisar links e QR codes da tela'}</button>
          {screenMessage && <p className="mt-2 text-[9px] leading-4 text-slate-500">{screenMessage}</p>}
          <button onClick={() => { setOrbOpen(false); goTo('LinKiller') }} className="mt-1 flex w-full items-center gap-2 rounded-xl p-3 text-xs font-semibold text-slate-600"><Icon name="arrow" size={18} />Abrir central LinKiller</button>
          <button onClick={() => changeAgent(false)} className="mt-1 w-full rounded-xl p-3 text-left text-xs text-red-600">Desligar LinKiller</button>
        </div>}
        <button onPointerDown={dragStart} onPointerMove={dragMove} onPointerUp={dragEnd} onPointerCancel={dragEnd} onClick={handleOrbClick} className={`agent-orb relative grid size-16 touch-none place-items-center overflow-hidden rounded-full border-4 border-white bg-black shadow-xl ${agentMode ? 'agent-orb-active' : 'agent-orb-base'} ${orbAnimating ? 'agent-orb-click' : ''}`} aria-label="Mover ou abrir agente LinKiller">
          <Image src={agentMode ? '/linkkiller/agent-dark.png' : '/linkkiller/agent-base.png'} alt={agentMode ? 'Agente LinKiller em modo tático' : 'Agente LinKiller'} fill sizes="64px" className="object-cover" priority />
        </button>
      </div>}

      {visibleAlert && <button onClick={() => { goTo('Alertas'); setVisibleAlert(null) }} className={`fixed right-4 top-20 z-[70] w-[min(360px,calc(100vw-32px))] rounded-2xl border bg-white p-4 text-left shadow-2xl ${visibleAlert.verdict === 'fraud' ? 'border-red-200' : visibleAlert.verdict === 'suspicious' ? 'border-amber-200' : 'border-emerald-200'}`}><div className="flex gap-3"><span className={`grid size-10 shrink-0 place-items-center rounded-xl ${visibleAlert.verdict === 'fraud' ? 'bg-red-50 text-red-600' : visibleAlert.verdict === 'suspicious' ? 'bg-amber-50 text-amber-600' : 'bg-emerald-50 text-emerald-600'}`}><Icon name={visibleAlert.verdict === 'trusted' ? 'check' : 'alert'} /></span><span><b className="block text-sm">{visibleAlert.title}</b><span className="mt-0.5 block text-[10px] text-slate-500">{visibleAlert.hostname} · {visibleAlert.message}</span></span></div></button>}
    </div>
  )
}

function LinKillerPage({
  agentEnabled,
  setAgentEnabled,
  agentMode,
  setAgentMode,
  url,
  setUrl,
  loading,
  result,
  error,
  handleScan,
}: {
  agentEnabled: boolean
  setAgentEnabled: (value: boolean) => void
  agentMode: boolean
  setAgentMode: (value: boolean) => void
  url: string
  setUrl: (value: string) => void
  loading: boolean
  result: Analysis | null
  error: string
  handleScan: (event: FormEvent) => void
}) {
  return (
    <>
      <p className="text-[10px] font-bold tracking-[.16em] text-[#087d78]">AGENTE DE PROTEÇÃO</p>
      <h1 className="mt-2 text-3xl font-bold">LinKiller</h1>
      <p className="mt-1 max-w-2xl text-sm text-slate-500">Seu agente flutuante para analisar endereços suspeitos sem interromper a navegação.</p>

      <section className="linkkiller-hero mt-7 overflow-hidden rounded-3xl border border-[#cfe6e3] bg-[#e9f5f3]">
        <div className="grid items-center gap-7 p-6 sm:p-8 lg:grid-cols-[1fr_300px]">
          <div>
            <span className={`inline-flex items-center gap-2 rounded-full px-3 py-1.5 text-[10px] font-bold ${agentEnabled ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-200 text-slate-600'}`}><i className={`size-2 rounded-full ${agentEnabled ? 'bg-emerald-500' : 'bg-slate-400'}`} />{agentEnabled ? 'AGENTE ATIVO' : 'AGENTE DESLIGADO'}</span>
            <h2 className="mt-4 text-2xl font-bold">{agentEnabled ? 'LinKiller está na sua tela' : 'Ative seu agente LinKiller'}</h2>
            <p className="mt-2 max-w-xl text-xs leading-5 text-slate-600">Quando ligado, o ícone flutuante pode ser arrastado livremente. Clique nele para abrir ações rápidas ou volte aqui para ajustar o modo visual.</p>
            <button onClick={() => setAgentEnabled(!agentEnabled)} className={`mt-6 inline-flex h-11 items-center gap-2 rounded-xl px-5 text-sm font-bold text-white ${agentEnabled ? 'bg-slate-700 hover:bg-slate-800' : 'bg-[#087d78] hover:bg-[#066b67]'}`}><Icon name={agentEnabled ? 'close' : 'scan'} size={18} />{agentEnabled ? 'Desligar LinKiller' : 'Ligar LinKiller'}</button>
          </div>
          <div className={`agent-preview relative mx-auto size-56 overflow-hidden rounded-full border-4 ${agentMode ? 'agent-preview-active border-zinc-600' : 'border-white shadow-2xl shadow-emerald-900/20'}`}>
            <Image src={agentMode ? '/linkkiller/agent-dark.png' : '/linkkiller/agent-base.png'} alt="Visual do agente LinKiller" fill sizes="224px" className="object-cover" priority />
          </div>
        </div>
      </section>

      <div className="mt-5 grid gap-5 lg:grid-cols-2">
        <section className="rounded-2xl border border-slate-200 bg-white p-6">
          <div className="flex items-start justify-between gap-4">
            <div><p className="text-[9px] font-bold tracking-widest text-[#087d78]">APARÊNCIA</p><h2 className="mt-1 text-lg font-bold">Modo Agente</h2><p className="mt-2 text-xs leading-5 text-slate-500">Transforma o aplicativo para preto e cinza, troca o ícone principal e intensifica a iluminação do agente.</p></div>
            <label className="shrink-0"><input type="checkbox" className="peer sr-only" checked={agentMode} onChange={(event) => setAgentMode(event.target.checked)} /><span className="block h-7 w-12 rounded-full bg-slate-300 p-1 after:block after:size-5 after:rounded-full after:bg-white after:transition peer-checked:bg-zinc-800 peer-checked:after:translate-x-5" /></label>
          </div>
          <div className="mt-5 grid grid-cols-2 gap-3">
            <button onClick={() => setAgentMode(false)} className={`rounded-xl border p-3 text-left ${!agentMode ? 'border-[#087d78] bg-[#eaf5f3]' : 'border-slate-200'}`}><span className="mb-3 block h-12 rounded-lg bg-gradient-to-r from-[#087d78] to-[#17343d]" /><b className="text-xs">Tema base</b><small className="mt-1 block text-[9px] text-slate-500">Verde e preto</small></button>
            <button onClick={() => setAgentMode(true)} className={`rounded-xl border p-3 text-left ${agentMode ? 'border-zinc-500 bg-zinc-900 text-white' : 'border-slate-200'}`}><span className="mb-3 block h-12 rounded-lg bg-gradient-to-r from-black to-zinc-500" /><b className="text-xs">Modo Agente</b><small className="mt-1 block text-[9px] text-slate-500">Preto e cinza</small></button>
          </div>
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-6">
          <div className="mb-5 flex items-center gap-3"><span className="grid size-10 place-items-center rounded-xl bg-[#e7f4f2] text-[#087d78]"><Icon name="link" /></span><div><h2 className="font-bold">Teste rápido</h2><p className="text-xs text-slate-400">Use o mesmo motor de segurança do LinKiller.</p></div></div>
          <form onSubmit={handleScan}>
            <div className="flex h-12 items-center gap-2 rounded-xl border border-slate-200 px-3 focus-within:border-[#4daaa5]"><input id="url" value={url} onChange={(event) => setUrl(event.target.value)} className="min-w-0 flex-1 bg-transparent text-sm outline-none" placeholder="Cole um endereço suspeito" /><button disabled={loading || !url.trim()} className="rounded-lg bg-[#087d78] px-4 py-2 text-xs font-bold text-white disabled:opacity-50">{loading ? 'Analisando...' : 'Testar'}</button></div>
          </form>
          {error && <p className="mt-3 rounded-lg bg-red-50 p-3 text-xs text-red-700">{error}</p>}
          {result && <ResultCard result={result} />}
        </section>
      </div>
    </>
  )
}

function ResultCard({ result }: { result: Analysis }) {
  const status = result.verdict === 'trusted'
    ? { label: 'Confiável', description: 'A reputação local e as verificações disponíveis não encontraram ocorrências.', classes: 'border-emerald-200 bg-emerald-50 text-emerald-800' }
    : result.verdict === 'fraud'
      ? { label: 'Fraude', description: 'Há evidências fortes de phishing, typosquatting ou ameaça confirmada.', classes: 'border-red-200 bg-red-50 text-red-800' }
      : { label: 'Suspeito', description: 'O domínio apresenta inconsistências e deve ser tratado com cautela.', classes: 'border-amber-200 bg-amber-50 text-amber-800' }
  return <div className={`mt-4 rounded-xl border p-4 ${status.classes}`}>
    <div className="flex items-start gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-full bg-white"><Icon name={result.verdict === 'trusted' ? 'check' : 'alert'} size={19} /></span><div className="min-w-0 flex-1"><div className="flex flex-wrap items-center justify-between gap-2"><strong className="text-sm">{status.label}</strong><span className="rounded-md bg-white/80 px-2 py-1 text-[9px] font-bold uppercase">Risco {result.riskLevel} · {result.riskScore}/100</span></div><p className="mt-1 text-[10px] opacity-80">{status.description}</p><p className="mt-1 break-all text-[9px] opacity-65">Domínio: {result.hostname} · DNS {result.network.dnsResolved ? 'válido' : 'não validado'} · TLS {result.network.tlsValid ? 'válido' : 'não validado'} · {result.network.redirects} redirecionamento(s)</p></div></div>
    {result.reasons.length > 0 ? <ul className="mt-3 space-y-2 border-t border-current/10 pt-3">{result.reasons.map((reason) => <li key={reason.code} className="flex gap-2 text-[11px] leading-4"><span className="mt-1 size-1.5 shrink-0 rounded-full bg-current" />{reason.message}</li>)}</ul> : <p className="mt-3 text-[11px]">Nenhum sinal técnico de fraude foi encontrado pelas verificações locais.</p>}
  </div>
}

function RecordRow({ item }: { item: RecordItem }) {
  const appearance = item.verdict === 'trusted' ? 'bg-emerald-50 text-emerald-700' : item.verdict === 'fraud' ? 'bg-red-50 text-red-700' : 'bg-amber-50 text-amber-700'
  return <div className="flex items-center gap-3 border-b border-slate-100 py-4 last:border-0"><span className={`grid size-9 shrink-0 place-items-center rounded-xl ${appearance}`}><Icon name={item.verdict === 'trusted' ? 'check' : 'alert'} size={17} /></span><div className="min-w-0 flex-1"><p className="truncate text-xs font-semibold">{item.hostname}</p><p className="mt-0.5 text-[9px] text-slate-400">{item.date.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}</p></div><span className={`rounded-md px-2 py-1 text-[9px] font-bold ${appearance}`}>{item.verdict === 'trusted' ? 'CONFIÁVEL' : item.verdict === 'fraud' ? 'FRAUDE' : 'SUSPEITO'}</span></div>
}

function ListPage({ title, text, records }: { title: string; text: string; records: RecordItem[] }) {
  return <><p className="text-[10px] font-bold tracking-[.16em] text-[#087d78]">SEGURANÇA</p><h1 className="mt-2 text-3xl font-bold">{title}</h1><p className="mt-1 text-sm text-slate-500">{text}</p><section className="mt-7 rounded-2xl border border-slate-200 bg-white px-5">{records.length ? records.map((item) => <RecordRow key={item.id} item={item} />) : <Empty title="Nenhum registro ainda" text="Faça sua primeira análise para preencher esta lista." />}</section></>
}

function Empty({ title, text }: { title: string; text: string }) {
  return <div className="flex min-h-48 flex-col items-center justify-center text-center"><span className="mb-3 grid size-12 place-items-center rounded-2xl bg-[#edf6f5] text-[#087d78]"><Icon name="history" /></span><b className="text-sm">{title}</b><p className="mt-1 text-xs text-slate-400">{text}</p></div>
}

function AlertsPage({ alerts, enabled, permission, onToggle }: { alerts: AppAlert[]; enabled: boolean; permission: NotificationPermission | 'unsupported'; onToggle: (enabled: boolean) => void | Promise<void> }) {
  const permissionText = permission === 'granted' ? 'Permissão concedida' : permission === 'denied' ? 'Permissão bloqueada no navegador' : permission === 'unsupported' ? 'Não disponível neste navegador' : 'Aguardando sua autorização'
  return <>
    <p className="text-[10px] font-bold tracking-[.16em] text-[#087d78]">CENTRAL DE ALERTAS</p>
    <h1 className="mt-2 text-3xl font-bold">Notificações de segurança</h1>
    <p className="mt-1 max-w-2xl text-sm text-slate-500">Receba o resultado das análises dentro do aplicativo e também pelas notificações do seu dispositivo.</p>
    <section className="mt-7 flex flex-col gap-5 rounded-2xl border border-[#cfe6e3] bg-[#e9f5f3] p-6 sm:flex-row sm:items-center">
      <span className="grid size-14 shrink-0 place-items-center rounded-2xl bg-[#087d78] text-white"><Icon name="bell" size={25} /></span>
      <div className="flex-1"><h2 className="font-bold">Alertas fora do aplicativo</h2><p className="mt-1 text-xs leading-5 text-slate-500">{permissionText}. Quando ativo, cada análise concluída gera uma notificação com o resultado.</p></div>
      <label className="flex items-center gap-3 text-xs font-semibold"><span>{enabled ? 'Ativados' : 'Desativados'}</span><input type="checkbox" className="peer sr-only" checked={enabled} disabled={permission === 'denied' || permission === 'unsupported'} onChange={(event) => void onToggle(event.target.checked)} /><span className="h-7 w-12 rounded-full bg-slate-300 p-1 after:block after:size-5 after:rounded-full after:bg-white after:transition peer-checked:bg-[#087d78] peer-checked:after:translate-x-5 peer-disabled:opacity-50" /></label>
    </section>
    <section className="mt-5 rounded-2xl border border-slate-200 bg-white px-5">
      <div className="border-b border-slate-100 py-5"><h2 className="font-bold">Alertas recentes</h2><p className="text-xs text-slate-400">Resultados comunicados durante esta sessão.</p></div>
      {alerts.length ? alerts.map((alert) => <div key={alert.id} className="flex gap-3 border-b border-slate-100 py-4 last:border-0"><span className={`grid size-9 shrink-0 place-items-center rounded-xl ${alert.verdict === 'fraud' ? 'bg-red-50 text-red-600' : alert.verdict === 'suspicious' ? 'bg-amber-50 text-amber-600' : 'bg-emerald-50 text-emerald-600'}`}><Icon name={alert.verdict === 'trusted' ? 'check' : 'alert'} size={17} /></span><div className="min-w-0 flex-1"><b className="text-xs">{alert.title}</b><p className="mt-1 truncate text-[10px] text-slate-500">{alert.hostname} · {alert.message}</p></div><time className="text-[9px] text-slate-400">{alert.date.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}</time></div>) : <Empty title="Nenhum alerta emitido" text="Analise um link para receber o primeiro resultado." />}
    </section>
  </>
}

function HelpPage() {
  const topics = [
    ['Caracteres camuflados', 'Letras sobrescritas, alfabetos misturados e símbolos podem parecer iguais a uma marca. Exemplo: ʷhatsapp.com não é um endereço digitado normalmente.'],
    ['HTTPS e cadeado', 'Sem HTTPS, seus dados podem viajar sem proteção. Mesmo com cadeado, confira se o domínio pertence realmente à empresa.'],
    ['Imitação de marcas', 'O nome de uma empresa no subdomínio não prova autenticidade: banco.login-plataforma.xyz continua pertencendo a plataforma.xyz.'],
    ['Typosquatting', 'Trocas como g00gle, paypaI ou whatsap usam números, letras semelhantes e pequenos erros para enganar.'],
    ['Urgência e ofertas', 'Bloqueios em poucas horas, prêmios inesperados e ofertas boas demais são gatilhos comuns em golpes.'],
    ['Hiperlinks enganosos', 'Passe o cursor sobre o link. O texto pode dizer uma coisa enquanto o endereço real aponta para outro domínio.'],
  ]
  return <><p className="text-[10px] font-bold tracking-[.16em] text-[#087d78]">CENTRAL DE AJUDA</p><h1 className="mt-2 text-3xl font-bold">Como identificar links suspeitos</h1><p className="mt-1 max-w-2xl text-sm text-slate-500">Na dúvida, não clique. Abra o aplicativo oficial ou digite o endereço conhecido diretamente no navegador.</p><div className="mt-7 grid gap-4 md:grid-cols-2">{topics.map(([title, text], index) => <article key={title} className="rounded-2xl border border-slate-200 bg-white p-6"><span className="text-[10px] font-bold text-[#087d78]">0{index + 1}</span><h2 className="mt-3 font-bold">{title}</h2><p className="mt-2 text-xs leading-5 text-slate-500">{text}</p></article>)}</div></>
}

function Settings({ protection, setProtection, assistant, setAssistant, agentMode, setAgentMode }: { protection: boolean; setProtection: (value: boolean) => void; assistant: boolean; setAssistant: (value: boolean) => void; agentMode: boolean; setAgentMode: (value: boolean) => void }) {
  return <><p className="text-[10px] font-bold tracking-[.16em] text-[#087d78]">PREFERÊNCIAS</p><h1 className="mt-2 text-3xl font-bold">Configurações</h1><p className="mt-1 text-sm text-slate-500">Ajuste os recursos de proteção do aplicativo.</p><section className="mt-7 divide-y divide-slate-100 rounded-2xl border border-slate-200 bg-white px-6"><Toggle title="Proteção em segundo plano" text="Mantém os recursos de segurança ativos." value={protection} setValue={setProtection} /><Toggle title="Agente LinKiller" text="Exibe a bolinha arrastável na tela." value={assistant} setValue={setAssistant} /><Toggle title="Modo Agente" text="Usa o tema preto e cinza e destaca o agente." value={agentMode} setValue={setAgentMode} /><div className="py-5"><b className="text-sm">Banco de ameaças</b><p className="mt-1 text-xs text-slate-400">Ativo · Indicadores administrados com segurança no Payload</p></div><div className="py-5"><b className="text-sm">Análise externa</b><p className="mt-1 text-xs text-slate-400">Desativada · Nenhuma API externa é utilizada</p></div></section></>
}

function Toggle({ title, text, value, setValue }: { title: string; text: string; value: boolean; setValue: (value: boolean) => void }) {
  return <label className="flex items-center gap-4 py-5"><span className="flex-1"><b className="block text-sm">{title}</b><span className="text-xs text-slate-400">{text}</span></span><input type="checkbox" className="peer sr-only" checked={value} onChange={(e) => setValue(e.target.checked)} /><span className="h-6 w-11 rounded-full bg-slate-300 p-1 after:block after:size-4 after:rounded-full after:bg-white after:transition peer-checked:bg-[#087d78] peer-checked:after:translate-x-5" /></label>
}