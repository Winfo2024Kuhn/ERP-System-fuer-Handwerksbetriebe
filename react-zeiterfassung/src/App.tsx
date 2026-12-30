import { Routes, Route, Navigate } from 'react-router-dom'
import { useState, useEffect, useRef, useCallback } from 'react'
import { abmeldungGemerkt, merkeAbmeldung, pruefeAnmeldung, vergissAbmeldung } from './auth/anmeldungPruefen'
import { codeAusAdresse } from './auth/codeAusAdresse'
import { LOGIN_RETRY_KEY, readLoginRetryAt, TokenLoginError, validateLoginToken } from './auth/mobileTransport'
import { useToast } from './components/ui/toast'
import SetupPage from './pages/SetupPage'

// ─── Cookie helpers (iOS PWA: localStorage gets cleared, cookies persist) ───
const COOKIE_NAME = 'ze_token'
const COOKIE_MITARBEITER = 'ze_mitarbeiter'
const COOKIE_MAX_AGE = 60 * 60 * 24 * 365 // 1 year

function setCookie(name: string, value: string) {
  const secure = location.protocol === 'https:' ? '; Secure' : ''
  document.cookie = `${name}=${encodeURIComponent(value)}; Max-Age=${COOKIE_MAX_AGE}; Path=/; SameSite=Strict${secure}`
}

function getCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'))
  return match ? decodeURIComponent(match[1]) : null
}

function deleteCookie(name: string) {
  document.cookie = `${name}=; Max-Age=0; Path=/; SameSite=Strict`
}

function saveAuth(token: string, mitarbeiterData: object) {
  localStorage.setItem('zeiterfassung_token', token)
  localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify(mitarbeiterData))
  setCookie(COOKIE_NAME, token)
  setCookie(COOKIE_MITARBEITER, JSON.stringify(mitarbeiterData))
}

function clearAuth() {
  localStorage.removeItem('zeiterfassung_token')
  localStorage.removeItem('zeiterfassung_mitarbeiter')
  deleteCookie(COOKIE_NAME)
  deleteCookie(COOKIE_MITARBEITER)
  leereGeraeteCaches()
}

/**
 * Baustellenfotos und API-Antworten sind personenbezogen. Nach dem Abmelden sollen sie
 * nicht im Service-Worker-Cache des (womöglich weitergegebenen) Diensthandys liegen
 * bleiben. Die Cache-Namen stammen aus sw.ts.
 */
function leereGeraeteCaches() {
  if (typeof caches === 'undefined') return
  for (const name of ['bilder-cache', 'api-cache']) {
    caches.delete(name).catch(() => undefined)
  }
}

function loadAuth(): { token: string; mitarbeiter: object } | null {
  // Try localStorage first, fall back to cookie (iOS PWA storage loss)
  let token = localStorage.getItem('zeiterfassung_token')
  let mitarbeiterStr = localStorage.getItem('zeiterfassung_mitarbeiter')

  if (!token || !mitarbeiterStr) {
    token = getCookie(COOKIE_NAME)
    mitarbeiterStr = getCookie(COOKIE_MITARBEITER)
    if (token && mitarbeiterStr) {
      // Restore localStorage from cookie
      localStorage.setItem('zeiterfassung_token', token)
      localStorage.setItem('zeiterfassung_mitarbeiter', mitarbeiterStr)
    }
  }

  if (!token || !mitarbeiterStr) return null
  try {
    return { token, mitarbeiter: JSON.parse(mitarbeiterStr) }
  } catch {
    return null
  }
}
import DashboardPage from './pages/DashboardPage'
import ZeiterfassungPage from './pages/ZeiterfassungPage'
import ProjektePage from './pages/ProjektePage'
import ProjektNotizenPage from './pages/ProjektNotizenPage'
import EinstellungenPage from './pages/EinstellungenPage'

