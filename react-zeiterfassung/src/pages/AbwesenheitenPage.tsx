import { useToast } from '../components/ui/toast'
import { Select } from '../components/ui/select-custom'
import { useState, useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowLeft, Calendar, Plane, Stethoscope, GraduationCap, Clock, CheckCircle2, XCircle, HelpCircle, RefreshCw } from 'lucide-react'
import { meinAdresse } from '../auth/meinApi'

interface AbwesenheitenPageProps {
    mitarbeiter: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

interface Antrag {
    id: number
    vonDatum: string
    bisDatum: string
    typ: 'URLAUB' | 'KRANKHEIT' | 'FORTBILDUNG' | 'ZEITAUSGLEICH'
    status: 'OFFEN' | 'GENEHMIGT' | 'ABGELEHNT' | 'STORNIERT'
    bemerkung?: string
}

// Laufende Langzeitkrankmeldung (Wiedereingliederung o.ä.) – nur lesend, siehe
// unten am Einsatzort. Kein Name, keine Notiz, keine Diagnose: der Endpunkt
// liefert bewusst nur diese fünf Felder (DSGVO).
interface LangzeitFall {
    phase: 'LOHNFORTZAHLUNG' | 'KRANKENGELD' | 'WIEDEREINGLIEDERUNG'
    phaseLabel: string
    heuteGeplanteStunden: number | null
    seit: string
    bisDatum: string | null
}

const statusConfig = {
    OFFEN: { label: 'Offen', icon: Clock, color: 'text-amber-600 bg-amber-50 border-amber-200' },
    GENEHMIGT: { label: 'Genehmigt', icon: CheckCircle2, color: 'text-green-600 bg-green-50 border-green-200' },
    ABGELEHNT: { label: 'Abgelehnt', icon: XCircle, color: 'text-red-600 bg-red-50 border-red-200' },
    STORNIERT: { label: 'Storniert', icon: HelpCircle, color: 'text-slate-500 bg-slate-50 border-slate-200' },
}

const typConfig = {
    URLAUB: { label: 'Urlaub', icon: Plane, color: 'text-blue-600' },
    KRANKHEIT: { label: 'Krankheit', icon: Stethoscope, color: 'text-red-600' },
    FORTBILDUNG: { label: 'Fortbildung', icon: GraduationCap, color: 'text-purple-600' },
    ZEITAUSGLEICH: { label: 'Zeitausgleich', icon: Clock, color: 'text-emerald-600' },
}

export default function AbwesenheitenPage({ mitarbeiter, syncStatus, onSync }: AbwesenheitenPageProps) {
    const toast = useToast()
    const navigate = useNavigate()
    const [antraege, setAntraege] = useState<Antrag[]>([])
    const [loading, setLoading] = useState(true)
    const [statusFilter, setStatusFilter] = useState<string>('ALLE')
    const [jahrFilter, setJahrFilter] = useState<number>(new Date().getFullYear())
    const [langzeitFall, setLangzeitFall] = useState<LangzeitFall | null>(null)

    // Verfügbare Jahre (aktuelles Jahr bis 5 Jahre zurück)
    const currentYear = new Date().getFullYear()
    const years = Array.from({ length: 6 }, (_, i) => currentYear - i)

    useEffect(() => {
        if (!mitarbeiter) return

        const loadAntraege = async () => {
            setLoading(true)
            try {
                // Je nach Filter unterschiedliche Anfragen
                let url = `/api/urlaub/antraege?mitarbeiterId=${mitarbeiter.id}`
                if (jahrFilter) {
                    url += `&jahr=${jahrFilter}`
                }
                if (statusFilter && statusFilter !== 'ALLE') {
                    url = `/api/urlaub/antraege?mitarbeiterId=${mitarbeiter.id}&status=${statusFilter}`
                }

                const res = await fetch(url)
                if (!res.ok) throw new Error('Anträge konnten nicht geladen werden.')
                if (res.ok) {
                    const data = await res.json()
                    setAntraege(data)
                }
            } catch (err) {
                console.error('Fehler beim Laden der Anträge:', err)
                toast.error('Anträge konnten nicht geladen werden.')
            } finally {
                setLoading(false)
            }
        }

        // Nur lesend: zeigt, in welcher Phase eine laufende Langzeitkrankmeldung
        // gerade steckt (z.B. Wiedereingliederung), damit der Mitarbeiter weiß,
        // wogegen sein reduziertes Tagessoll läuft. Anlegen/Ändern passiert
        // ausschließlich am PC im Büro (Plan Abschnitt 6, bestätigt vom
        // Projektinhaber am 08.09.2026) – hier kommt deshalb absichtlich kein
        // Schreib-Request hin, auch nicht "für später vorbereitet". Ein Fehler
        // hier darf die Seite nicht stören: einfach keine Zusatzinfo zeigen.
        const loadLangzeitFall = async () => {
            try {
                const token = localStorage.getItem('zeiterfassung_token')
                if (!token) {
                    setLangzeitFall(null)
                    return
                }
                const res = await fetch(meinAdresse('langzeitkrankmeldung'))
                if (res.ok) {
                    const data = await res.json()
                    // Leeres Objekt {} = nichts anliegend (siehe Backend-Kontrakt).
                    setLangzeitFall(data && data.phase ? data : null)
                }
            } catch (err) {
                console.error('Langzeitkrankmeldung konnte nicht geladen werden:', err)
            }
        }

        Promise.all([loadAntraege(), loadLangzeitFall()])
    }, [mitarbeiter, statusFilter, jahrFilter, toast])

    const formatDatum = (dateStr: string) => {
        const date = new Date(dateStr)
        return date.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
    }

    // 4.00 -> "4", 2.50 -> "2,5" - deutsches Zahlenformat, dieselbe Regel wie
    // formatStundenDe im Dashboard (DashboardPage.tsx). Stunden werden in der
    // App einheitlich geschrieben, nicht mal mit Punkt, mal mit Komma.
    const formatStundenDe = (stunden: number) => stunden.toLocaleString('de-DE', { maximumFractionDigits: 2 })

    const berechneUrlaubstage = (von: string, bis: string) => {
        const start = new Date(von)
        const end = new Date(bis)
        let count = 0
        const current = new Date(start)
        while (current <= end) {
            const day = current.getDay()
            if (day !== 0 && day !== 6) count++ // Wochenenden ausschließen
            current.setDate(current.getDate() + 1)
        }
        return count
    }

    // Statistiken
    const genehmigte = antraege.filter(a => a.status === 'GENEHMIGT')
    const offene = antraege.filter(a => a.status === 'OFFEN')
    const urlaubsTage = genehmigte.filter(a => a.typ === 'URLAUB').reduce((sum, a) => sum + berechneUrlaubstage(a.vonDatum, a.bisDatum), 0)

    return (
        <div className="h-full bg-slate-50 flex flex-col">
            {/* Header */}
            <header className="bg-white border-b border-slate-200 px-4 py-4 safe-area-top sticky top-0 z-10">
                <div className="flex items-center gap-3">
                    <button
                        onClick={() => navigate('/')}
                        className="p-2 -ml-2 text-slate-500 hover:text-slate-900"
                    >
                        <ArrowLeft className="w-5 h-5" />
                    </button>
                    <h1 className="text-lg font-bold text-slate-900">Meine Abwesenheiten</h1>
                    <button
                        onClick={() => onSync && onSync()}
                        aria-label="Neu laden"
                        title="Neu laden"
                        className="ml-auto p-2 hover:bg-slate-100 rounded-lg transition-all active:scale-95"
                    >
                        <RefreshCw className={`w-5 h-5 ${loading || syncStatus === 'syncing' ? 'animate-sync-spin text-rose-600' : 'text-slate-500'}`} />
                    </button>
                </div>
            </header>

            {/* Info-Banner: laufende Langzeitkrankmeldung (z.B. Wiedereingliederung).
                NUR LESEND. Langzeitkrankmeldungen werden ausschließlich am PC im
                Büro angelegt und geändert (Plan Abschnitt 6, bestätigt vom
                Projektinhaber am 08.09.2026) – hier daher bewusst kein
                Bearbeiten-Button, kein Formular, kein Schreib-Request. Bitte
                nicht "hilfreich" ergänzen.
                Neutrale Information, keine Warnung -> indigo (--info-Rolle im
                Design-System). Kein teal - das kommt im Design-System nirgends
                vor (Design-Review-Befund). */}
            {langzeitFall && (
                <div className="mx-4 mt-4 bg-indigo-50 border border-indigo-200 rounded-xl p-3 flex items-center gap-3">
                    <div className="flex-shrink-0 w-10 h-10 rounded-xl bg-indigo-100 flex items-center justify-center">
                        <Stethoscope className="w-5 h-5 text-indigo-600" />
                    </div>
                    <p className="text-sm font-medium text-indigo-800">
                        {langzeitFall.phaseLabel} seit {formatDatum(langzeitFall.seit)}
                        {langzeitFall.heuteGeplanteStunden !== null &&
                            ` — heute ${formatStundenDe(langzeitFall.heuteGeplanteStunden)} Stunden geplant`}
                    </p>
                </div>
            )}

            {/* Stats */}
            <div className="grid grid-cols-3 gap-3 p-4">
                <div className="bg-white rounded-xl p-3 border border-slate-200 text-center">
                    <p className="text-2xl font-bold text-rose-600">{urlaubsTage}</p>
                    <p className="text-xs text-slate-500">Urlaubstage {jahrFilter}</p>
                </div>
                <div className="bg-white rounded-xl p-3 border border-slate-200 text-center">
                    <p className="text-2xl font-bold text-green-600">{genehmigte.length}</p>
                    <p className="text-xs text-slate-500">Genehmigt</p>
                </div>
                <div className="bg-white rounded-xl p-3 border border-slate-200 text-center">
                    <p className="text-2xl font-bold text-amber-600">{offene.length}</p>
                    <p className="text-xs text-slate-500">Offen</p>
                </div>
            </div>

            {/* Filters */}
            <div className="px-4 pb-4 flex gap-2">
                {/* Status Filter */}
                <div className="flex-1 relative">
                    <Select aria-label="Status" value={statusFilter} onChange={setStatusFilter} options={[{ value: 'ALLE', label: 'Alle Status' }, { value: 'OFFEN', label: 'Offen' }, { value: 'GENEHMIGT', label: 'Genehmigt' }, { value: 'ABGELEHNT', label: 'Abgelehnt' }]} />
                </div>

                {/* Jahr Filter */}
                <div className="relative">
                    <Select aria-label="Jahr" value={String(jahrFilter)} onChange={value => setJahrFilter(Number(value))} options={years.map(year => ({ value: String(year), label: String(year) }))} />
                </div>
            </div>

            {/* List */}
            <main className="flex-1 px-4 pb-4 overflow-y-auto overflow-x-hidden">
                {loading ? (
                    <div className="flex items-center justify-center py-12">
                        <div className="w-8 h-8 border-2 border-rose-200 border-t-rose-600 rounded-full animate-spin"></div>
                    </div>
                ) : antraege.length === 0 ? (
                    <div className="text-center py-12">
                        <Calendar className="w-12 h-12 mx-auto text-slate-300 mb-3" />
                        <p className="text-slate-500">Keine Anträge für {jahrFilter} gefunden.</p>
                    </div>
                ) : (
                    <div className="space-y-3">
                        {antraege.map(antrag => {
                            const tage = berechneUrlaubstage(antrag.vonDatum, antrag.bisDatum)
                            const TypIcon = typConfig[antrag.typ]?.icon || Plane
                            const StatusIcon = statusConfig[antrag.status]?.icon || Clock
                            const statusStyle = statusConfig[antrag.status]?.color || ''

                            return (
                                <div key={antrag.id} className="bg-white rounded-xl border border-slate-200 p-4">
                                    <div className="flex items-start justify-between">
                                        <div className="flex items-center gap-3">
                                            <div className={`w-10 h-10 rounded-full flex items-center justify-center ${typConfig[antrag.typ]?.color || 'text-slate-500'} bg-slate-100`}>
                                                <TypIcon className="w-5 h-5" />
                                            </div>
                                            <div>
                                                <p className="font-semibold text-slate-900">
                                                    {typConfig[antrag.typ]?.label || antrag.typ}
                                                </p>
                                                <p className="text-sm text-slate-500">
                                                    {formatDatum(antrag.vonDatum)} – {formatDatum(antrag.bisDatum)}
                                                </p>
                                            </div>
                                        </div>
                                        <div className={`px-2.5 py-1 rounded-full text-xs font-semibold flex items-center gap-1 border ${statusStyle}`}>
                                            <StatusIcon className="w-3.5 h-3.5" />
                                            {statusConfig[antrag.status]?.label || antrag.status}
                                        </div>
                                    </div>
                                    <div className="mt-3 flex items-center justify-between text-sm">
                                        <span className="text-slate-500">
                                            {tage} {tage === 1 ? 'Tag' : 'Tage'}
                                        </span>
                                        {antrag.bemerkung && (
                                            <span className="text-slate-400 text-xs truncate max-w-[150px]">
                                                {antrag.bemerkung}
                                            </span>
                                        )}
                                    </div>
                                </div>
                            )
                        })}
                    </div>
                )}
            </main>

            {/* FAB for new request */}
            <button
                onClick={() => navigate('/abwesenheit')}
                className="fixed bottom-6 right-6 bg-rose-600 hover:bg-rose-700 text-white w-14 h-14 rounded-full shadow-lg flex items-center justify-center text-2xl font-bold transition-transform active:scale-95"
            >
                +
            </button>
        </div>
    )
}
