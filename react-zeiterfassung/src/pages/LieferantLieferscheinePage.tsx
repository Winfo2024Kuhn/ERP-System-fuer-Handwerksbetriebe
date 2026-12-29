import { useCallback, useEffect, useRef, useState, type ChangeEvent } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Calendar, ChevronRight, FileText, FileUp, Loader2, ScanLine, User } from 'lucide-react'
import { ListenKopf } from '../components/ListenKopf'
import { SuchFeld } from '../components/SuchFeld'
import { useToast } from '../components/ui/toast'
import type { ScanVorgabe } from '../features/dokumente-scannen/scanApi'
import { legeScanAb, ScanNichtGespeichert } from '../features/dokumente-scannen/scanWarteschlange'
import { oeffneScanKamera, oeffneScanListe } from '../features/dokumente-scannen/scanWege'
import { useScanRechte } from '../features/dokumente-scannen/useScanRechte'
import { oeffneGeschuetzteDatei } from '../lib/dateiOeffnen'
import { zurueck } from '../lib/zurueck'

interface Lieferschein {
    id: number
    originalDateiname?: string
    /** Gibt es etwas zum Öffnen? Bei Scans vom Handy liegt die Datei am Beleg. */
    hatDatei?: boolean
    uploadDatum: string
    uploadedByName?: string
    geschaeftsdaten?: {
        dokumentNummer?: string
        dokumentDatum?: string
        bestellnummer?: string
    }
}

const LIEFERSCHEIN = 'LIEFERSCHEIN'
const KNOPF = 'flex min-h-12 items-center justify-center gap-2 rounded-xl font-semibold focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2'