import AnfragenPage from './pages/AnfragenPage'
import AnfrageNotizenPage from './pages/AnfrageNotizenPage'
import KundenPage from './pages/KundenPage'
import LieferantenPage from './pages/LieferantenPage'
import UrlaubsantragPage from './pages/UrlaubsantragPage'
import SaldenPage from './pages/SaldenPage'
import TagesbuchungenPage from './pages/TagesbuchungenPage'
import LieferantReklamationCreatePage from './pages/LieferantReklamationCreatePage'
import { LieferantReklamationenPage } from './pages/LieferantReklamationenPage'
import LieferantLieferscheinePage from './pages/LieferantLieferscheinePage'
import DokumenteScannenPage from './pages/DokumenteScannenPage'
import WareneingangPage from './pages/WareneingangPage'
import WareneingangKontrollePage from './pages/WareneingangKontrollePage'
import { ScanImHintergrund } from './features/dokumente-scannen/ScanImHintergrund'
import { WareneingangImHintergrund } from './features/wareneingang/WareneingangImHintergrund'
import BelegPositionenAuswahlPage from './pages/BelegPositionenAuswahlPage'
import MwstRechnerPage from './pages/MwstRechnerPage'
import { LieferantReklamationDetailPage } from './pages/LieferantReklamationDetailPage'
import KalenderPage from './pages/KalenderPage'
import TerminDetailPage from './pages/TerminDetailPage'
import { ABGLEICH_ANSTOSSEN_EVENT, OfflineService, speicherDauerhaftAnfordern, type SyncResult } from './services/OfflineService'
import { BUCHUNGEN_UEBERTRAGEN_NACHRICHT } from './services/buchungsWarteschlange'
import { starteBenachrichtigungenFallsErlaubt, stoppeBenachrichtigungsIntervall } from './services/notificationBootstrap'
import { NotificationService } from './services/NotificationService'

type SyncStatus = 'syncing' | 'done' | 'error'

