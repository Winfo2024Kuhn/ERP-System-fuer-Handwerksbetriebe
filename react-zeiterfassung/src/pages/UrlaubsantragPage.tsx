import MobileDatePicker from '../components/MobileDatePicker'
import VoiceInputButton from '../components/VoiceInputButton'
import { useToast } from '../components/ui/toast'
import { leseFehlermeldung } from '../lib/apiFehler'
import { MeineAntraege } from '../features/urlaub/MeineAntraege'
import { useZeitkontoStatus } from '../hooks/useZeitkontoStatus'
import { formatUrlaubstage, vorjahresHinweis, type VorjahresRest } from '../lib/urlaubsantrag'
import { useCallback, useState, useEffect } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { ArrowLeft, FileText, Send, Loader2, CheckCircle2, Plane, Stethoscope, AlertTriangle, X, Clock, RefreshCw, Info } from 'lucide-react'
import { meinAdresse } from '../auth/meinApi'

interface UrlaubsantragPageProps {
    mitarbeiter: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

/** Antwort von `GET /api/urlaub/vorschau` (API-Vertrag #270). */
interface UrlaubVorschau {
    arbeitstage: number
    verbleibend: number | null
    reicht: boolean
}

/** Wartezeit nach der letzten Datumsänderung, bevor die genaue Zahl abgefragt wird. */
const URLAUB_VORSCHAU_VERZOEGERUNG_MS = 300

interface Feiertag {
    datum: string
    bezeichnung: string
    /** Von `/feiertage/zwischen` als Text "true"/"false" geliefert. */
    halbTag?: string | boolean
}

export default function UrlaubsantragPage({ mitarbeiter, syncStatus, onSync }: UrlaubsantragPageProps) {
    const toast = useToast()
    const navigate = useNavigate()
    const [searchParams] = useSearchParams()

    // Tab State
    // `?ansicht=uebersicht` (z. B. aus der Nachrichten-Glocke) öffnet direkt „Meine Anträge“.
    const [activeTab, setActiveTab] = useState<'BEANTRAGEN' | 'MEINE'>(
        () => searchParams.get('ansicht') === 'uebersicht' ? 'MEINE' : 'BEANTRAGEN')

    // Form State
    const queryTyp = searchParams.get('typ')?.toUpperCase()
    const initialTyp = queryTyp === 'ZEITAUSGLEICH' ? 'ZEITAUSGLEICH'
        : queryTyp === 'KRANKHEIT' ? 'KRANKHEIT'
        : queryTyp === 'FORTBILDUNG' ? 'FORTBILDUNG'
        : 'URLAUB'
    const [typ, setTyp] = useState<'URLAUB' | 'KRANKHEIT' | 'FORTBILDUNG' | 'ZEITAUSGLEICH'>(initialTyp)
    const [von, setVon] = useState('')
    const [bis, setBis] = useState('')
    const [bemerkung, setBemerkung] = useState('')
    const [loading, setLoading] = useState(false)
    const [success, setSuccess] = useState(false)
    const [error, setError] = useState<string | null>(null)

    // Resturlaub State
    const [resturlaub, setResturlaub] = useState<number | null>(null)
    // Wie viel davon aus dem Vorjahr stammt und wann es verfällt
    const [vorjahresRest, setVorjahresRest] = useState<VorjahresRest | null>(null)
    const [loadingResturlaub, setLoadingResturlaub] = useState(false)

    // Zeitkonto Saldo State
    const [zeitkontoSaldo, setZeitkontoSaldo] = useState<number | null>(null)
    const [loadingZeitkontoSaldo, setLoadingZeitkontoSaldo] = useState(false)
    // Ohne Netz gilt der auf dem Handy gemerkte Stand.
    const { status: zeitkontoStatus } = useZeitkontoStatus()
    const istGeschaeftsfuehrer = !!zeitkontoStatus?.istGeschaeftsfuehrer
    // Geschäftsführer haben kein Zeitkonto, also keinen Zeitausgleich.
    if (istGeschaeftsfuehrer && typ === 'ZEITAUSGLEICH') {
        setTyp('URLAUB')
    }

    // Feiertag Modal State
    const [showFeiertagModal, setShowFeiertagModal] = useState(false)
    const [gefundeneFeiertage, setGefundeneFeiertage] = useState<Feiertag[]>([])

    // Typ aus der Adresse übernehmen, wenn sie sich ändert (z. B. Glocke → „Zeitausgleich“).
    const [letzterQueryTyp, setLetzterQueryTyp] = useState(queryTyp)
    if (queryTyp !== letzterQueryTyp) {
        setLetzterQueryTyp(queryTyp)
        if (queryTyp === 'ZEITAUSGLEICH' || queryTyp === 'KRANKHEIT' || queryTyp === 'FORTBILDUNG' || queryTyp === 'URLAUB') {
            setTyp(queryTyp)
        }
    }

    const mitarbeiterId = mitarbeiter?.id

    // Resturlaub nur bei Urlaub: beim Wechsel zurücksetzen und neu laden.
    const resturlaubFuer = typ === 'URLAUB' && mitarbeiterId !== undefined ? mitarbeiterId : null
    const [resturlaubGeladenFuer, setResturlaubGeladenFuer] = useState<number | null>(null)
    if (resturlaubGeladenFuer !== resturlaubFuer) {
        setResturlaubGeladenFuer(resturlaubFuer)
        setResturlaub(null)
        setLoadingResturlaub(resturlaubFuer !== null)
    }

    const holeResturlaub = useCallback((id: number) => fetch(`/api/urlaub/resturlaub?mitarbeiterId=${id}`)
        .then(res => {
            if (!res.ok) throw new Error('Resturlaub konnte nicht geladen werden.')
            return res.json()
        })
        .then(data => {
            setResturlaub(data.verbleibend)
            setVorjahresRest(data)
        })
        .catch(err => {
            console.error('Fehler beim Laden des Resturlaubs:', err)
            toast.error('Resturlaub konnte nicht geladen werden.')
        })
        .finally(() => setLoadingResturlaub(false)), [toast])

    useEffect(() => {
        if (resturlaubFuer !== null) void holeResturlaub(resturlaubFuer)
    }, [resturlaubFuer, holeResturlaub])

    // Nach dem Absenden oder Zurückziehen: Resturlaub aktualisieren
    const fetchResturlaub = () => {
        if (!mitarbeiter) return
        setLoadingResturlaub(true)
        void holeResturlaub(mitarbeiter.id)
    }

    // Stundenkonto nur bei Zeitausgleich (und angemeldet): beim Wechsel zurücksetzen und neu laden.
    const zeitausgleich = typ === 'ZEITAUSGLEICH' && !!localStorage.getItem('zeiterfassung_token')
    const [saldoFuerZeitausgleich, setSaldoFuerZeitausgleich] = useState(false)
    if (saldoFuerZeitausgleich !== zeitausgleich) {
        setSaldoFuerZeitausgleich(zeitausgleich)
        setZeitkontoSaldo(null)
        setLoadingZeitkontoSaldo(zeitausgleich)
    }

    useEffect(() => {
        const token = localStorage.getItem('zeiterfassung_token')
        if (!zeitausgleich || !token) return // ohne Token ist zeitausgleich schon false
        fetch(meinAdresse('saldo', { gesamtBisHeute: true }))
            .then(async res => {
                if (!res.ok) return
                const data = await res.json()
                if (data && data.gesamt && typeof data.gesamt.saldo === 'number') {
                    setZeitkontoSaldo(data.gesamt.saldo)
                }
            })
            .catch(err => console.error('Fehler beim Laden des Stundenkontos:', err))
            .finally(() => setLoadingZeitkontoSaldo(false))
    }, [zeitausgleich])

    /**
     * Zählt Arbeitstage (Mo–Fr) zwischen von und bis (inkl.).
     * Feiertage werden serverseitig abgezogen – hier nur grobe Schätzung.
     */
    const zaehleArbeitstage = (vonStr: string, bisStr: string): number => {
        if (!vonStr || !bisStr) return 0
        const start = new Date(vonStr)
        const end = new Date(bisStr)
        let count = 0
        const d = new Date(start)
        while (d <= end) {
            const day = d.getDay()
            if (day !== 0 && day !== 6) count++
            d.setDate(d.getDate() + 1)
        }
        return count
    }

    // Genaue Urlaubstage vom Server (zieht Feiertage und Tage ohne Soll ab). Kommt keine
    // Antwort (offline, Fehler), bleibt es bei der lokalen Schätzung – dann „ungefähr“
    // und der Knopf bleibt frei; der Server prüft beim Absenden ohnehin.
    const zeitraum = von && bis && von <= bis ? `${von}|${bis}` : null
    const [urlaubVorschau, setUrlaubVorschau] = useState<{ zeitraum: string; daten: UrlaubVorschau } | null>(null)
    const vorschauSchluessel = typ === 'URLAUB' && mitarbeiterId !== undefined && zeitraum ? `${mitarbeiterId}|${zeitraum}` : null
    const [vorschauLaedt, setVorschauLaedt] = useState(false)
    const [vorschauFuer, setVorschauFuer] = useState<string | null>(null)
    if (vorschauFuer !== vorschauSchluessel) {
        setVorschauFuer(vorschauSchluessel)
        setVorschauLaedt(vorschauSchluessel !== null)
    }
    useEffect(() => {
        if (typ !== 'URLAUB' || mitarbeiterId === undefined || !zeitraum) return
        let abgebrochen = false
        const timer = setTimeout(async () => {
            const [vonDatum, bisDatum] = zeitraum.split('|')
            try {
                const res = await fetch(`/api/urlaub/vorschau?mitarbeiterId=${encodeURIComponent(mitarbeiterId)}&von=${encodeURIComponent(vonDatum)}&bis=${encodeURIComponent(bisDatum)}`)
                if (!res.ok) throw new Error(String(res.status))
                const daten = await res.json() as UrlaubVorschau
                if (!abgebrochen && typeof daten?.arbeitstage === 'number') setUrlaubVorschau({ zeitraum, daten })
            } catch {
                // Offline oder Serverfehler: lokale Schätzung bleibt stehen.
            } finally {
                if (!abgebrochen) setVorschauLaedt(false)
            }
        }, URLAUB_VORSCHAU_VERZOEGERUNG_MS)
        return () => { abgebrochen = true; clearTimeout(timer) }
    }, [typ, mitarbeiterId, zeitraum])
    const vorschauAktuell = typ === 'URLAUB' && urlaubVorschau && urlaubVorschau.zeitraum === zeitraum ? urlaubVorschau.daten : null

    const geschaetzteTage = zaehleArbeitstage(von, bis)
    const beantragteTage = vorschauAktuell ? vorschauAktuell.arbeitstage : geschaetzteTage
    const tageUngefaehr = typ === 'URLAUB' && !vorschauAktuell
    // Sperren nur mit der genauen Antwort des Servers, nie wegen der Schätzung.
    const ueberschritten = !istGeschaeftsfuehrer && typ === 'URLAUB' && vorschauAktuell?.reicht === false
    const vielleichtZuViel = !istGeschaeftsfuehrer && typ === 'URLAUB' && !vorschauAktuell && !vorschauLaedt
        && resturlaub !== null && geschaetzteTage > resturlaub

    // Prüfe auf Feiertage im gewählten Zeitraum
    const checkFeiertage = async (): Promise<Feiertag[]> => {
        if (!von || !bis) return []
        try {
            const res = await fetch(`/api/zeitverwaltung/feiertage/zwischen?von=${von}&bis=${bis}`)
            if (res.ok) {
                const data = await res.json()
                return Array.isArray(data) ? data : []
            }
        } catch (err) {
            console.error('Fehler beim Laden der Feiertage:', err)
        }
        return []
    }

    // Antrag ohne Feiertage absenden
    const submitAntrag = async () => {
        if (!mitarbeiter) return

        setLoading(true)
        setError(null)

        try {
            const res = await fetch('/api/urlaub/antraege', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    mitarbeiterId: mitarbeiter.id,
                    typ,
                    von,
                    bis,
                    bemerkung
                })
            })