/** Lieferscheine eines Lieferanten: suchen, öffnen und neue über „Dokumente scannen“ aufnehmen. */
export default function LieferantLieferscheinePage() {
    const toast = useToast()
    const navigate = useNavigate()
    const { lieferantId } = useParams()
    const rechte = useScanRechte()
    const [name, setName] = useState<string | null>(null)
    const [lieferscheine, setLieferscheine] = useState<Lieferschein[]>([])
    const [loading, setLoading] = useState(true)
    const [searchTerm, setSearchTerm] = useState('')
    const dateiRef = useRef<HTMLInputElement>(null)
    const darfScannen = !!rechte?.arten.some(a => a.typ === LIEFERSCHEIN)

    const lade = useCallback(() => {
        // Der Name ist nur Beiwerk und hält die Liste nicht auf.
        fetch(`/api/lieferanten/${lieferantId}`)
            .then(res => { if (!res.ok) throw new Error(`Status ${res.status}`); return res.json() })
            .then((daten: { lieferantenname?: string }) => setName(daten.lieferantenname ?? null))
            .catch(() => toast.error('Lieferant konnte nicht geladen werden.'))
        fetch(`/api/lieferanten/${lieferantId}/dokumente?typ=${LIEFERSCHEIN}`)
            .then(res => { if (!res.ok) throw new Error(`Status ${res.status}`); return res.json() })
            .then((daten: Lieferschein[]) => setLieferscheine(daten))
            .catch(() => toast.error('Lieferscheine konnten nicht geladen werden.'))
            .finally(() => setLoading(false))
    }, [lieferantId, toast])
    useEffect(() => lade(), [lade])

    const begriff = searchTerm.toLowerCase()
    const filteredLieferscheine = lieferscheine.filter(d =>
        [d.originalDateiname, d.geschaeftsdaten?.dokumentNummer, d.geschaeftsdaten?.bestellnummer]
            .some(text => text?.toLowerCase().includes(begriff)) || !begriff)

    const vorgabe: ScanVorgabe = { art: LIEFERSCHEIN, lieferantId: Number(lieferantId), lieferantName: name ?? undefined }

    const pdfGewaehlt = async (event: ChangeEvent<HTMLInputElement>) => {
        const datei = event.target.files?.[0]
        event.target.value = ''
        if (!datei) return
        try {
            await legeScanAb(datei, null, vorgabe)
            oeffneScanListe(navigate, vorgabe)
        } catch (fehler) {
            toast.error(fehler instanceof ScanNichtGespeichert ? fehler.message : `„${datei.name}“ konnte nicht gespeichert werden.`)
        }
    }

    const openDocument = (doc: Lieferschein) => {
        oeffneGeschuetzteDatei(`/api/lieferanten/${lieferantId}/dokumente/${doc.id}/download`)
            .catch((err: unknown) => toast.error(err instanceof Error ? err.message : 'Datei konnte nicht geöffnet werden.'))
    }

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <ListenKopf icon={FileText} titel="Lieferscheine" untertitel={name} onZurueck={() => zurueck(navigate, '/lieferanten')} />

            <SuchFeld wert={searchTerm} onAendern={setSearchTerm} platzhalter="Nummer oder Bestellung suchen" label="Lieferschein suchen" />
            {darfScannen && (
                <div className="border-b border-slate-200 bg-white px-4 pb-4">
                    <div className="grid grid-cols-2 gap-3">
                        <button type="button" onClick={() => dateiRef.current?.click()} className={`${KNOPF} border border-slate-300 bg-white text-slate-700 active:bg-slate-100`}>
                            <FileUp aria-hidden="true" className="h-5 w-5 shrink-0" />
                            PDF auswählen
                        </button>
                        <button type="button" onClick={() => oeffneScanKamera(navigate, vorgabe)} className={`${KNOPF} bg-rose-600 text-white active:bg-rose-700`}>
                            <ScanLine aria-hidden="true" className="h-5 w-5 shrink-0" />
                            Scannen
                        </button>
                        <input ref={dateiRef} type="file" accept="application/pdf" onChange={event => void pdfGewaehlt(event)} aria-label="PDF-Datei" className="hidden" tabIndex={-1} />
                    </div>
                </div>
            )}

            {/* List */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden p-4 space-y-3">
                {loading && lieferscheine.length === 0 ? (
                    <div className="flex justify-center py-12">
                        <Loader2 className="w-8 h-8 motion-safe:animate-spin text-rose-600" />
                    </div>
                ) : filteredLieferscheine.length > 0 ? (
                    filteredLieferscheine.map(doc => (
                        <button
                            key={doc.id}
                            onClick={() => openDocument(doc)}
                            disabled={!doc.hatDatei}
                            title={doc.hatDatei ? undefined : 'Zu diesem Lieferschein gibt es keine Datei'}
                            className="w-full bg-white border border-slate-200 rounded-xl p-4 text-left active:bg-slate-50 transition-colors flex items-center gap-4 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                        >
                            <div className="w-12 h-12 bg-rose-50 rounded-lg flex items-center justify-center flex-shrink-0">
                                <FileText className="w-6 h-6 text-rose-600" />
                            </div>
                            <div className="flex-1 min-w-0">
                                <div className="flex items-start justify-between gap-2 mb-1">
                                    <span className="min-w-0 break-words font-semibold text-slate-900">
                                        {doc.geschaeftsdaten?.dokumentNummer || 'Ohne Nummer'}
                                    </span>
                                    <span className="shrink-0 text-xs text-slate-600 bg-slate-100 px-2 py-1 rounded-md">
                                        {new Date(doc.uploadDatum).toLocaleDateString('de-DE')}
                                    </span>
                                </div>
                                <div className="flex items-center gap-4 text-sm text-slate-600 flex-wrap">
                                    {doc.geschaeftsdaten?.dokumentDatum && (
                                        <span className="flex items-center gap-1">
                                            <Calendar className="w-3 h-3" />
                                            {new Date(doc.geschaeftsdaten.dokumentDatum).toLocaleDateString('de-DE')}
                                        </span>
                                    )}
                                    {doc.geschaeftsdaten?.bestellnummer && (
                                        <span className="truncate">Bestellung {doc.geschaeftsdaten.bestellnummer}</span>
                                    )}
                                    {doc.uploadedByName && (
                                        <span className="flex items-center gap-1 truncate">
                                            <User className="w-3 h-3" />
                                            {doc.uploadedByName}
                                        </span>
                                    )}
                                </div>
                            </div>
                            {doc.hatDatei && <ChevronRight aria-hidden="true" className="w-5 h-5 shrink-0 text-slate-400" />}
                        </button>
                    ))
                ) : (
                    <div className="text-center py-12 text-slate-500">
                        <FileText className="w-12 h-12 mx-auto mb-3 opacity-20" />
                        <p>Keine Lieferscheine gefunden</p>
                    </div>
                )}
            </div>
        </div>
    )
}