function App() {
  const toast = useToast()
  const [isAuthenticated, setIsAuthenticated] = useState(false)
  // Server hat den gespeicherten Code abgelehnt: Hinweis auf der Einrichtungsseite.
  const [abgemeldet, setAbgemeldet] = useState(abmeldungGemerkt)
  const [mitarbeiter, setMitarbeiter] = useState<{ id: number; name: string; vorname?: string; nachname?: string } | null>(null)
  const [loading, setLoading] = useState(true)
  const [syncStatus, setSyncStatusState] = useState<SyncStatus>('syncing')
  // Zählt erfolgreiche Abgleiche. Seiten laden bei jeder Änderung neu – anders als
  // ein Wechsel 'done' → 'done' geht so kein Abgleich verloren.
  const [abgleichNummer, setAbgleichNummer] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const [retryAt, setRetryAt] = useState(readLoginRetryAt)
  const loginPending = useRef(false)
  const initialized = useRef(false)
  // Genau ein geplanter Abgleich nach einer Wartezeit (429), beim Abmelden verworfen.
  const abgleichNachWartezeit = useRef<number | null>(null)
  // Letzter Status als Ref, damit Heartbeat & Co. nie einen veralteten Wert sehen.
  const letzterSyncStatus = useRef<SyncStatus>('syncing')
  // Gemeinsamer laufender Abgleich: gleichzeitige Auslöser zählen nur einmal.
  const laufenderAbgleich = useRef<Promise<SyncResult> | null>(null)
  // Nachfassen nach dem online-Event (das oft kommt, bevor der Server erreichbar ist).
  const nachfassTimer = useRef<number[]>([])

  const setSyncStatus = useCallback((status: SyncStatus) => {
    letzterSyncStatus.current = status
    setSyncStatusState(status)
  }, [])

  const nachfassenAbbrechen = useCallback(() => {
    nachfassTimer.current.forEach(id => window.clearTimeout(id))
    nachfassTimer.current = []
  }, [])

  /**
   * Die eine Stelle, die abgleicht: online-Event, App wieder sichtbar, Heartbeat,
   * Anstoß nach einer eingereihten Buchung, Sync-Knopf und Anmeldung.
   */
  const abgleichen = useCallback((): Promise<SyncResult> => {
    if (laufenderAbgleich.current) return laufenderAbgleich.current
    const lauf = (async () => {
      setSyncStatus('syncing')
      const result = await OfflineService.syncAll()
      // If a 'start' entry was just synced, set a cooldown so loadActiveSession
      // won't kill the local session before the server confirms it via GET
      if (result.startSynced) {
        localStorage.setItem('zeiterfassung_start_synced_at', Date.now().toString())
      }
      setSyncStatus(result.success ? 'done' : 'error')
      if (result.success) setAbgleichNummer(n => n + 1)
      return result
    })().finally(() => {
      laufenderAbgleich.current = null
    })
    laufenderAbgleich.current = lauf
    return lauf
  }, [setSyncStatus])

  const initializeApp = async () => {
    // Code aus dem QR-Code-Link (#token=…, alte QR-Codes ?token=…) sofort aus der Adresse nehmen,
    // auch während einer Wartezeit oder wenn die Prüfung scheitert.
    const { code: urlToken, bereinigt } = codeAusAdresse(window.location.href)
    if (bereinigt !== null) window.history.replaceState(window.history.state, '', bereinigt)
    // Frühere Fassungen merkten Tagesdaten unter Schlüsseln mit dem Code; einmal wegräumen.
    void OfflineService.alteCodeSchluesselEntfernen().catch(err => console.warn('Alte Speicher-Schlüssel nicht entfernt', err))

    if (urlToken) {
      // Auto-login from QR code
      await validateAndStoreToken(urlToken)
    } else {
      // Check if already logged in (localStorage or cookie fallback for iOS PWA)
      const auth = loadAuth()

      if (auth) {
        try {
          setMitarbeiter(auth.mitarbeiter as { id: number; name: string; vorname?: string; nachname?: string })
          setIsAuthenticated(true)
          // Wartende Buchungen vor dem Aufräumen durch Android schützen
          void speicherDauerhaftAnfordern()
          // Sync all data on app start
          syncData()
          // Nur einrichten, wenn die Erlaubnis bereits vorliegt. Gefragt wird
          // ausschliesslich ueber die Einstellungsseite.
          starteBenachrichtigungenFallsErlaubt(auth.token)
        } catch {
          clearAuth()
        }
      }
    }
    setLoading(false)
  }

  const syncData = async () => {
    setSyncStatus('syncing')

    // Gilt der gespeicherte Code noch und ist der Mitarbeiter aktiv? (Code nur im Header)
    const token = localStorage.getItem('zeiterfassung_token')
    if (token) {
      const stand = await pruefeAnmeldung()
      if (stand.art === 'warten') {
        // Wartezeit gilt für die ganze Internetverbindung (z. B. Firmen-WLAN) und sagt nichts
        // über diesen Code: angemeldet bleiben, Buchungen bleiben gespeichert, später erneut abgleichen.
        setSyncStatus('error')
        toast.error(`Gerade zu viele Anfragen aus diesem Netz. Die App gleicht in ${stand.sekunden} Sekunden erneut ab.`)
        if (abgleichNachWartezeit.current !== null) window.clearTimeout(abgleichNachWartezeit.current)
        abgleichNachWartezeit.current = window.setTimeout(() => {
          abgleichNachWartezeit.current = null
          void syncData()
        }, stand.sekunden * 1000)
        return
      }
      if (stand.art === 'abgemeldet') {
        // Code im Büro ersetzt oder Mitarbeiter deaktiviert: abmelden und das klar sagen.
        handleLogout({ vomServer: true })
        return
      }
      // 'unbekannt' (offline, Serverfehler): keine Prüfung möglich, angemeldet bleiben.
    }

    const result = await abgleichen()

    // Check for appointment notifications after sync
    if (result.success && token) {
      NotificationService.loadAndCheck(token)
    }
  }

  const validateAndStoreToken = async (token: string) => {
    if (loginPending.current) return
    // eslint-disable-next-line react-hooks/purity -- läuft nur beim Anmelden (Effekt/QR-Scan), nicht beim Rendern
    if (Math.max(retryAt, readLoginRetryAt()) > Date.now()) {
      showLoginError(new TokenLoginError('Zu viele Anmeldeversuche. Bitte warte kurz.'))
      return
    }
    loginPending.current = true
    setError(null)
    try {
      const data = await validateLoginToken(token)
      await NotificationService.confirmValidatedTokenForSW(token)
      const mitarbeiterData = { id: data.id, name: `${data.vorname} ${data.nachname}`, vorname: data.vorname, nachname: data.nachname }
      saveAuth(token, mitarbeiterData)
      vergissAbmeldung()
      setAbgemeldet(false)
      sessionStorage.removeItem(LOGIN_RETRY_KEY)
      setRetryAt(0)
      setMitarbeiter(mitarbeiterData)
      setIsAuthenticated(true)
      void speicherDauerhaftAnfordern()
      await abgleichen()
      starteBenachrichtigungenFallsErlaubt(token)
    } catch (err) {
      showLoginError(err)
    } finally {
      loginPending.current = false
    }
  }

  const showLoginError = (err: unknown) => {
    if (err instanceof TokenLoginError && err.retryAfterSeconds > 0) {
      const until = Date.now() + err.retryAfterSeconds * 1000
      sessionStorage.setItem(LOGIN_RETRY_KEY, String(until))
      setRetryAt(until)
    }
    const message = err instanceof TokenLoginError ? err.message : 'Server nicht erreichbar. Bitte später erneut versuchen.'
    setError(message)
    toast.error(message)
  }

  /** `vomServer`: der Server hat den Code abgelehnt (nicht selbst abgemeldet). */
  const handleLogout = ({ vomServer = false }: { vomServer?: boolean } = {}) => {
    if (vomServer) merkeAbmeldung()
    else vergissAbmeldung()
    setAbgemeldet(vomServer)
    if (abgleichNachWartezeit.current !== null) {
      window.clearTimeout(abgleichNachWartezeit.current)
      abgleichNachWartezeit.current = null
    }
    nachfassenAbbrechen()
    stoppeBenachrichtigungsIntervall()
    clearAuth()
    setIsAuthenticated(false)
    setMitarbeiter(null)
  }

  useEffect(() => {
    if (initialized.current) return
    initialized.current = true
    initializeApp()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // === GLOBAL SYNC HANDLERS ===
  // Diese Handler sind auf App-Ebene, damit Sync auf ALLEN Seiten funktioniert
  useEffect(() => {
    const angemeldet = () => !!localStorage.getItem('zeiterfassung_token')

    const handleOnline = async () => {
      if (!angemeldet()) return
      console.log('🌐 App ist online -> Sync pending entries')
      nachfassenAbbrechen()
      const result = await abgleichen()
      if (result.success) return
      // Das online-Event kommt oft, bevor der Server wirklich erreichbar ist.
      for (const wartezeit of [3000, 10000]) {
        const id = window.setTimeout(() => {
          nachfassTimer.current = nachfassTimer.current.filter(t => t !== id)
          if (angemeldet() && letzterSyncStatus.current === 'error') void abgleichen()
        }, wartezeit)
        nachfassTimer.current.push(id)
      }
    }

    const handleVisibilityChange = async () => {
      // PWA: Wenn App aus dem Hintergrund kommt -> Sync
      if (document.visibilityState !== 'visible' || !angemeldet()) return
      console.log('👁️ App wurde wieder sichtbar -> Sync check')
      const pendingCount = await OfflineService.getPendingCount()
      if (pendingCount > 0 || letzterSyncStatus.current === 'error') void abgleichen()
    }

    const handleAnstoss = async () => {
      if (!angemeldet()) return
      // Läuft gerade ein Abgleich, hat er die neue Buchung womöglich schon verpasst:
      // abwarten und danach noch einmal abgleichen.
      if (laufenderAbgleich.current) await laufenderAbgleich.current.catch(() => undefined)
      void abgleichen()
    }

    // Der Service Worker hat Buchungen im Hintergrund gesendet (Android): Anzeige auffrischen.
    const handleWorkerNachricht = (event: MessageEvent) => {
      if ((event.data as { type?: string } | null)?.type === BUCHUNGEN_UEBERTRAGEN_NACHRICHT) void handleAnstoss()
    }

    window.addEventListener('online', handleOnline)
    document.addEventListener('visibilitychange', handleVisibilityChange)
    window.addEventListener(ABGLEICH_ANSTOSSEN_EVENT, handleAnstoss)
    navigator.serviceWorker?.addEventListener('message', handleWorkerNachricht)

    // Heartbeat alle 30 Sekunden für "stille" Reconnects – solange Buchungen
    // warten oder der letzte Abgleich gescheitert ist.
    const heartbeat = setInterval(async () => {
      if (!angemeldet()) return
      const pendingCount = await OfflineService.getPendingCount()
      if (pendingCount > 0 || letzterSyncStatus.current === 'error') {
        console.log(`❤️ Heartbeat: ${pendingCount} pending entries -> Sync`)
        void abgleichen()
      }
    }, 30000)

    return () => {
      window.removeEventListener('online', handleOnline)
      document.removeEventListener('visibilitychange', handleVisibilityChange)
      window.removeEventListener(ABGLEICH_ANSTOSSEN_EVENT, handleAnstoss)
      navigator.serviceWorker?.removeEventListener('message', handleWorkerNachricht)
      clearInterval(heartbeat)
      nachfassenAbbrechen()
    }
  }, [abgleichen, nachfassenAbbrechen])

  // Show loading while checking token
  if (loading) {
    return (
      <div className="min-h-screen bg-white flex flex-col items-center justify-center gap-4">
        <div className="w-12 h-12 border-4 border-rose-600 border-t-transparent rounded-full animate-spin"></div>
        <p className="text-slate-500 text-sm">Wird geladen...</p>
      </div>
    )
  }

  // Show setup page if not authenticated (need to scan QR code)
  if (!isAuthenticated) {
    return <SetupPage error={error} retryAt={retryAt} abgemeldet={abgemeldet} onTokenScanned={validateAndStoreToken} />
  }

  return (
    <div className="h-full w-full bg-slate-50 flex flex-col">
      <ScanImHintergrund />
      <WareneingangImHintergrund />
      <Routes>
        <Route path="/" element={<DashboardPage mitarbeiter={mitarbeiter} onLogout={handleLogout} syncStatus={syncStatus} abgleichNummer={abgleichNummer} onSync={syncData} />} />
        <Route path="/zeiterfassung" element={<ZeiterfassungPage mitarbeiter={mitarbeiter} />} />
        <Route path="/projekte" element={<ProjektePage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/projekte/:projektId/notizen" element={<ProjektNotizenPage />} />

        <Route path="/anfragen" element={<AnfragenPage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/anfragen/:anfrageId/notizen" element={<AnfrageNotizenPage />} />
        <Route path="/kunden" element={<KundenPage syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/lieferanten" element={<LieferantenPage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/lieferanten/:lieferantId/lieferscheine" element={<LieferantLieferscheinePage />} />
        <Route path="/lieferanten/:lieferantId/reklamation/neu" element={<LieferantReklamationCreatePage />} />
        <Route path="/lieferanten/:lieferantId/reklamationen" element={<LieferantReklamationenPage />} />
        <Route path="/reklamationen/:id" element={<LieferantReklamationDetailPage />} />
        <Route path="/mitarbeiter" element={<Navigate to="/" replace />} /> {/* Legacy redirect */}
        <Route path="/urlaub" element={<UrlaubsantragPage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/zeitausgleich" element={<Navigate to="/urlaub?typ=ZEITAUSGLEICH" replace />} />
        <Route path="/abwesenheit" element={<UrlaubsantragPage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/salden" element={<SaldenPage mitarbeiter={mitarbeiter} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/tagesbuchungen" element={<TagesbuchungenPage syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/kalender" element={<KalenderPage mitarbeiter={mitarbeiter} token={localStorage.getItem('zeiterfassung_token')} syncStatus={syncStatus} onSync={syncData} />} />
        <Route path="/kalender/termin/:datum/:key" element={<TerminDetailPage token={localStorage.getItem('zeiterfassung_token')} />} />
        <Route path="/dokumente-scannen" element={<DokumenteScannenPage />} />
        <Route path="/wareneingang" element={<WareneingangPage />} />
        <Route path="/wareneingang/:id" element={<WareneingangKontrollePage />} />
        <Route path="/belege" element={<Navigate to="/dokumente-scannen" replace />} /> {/* frühere Adresse */}
        <Route path="/belege/:id/positionen" element={<BelegPositionenAuswahlPage />} />
        <Route path="/mwst-rechner" element={<MwstRechnerPage />} />
        <Route path="/einstellungen" element={<EinstellungenPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </div>
  )
}

export default App