            if (res.ok) {
                setSuccess(true)
                setShowFeiertagModal(false)
                fetchResturlaub() // Resturlaub aktualisieren
                // Switch to overview after success after a delay
                setTimeout(() => {
                    setSuccess(false)
                    setActiveTab('MEINE')
                    setVon('')
                    setBis('')
                    setBemerkung('')
                }, 1500)
            } else {
                // Meldung des Servers (z. B. Überschneidung) sichtbar machen
                const meldung = await leseFehlermeldung(res, 'Fehler beim Senden des Antrags.')
                setError(meldung)
                toast.error(meldung)
            }
        } catch (err) {
            console.error(err)
            setError('Verbindungsfehler. Bitte später versuchen.')
            toast.error('Verbindungsfehler. Bitte später versuchen.')
        } finally {
            setLoading(false)
        }
    }

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault()
        if (!mitarbeiter) return
        if (!von || !bis || bis < von) {
            const message = !von || !bis ? 'Bitte Beginn und Ende auswählen.' : 'Das Ende darf nicht vor dem Beginn liegen.'
            setError(message); toast.error(message); return
        }

        setLoading(true)
        setError(null)

        // Zuerst Feiertage prüfen
        const feiertage = await checkFeiertage()

        if (feiertage.length > 0) {
            // Feiertage gefunden - Modal anzeigen
            setGefundeneFeiertage(feiertage)
            setShowFeiertagModal(true)
            setLoading(false)
        } else {
            // Keine Feiertage - direkt absenden
            setLoading(false)
            await submitAntrag()
        }
    }

    const formatDate = (dateStr: string) => {
        return new Date(dateStr).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
    }

    if (success) {
        return (
            <div className="min-h-screen bg-white flex flex-col items-center justify-center p-6 text-center">
                <div className="w-16 h-16 bg-green-100 rounded-full flex items-center justify-center mb-4">
                    <CheckCircle2 className="w-8 h-8 text-green-600" />
                </div>
                <h2 className="text-2xl font-bold text-slate-900 mb-2">Antrag gesendet!</h2>
                <p className="text-slate-500">
                    {typ === 'ZEITAUSGLEICH' ? 'Dein Zeitausgleichsantrag wurde erfolgreich übermittelt.'
                        : typ === 'KRANKHEIT' ? 'Deine Krankmeldung wurde erfolgreich übermittelt.'
                        : typ === 'FORTBILDUNG' ? 'Dein Fortbildungsantrag wurde erfolgreich übermittelt.'
                        : 'Dein Urlaubsantrag wurde erfolgreich übermittelt.'}
                </p>
            </div>
        )
    }

    return (
        <div className="h-full bg-slate-50 flex flex-col">
            {/* Header */}
            <header className="bg-white border-b border-slate-200 safe-area-top sticky top-0 z-20">
                <div className="px-4 py-4 flex items-center gap-3">
                    <button
                        onClick={() => navigate('/')}
                        className="p-2 -ml-2 text-slate-500 hover:text-slate-900"
                    >
                        <ArrowLeft className="w-5 h-5" />
                    </button>
                    <h1 className="text-lg font-bold text-slate-900">Abwesenheit</h1>
                    <button
                        onClick={() => onSync && onSync()} aria-label="Neu laden" title="Neu laden"
                        className="ml-auto p-2 hover:bg-slate-100 rounded-lg transition-all active:scale-95"
                    >
                        <RefreshCw className={`w-5 h-5 ${loading || syncStatus === 'syncing' ? 'animate-sync-spin text-rose-600' : 'text-slate-500'}`} />
                    </button>
                </div>

                {/* Tabs */}
                <div className="flex px-4 gap-4">
                    <button
                        onClick={() => setActiveTab('BEANTRAGEN')}
                        className={`flex-1 pb-3 text-sm font-medium border-b-2 transition-colors ${activeTab === 'BEANTRAGEN' ? 'border-rose-600 text-rose-600' : 'border-transparent text-slate-500'}`}
                    >
                        Beantragen
                    </button>
                    <button
                        onClick={() => setActiveTab('MEINE')}
                        className={`flex-1 pb-3 text-sm font-medium border-b-2 transition-colors ${activeTab === 'MEINE' ? 'border-rose-600 text-rose-600' : 'border-transparent text-slate-500'}`}
                    >
                        Meine Anträge
                    </button>
                </div>
            </header>

            {/* Content */}
            <main className="flex-1 p-4 overflow-x-hidden overflow-y-auto">
                {activeTab === 'BEANTRAGEN' ? (
                    <div className="bg-white rounded-2xl shadow-sm border border-slate-200 overflow-hidden">
                        <form noValidate onSubmit={handleSubmit} className="p-5 space-y-6 overflow-hidden">
                            <div className="space-y-4">
                                <h2 className="text-base font-semibold text-slate-900">Neuen Antrag stellen</h2>
                                <div className={`grid ${istGeschaeftsfuehrer ? 'grid-cols-3' : 'grid-cols-2 sm:grid-cols-4'} gap-2 mb-6`}>
                                    <button
                                        type="button"
                                        onClick={() => setTyp('URLAUB')}
                                        className={`p-3 rounded-xl border flex flex-col items-center gap-2 transition-all ${typ === 'URLAUB'
                                            ? 'bg-rose-50 border-rose-600 text-rose-700 ring-1 ring-rose-600'
                                            : 'bg-white border-slate-200 text-slate-500 hover:border-rose-200'
                                            }`}
                                    >
                                        <Plane className="w-5 h-5" />
                                        <span className="font-semibold text-xs">Urlaub</span>
                                    </button>
                                    <button
                                        type="button"
                                        onClick={() => setTyp('KRANKHEIT')}
                                        className={`p-3 rounded-xl border flex flex-col items-center gap-2 transition-all ${typ === 'KRANKHEIT'
                                            ? 'bg-rose-50 border-rose-600 text-rose-700 ring-1 ring-rose-600'
                                            : 'bg-white border-slate-200 text-slate-500 hover:border-rose-200'
                                            }`}
                                    >
                                        <Stethoscope className="w-5 h-5" />
                                        <span className="font-semibold text-xs">Krankheit</span>
                                    </button>
                                    <button
                                        type="button"
                                        onClick={() => setTyp('FORTBILDUNG')}
                                        className={`p-3 rounded-xl border flex flex-col items-center gap-2 transition-all ${typ === 'FORTBILDUNG'
                                            ? 'bg-rose-50 border-rose-600 text-rose-700 ring-1 ring-rose-600'
                                            : 'bg-white border-slate-200 text-slate-500 hover:border-rose-200'
                                            }`}
                                    >
                                        <FileText className="w-5 h-5" />
                                        <span className="font-semibold text-xs">Fortbildung</span>
                                    </button>
                                    {!istGeschaeftsfuehrer && (
                                        <button
                                            type="button"
                                            onClick={() => setTyp('ZEITAUSGLEICH')}
                                            className={`p-3 rounded-xl border flex flex-col items-center gap-2 transition-all ${typ === 'ZEITAUSGLEICH'
                                                ? 'bg-rose-50 border-rose-600 text-rose-700 ring-1 ring-rose-600'
                                                : 'bg-white border-slate-200 text-slate-500 hover:border-rose-200'
                                                }`}
                                        >
                                            <Clock className="w-5 h-5" />
                                            <span className="font-semibold text-xs">Zeitausgleich</span>
                                        </button>
                                    )}
                                </div>

                                {typ === 'KRANKHEIT' && (
                                    <p className="flex items-start gap-3 rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                                        <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                                        Bist du im Urlaub krank? Gib dein Attest im Büro ab, dann bekommst du die Urlaubstage zurück.
                                    </p>
                                )}

                                <div>
                                    <label className="block text-sm font-medium text-slate-700 mb-1">
                                        Vom (Erster Tag)
                                    </label>
                                    <MobileDatePicker required aria-label="Vom (Erster Tag)" value={von} onChange={setVon} />
                                </div>

                                <div>
                                    <label className="block text-sm font-medium text-slate-700 mb-1">
                                        Bis (Letzter Tag)
                                    </label>
                                    <MobileDatePicker required aria-label="Bis (Letzter Tag)" value={bis} min={von} onChange={setBis} />
                                </div>

                                <div>
                                    <label className="block text-sm font-medium text-slate-700 mb-1">
                                        Bemerkung (Optional)
                                    </label>
                                    <div className="relative">
                                        <textarea
                                            value={bemerkung}
                                            onChange={(e) => setBemerkung(e.target.value)}
                                            rows={3}
                                            placeholder="z.B. Sommerurlaub..."
                                            className="w-full px-4 py-3 rounded-xl border border-slate-200 focus:border-rose-500 focus:ring-1 focus:ring-rose-500 outline-none transition-all resize-none"
                                        />
                                        <FileText className="absolute right-3 top-3 w-5 h-5 text-slate-300 pointer-events-none" />
                                    </div>
                                    <VoiceInputButton className="mt-2" feldName="Bemerkung" wert={bemerkung} onErgebnis={setBemerkung} />
                                </div>
                            </div>

                            {/* Resturlaub Info / Warning */}
                            {typ === 'URLAUB' && (
                                <div className={`flex items-start gap-3 p-3 rounded-xl text-sm ${
                                    loadingResturlaub
                                        ? 'bg-slate-50 text-slate-500'
                                        : ueberschritten
                                            ? 'bg-red-50 text-red-700 border border-red-200'
                                            : 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                                }`}>
                                    {loadingResturlaub ? (
                                        <Loader2 className="w-4 h-4 animate-spin mt-0.5 shrink-0" />
                                    ) : ueberschritten ? (
                                        <AlertTriangle className="w-4 h-4 mt-0.5 shrink-0" />
                                    ) : (
                                        <CheckCircle2 className="w-4 h-4 mt-0.5 shrink-0" />
                                    )}
                                    <div>
                                        {istGeschaeftsfuehrer ? (
                                            <>
                                                <span className="font-semibold text-slate-800">Urlaub erfassen</span>
                                                <span className="block text-xs text-slate-500 mt-0.5">Als Geschäftsführer wird der Urlaub ohne Kontingentabzug direkt dokumentiert.</span>
                                            </>
                                        ) : loadingResturlaub ? (
                                            <span>Resturlaub wird geladen…</span>
                                        ) : resturlaub !== null ? (
                                            <>
                                                <span className="font-semibold">
                                                    {formatUrlaubstage(resturlaub)} Urlaubstage übrig
                                                </span>
                                                {vorjahresHinweis(vorjahresRest) && (
                                                    <span className="block text-xs mt-0.5">{vorjahresHinweis(vorjahresRest)}</span>
                                                )}
                                                {zeitraum && vorschauLaedt && !vorschauAktuell ? (
                                                    <span className="block mt-0.5">Urlaubstage werden berechnet…</span>
                                                ) : beantragteTage > 0 && (
                                                    <span className="block mt-0.5">
                                                        Beantragt: {tageUngefaehr ? 'ungefähr ' : ''}{formatUrlaubstage(beantragteTage)} Urlaubstag{beantragteTage !== 1 ? 'e' : ''}
                                                        {ueberschritten && (
                                                            <span className="font-semibold"> — Nicht genügend Urlaubstage!</span>
                                                        )}
                                                        {vielleichtZuViel && (
                                                            <span className="block text-xs">Die genaue Zahl prüft das Büro beim Absenden.</span>
                                                        )}
                                                    </span>
                                                )}
                                            </>
                                        ) : null}
                                    </div>
                                </div>
                            )}

                            {/* Zeitkonto Saldo Info */}
                            {typ === 'ZEITAUSGLEICH' && (
                                <div className={`flex items-start gap-3 p-3 rounded-xl text-sm ${
                                    loadingZeitkontoSaldo
                                        ? 'bg-slate-50 text-slate-500'
                                        : (zeitkontoSaldo !== null && zeitkontoSaldo < 0)
                                            ? 'bg-amber-50 text-amber-800 border border-amber-200'
                                            : 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                                }`}>
                                    {loadingZeitkontoSaldo ? (
                                        <Loader2 className="w-4 h-4 animate-spin mt-0.5 shrink-0" />
                                    ) : (zeitkontoSaldo !== null && zeitkontoSaldo < 0) ? (
                                        <AlertTriangle className="w-4 h-4 mt-0.5 shrink-0" />
                                    ) : (
                                        <CheckCircle2 className="w-4 h-4 mt-0.5 shrink-0" />
                                    )}
                                    <div>
                                        {loadingZeitkontoSaldo ? (
                                            <span>Stundenkonto wird geladen…</span>
                                        ) : zeitkontoSaldo !== null ? (
                                            <>
                                                <span className="font-semibold">
                                                    Aktuelles Zeitkonto: {zeitkontoSaldo >= 0 ? `+${zeitkontoSaldo.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 2 })}` : zeitkontoSaldo.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 2 })} Std.
                                                </span>
                                                {beantragteTage > 0 && (
                                                    <span className="block mt-0.5">
                                                        Beantragt: {beantragteTage} Arbeitstag{beantragteTage !== 1 ? 'e' : ''} Zeitausgleich
                                                    </span>
                                                )}
                                                {zeitkontoSaldo <= 0 && (
                                                    <span className="block mt-0.5 text-xs text-amber-700">
                                                        Hinweis: Dein Zeitkonto weist derzeit kein Überstundenguthaben auf.
                                                    </span>
                                                )}
                                            </>
                                        ) : (
                                            <span>Kein Zeitkonto hinterlegt.</span>
                                        )}
                                    </div>
                                </div>
                            )}

                            {error && (
                                <div className="bg-red-50 text-red-600 text-sm p-3 rounded-xl">
                                    {error}
                                </div>
                            )}

                            <button
                                type="submit"
                                disabled={loading || ueberschritten}
                                className="w-full bg-rose-600 hover:bg-rose-700 disabled:bg-rose-300 text-white font-bold py-4 rounded-xl flex items-center justify-center gap-2 transition-all shadow-sm active:scale-[0.98]"
                            >
                                {loading ? <Loader2 className="w-5 h-5 animate-spin" /> : <Send className="w-5 h-5" />}
                                {typ === 'ZEITAUSGLEICH' ? 'Zeitausgleich beantragen' : typ === 'KRANKHEIT' ? 'Krankmeldung senden' : typ === 'FORTBILDUNG' ? 'Fortbildungsantrag senden' : (istGeschaeftsfuehrer ? 'Urlaub eintragen' : 'Antrag senden')}
                            </button>
                        </form>
                    </div>
                ) : (
                    <MeineAntraege onGeaendert={fetchResturlaub} />
                )}
            </main>

            {/* Feiertage Modal */}
            {showFeiertagModal && (
                <div className="fixed inset-0 bg-black/50 z-50 flex items-center justify-center p-4">
                    <div className="bg-white w-full max-w-md max-h-full overflow-auto rounded-2xl shadow-xl motion-safe:animate-slide-up">
                        {/* Modal Header */}
                        <div className="flex items-center gap-3 p-5 border-b border-slate-100">
                            <div className="w-10 h-10 rounded-full bg-amber-100 flex items-center justify-center">
                                <AlertTriangle className="w-5 h-5 text-amber-600" />
                            </div>
                            <div>
                                <h3 className="font-bold text-slate-900">Feiertage im Zeitraum</h3>
                                <p className="text-sm text-slate-500">Im gewählten Zeitraum liegen Feiertage</p>
                            </div>
                            <button
                                onClick={() => setShowFeiertagModal(false)}
                                className="ml-auto p-1.5 -mr-1.5 rounded-full hover:bg-slate-100"
                            >
                                <X className="w-5 h-5 text-slate-400" />
                            </button>
                        </div>

                        {/* Modal Content */}
                        <div className="p-5 space-y-4">
                            <p className="text-sm text-slate-600">
                                Im gewählten Zeitraum liegen folgende Feiertage. Diese werden vom Backend automatisch aus der Berechnung der Urlaubstage ausgeschlossen:
                            </p>

                            <div className="bg-slate-50 rounded-xl p-3 space-y-2 max-h-48 overflow-y-auto">
                                {gefundeneFeiertage.map((f, idx) => (
                                    <div key={idx} className="flex items-center justify-between text-sm">
                                        <span className="font-medium text-slate-900">
                                            {f.bezeichnung}
                                            {(f.halbTag === true || f.halbTag === 'true') && <span className="ml-1 font-normal text-slate-500">(halber Tag)</span>}
                                        </span>
                                        <span className="text-slate-500">{formatDate(f.datum)}</span>
                                    </div>
                                ))}
                            </div>

                            <p className="text-sm text-slate-600">
                                Willst du den Antrag trotzdem absenden?
                            </p>
                        </div>

                        {/* Modal Footer */}
                        <div className="flex gap-3 p-5 border-t border-slate-100">
                            <button
                                onClick={() => setShowFeiertagModal(false)}
                                className="flex-1 py-3 rounded-xl font-semibold text-slate-600 bg-slate-100 hover:bg-slate-200 transition-colors"
                            >
                                Abbrechen
                            </button>
                            <button
                                onClick={submitAntrag}
                                disabled={loading}
                                className="flex-1 py-3 rounded-xl font-semibold text-white bg-rose-600 hover:bg-rose-700 disabled:bg-rose-300 transition-colors flex items-center justify-center gap-2"
                            >
                                {loading ? <Loader2 className="w-4 h-4 animate-spin" /> : <Send className="w-4 h-4" />}
                                Trotzdem senden
                            </button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    )
}
