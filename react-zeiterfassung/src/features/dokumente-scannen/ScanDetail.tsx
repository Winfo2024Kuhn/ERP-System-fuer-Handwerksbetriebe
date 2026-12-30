import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { AlertTriangle, Building2, ListChecks, Loader2, PackageCheck, X } from 'lucide-react'
import { SupplierSelectionModal } from '../../components/SupplierSelectionModal'
import { Select } from '../../components/ui/select-custom'
import { useConfirm } from '../../components/ui/confirm-dialog'
import { HAUPTKNOPF, ZWEITKNOPF } from '../../components/ui/knoepfe'
import { useToast } from '../../components/ui/toast'
import { kontrollAdresse } from '../wareneingang/wareneingangWege'
import { ART_BELEG, istAufteilbar, kontrollierbareLieferung, lieferantText, scanTitel, standAnzeige, type Scan, type ScanAufteilung, type ScanRechte } from './scan'
import { ApiFehler } from '../../lib/apiAnfrage'
import { speichereAenderung } from './scanApi'
import { betragText, datumText } from './anzeige'
import { Auswahl } from '../../components/Auswahl'
import { ScanVorschau } from './ScanVorschau'

interface Props {
    scan: Scan
    rechte: ScanRechte | null
    onSchliessen: () => void
    onGespeichert: (scan: Scan) => void
    /** Der Server kennt einen neueren Stand (409/404): Liste auffrischen. */
    onVeraltet: () => void
}

const OHNE_LIEFERANT = [ART_BELEG, 'SONSTIG']
const lieferantVon = (scan: Scan) => scan.lieferantId === null ? null : { id: scan.lieferantId, name: scan.lieferantName ?? 'Lieferant' }

/** Ein Scan im Ganzen: Bild, was erkannt wurde, und alles, was man daran berichtigen kann. */
export function ScanDetail({ scan, rechte, onSchliessen, onGespeichert, onVeraltet }: Props) {
    const navigate = useNavigate()
    const toast = useToast()
    const confirm = useConfirm()
    /** Die Fassung, auf der die Eingaben beruhen. Sie geht beim Speichern mit. */
    const [basis, setBasis] = useState(scan)
    const [art, setArt] = useState(scan.art ?? '')
    const [lieferant, setLieferant] = useState(lieferantVon(scan))
    const [aufteilung, setAufteilung] = useState<ScanAufteilung>(scan.aufteilung)
    const [ueberholt, setUeberholt] = useState(false)
    const [sucht, setSucht] = useState(false)
    const [speichert, setSpeichert] = useState(false)
    const schliessenRef = useRef<HTMLButtonElement>(null)

    useEffect(() => {
        const vorher = document.activeElement as HTMLElement | null
        schliessenRef.current?.focus()
        return () => vorher?.focus?.()
    }, [])

    const { ton, text } = standAnzeige(scan)
    const bearbeitbar = scan.aenderbar && scan.stand !== 'WIRD_GELESEN' && !!rechte?.darfScannen
    const mitLieferant = art !== '' && !OHNE_LIEFERANT.includes(art)
    const mitAufteilung = istAufteilbar(art) && !!rechte?.darfAufteilen
    // Nicht zu sehen heißt nicht zu ändern: Dann bleibt die Aufteilung, wie sie ist.
    const aufteilungNeu = mitAufteilung ? aufteilung : istAufteilbar(art) ? basis.aufteilung : 'VOLLSTAENDIG'
    const geaendert = art !== (basis.art ?? '') || (lieferant?.id ?? null) !== basis.lieferantId || aufteilungNeu !== basis.aufteilung
    // Neue Fassung vom Server: ohne eigene Eingaben still übernehmen, nach einem 409 in jedem Fall.
    if (scan.version !== basis.version && (!geaendert || ueberholt)) {
        setBasis(scan)
        setArt(scan.art ?? '')
        setLieferant(lieferantVon(scan))
        setAufteilung(scan.aufteilung)
        setUeberholt(false)
    }
    // Ein selbst gesuchter Lieferant steht als Zeile da, ein angetippter Vorschlag bleibt in der Auswahl.
    const vorschlaege = scan.lieferantVorschlaege
    const ausVorschlag = !lieferant || vorschlaege.some(v => v.id === lieferant.id)

    const lieferungId = kontrollierbareLieferung(scan)

    const darfWeg = async () => !(geaendert && bearbeitbar) || confirm({
        title: 'Änderungen verwerfen?',
        message: 'Deine Angaben zu diesem Scan sind noch nicht gespeichert.',
        confirmLabel: 'Verwerfen',
        cancelLabel: 'Weiter bearbeiten',
    })
    const schliesse = async () => { if (await darfWeg()) onSchliessen() }
    const kontrolliere = async (id: number) => { if (await darfWeg()) navigate(kontrollAdresse(id)) }

    const speichere = async (mitDieser: ScanAufteilung = aufteilungNeu) => {
        setSpeichert(true)
        try {
            const neu = await speichereAenderung(scan.id, { art, lieferantId: lieferant?.id ?? null, aufteilung: mitDieser, version: basis.version })
            onGespeichert(neu)
            toast.success(`${scanTitel(neu)} gespeichert.`)
            onSchliessen()
        } catch (fehler) {
            toast.error(fehler instanceof ApiFehler ? fehler.message : 'Die Angaben konnten nicht gespeichert werden.')
            if (fehler instanceof ApiFehler && [404, 409].includes(fehler.status)) {
                setUeberholt(true)
                onVeraltet()
            }
            setSpeichert(false)
        }
    }

    const angaben = [
        ['Lieferant', scan.lieferantName],
        ['Datum', scan.datum && datumText(scan.datum)],
        ['Betrag', scan.betragBrutto === null ? null : betragText(scan.betragBrutto)],
        ['Gescannt am', datumText(scan.uploadDatum)],
    ].filter(([bezeichnung, wert]) => wert && !(bearbeitbar && bezeichnung === 'Lieferant'))

    return (
        <div role="dialog" aria-modal="true" aria-label={scanTitel(scan)} className="fixed inset-0 z-40 flex flex-col bg-slate-50">
            <header className="safe-area-top border-b border-slate-200 bg-white px-2 py-2">
                <div className="flex items-center gap-2">
                    <button
                        ref={schliessenRef}
                        type="button"
                        onClick={() => void schliesse()}
                        aria-label="Schließen"
                        className="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <X aria-hidden="true" className="h-6 w-6 text-slate-700" />
                    </button>
                    <h2 className="min-w-0 flex-1 break-words font-bold text-slate-900">{scanTitel(scan)}</h2>
                </div>
            </header>

            <div className="min-h-0 flex-1 space-y-5 overflow-y-auto p-4">
                {scan.hatVorschau && <ScanVorschau id={scan.id} />}
                <p className={`flex items-start gap-2 rounded-xl px-4 py-3 text-sm font-medium ${ton === 'gelb' ? 'bg-amber-100 text-amber-900' : 'bg-slate-100 text-slate-700'}`}>
                    {ton === 'gelb' && <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />}
                    {text}
                </p>
                {lieferungId !== null && (
                    <button type="button" onClick={() => void kontrolliere(lieferungId)} className={ZWEITKNOPF}>
                        <PackageCheck aria-hidden="true" className="h-5 w-5 text-rose-600" />
                        Ware kontrollieren
                    </button>
                )}
                {scan.stand === 'POSITIONEN_OFFEN' && scan.positionenGelesen && (
                    <button type="button" onClick={() => navigate(`/belege/${scan.id}/positionen`)} className={ZWEITKNOPF}>
                        <ListChecks aria-hidden="true" className="h-5 w-5" />
                        Positionen auswählen
                    </button>
                )}

                {scan.stand === 'POSITIONEN_OFFEN' && !scan.positionenGelesen && bearbeitbar && (
                    <div className="space-y-2">
                        <button type="button" onClick={() => void speichere('VOLLSTAENDIG')} disabled={speichert} className={ZWEITKNOPF}>
                            Ganz für die Firma
                        </button>
                        <p className="text-sm text-slate-600">Du kannst es auch dem Büro überlassen.</p>
                    </div>
                )}

                {bearbeitbar && (
                    <>
                        <section className="space-y-2">
                            <h3 className="font-semibold text-slate-900">Was ist das?</h3>
                            <Select
                                aria-label="Was ist das?"
                                value={art}
                                onChange={setArt}
                                placeholder="Bitte auswählen"
                                options={(rechte?.arten ?? []).map(a => ({ value: a.typ, label: a.name }))}
                            />
                        </section>

                        {mitLieferant && (
                            <section className="space-y-2">
                                <h3 className="font-semibold text-slate-900">Von wem?</h3>
                                {!lieferant && scan.gelesenerLieferant && (
                                    <p className="break-words text-sm text-slate-600">{lieferantText({ ...scan, lieferantName: null })}</p>
                                )}
                                {!ausVorschlag && (
                                    <p className="flex min-h-12 items-center gap-3 rounded-xl border border-rose-600 bg-rose-50 px-4 py-2 font-medium text-slate-900">
                                        <Building2 aria-hidden="true" className="h-5 w-5 shrink-0 text-rose-600" />
                                        <span className="min-w-0 break-words">{lieferant!.name}</span>
                                    </p>
                                )}
                                {ausVorschlag && vorschlaege.length > 0 && (
                                    <Auswahl
                                        name="Vorschläge für den Lieferanten"
                                        optionen={vorschlaege.map(v => ({ wert: v.id, text: v.name }))}
                                        wert={lieferant?.id ?? null}
                                        onWahl={id => setLieferant(vorschlaege.find(v => v.id === id) ?? null)}
                                    />
                                )}
                                <button type="button" onClick={() => setSucht(true)} className={ZWEITKNOPF}>
                                    {!ausVorschlag ? 'Lieferant wechseln' : vorschlaege.length > 0 ? 'Anderer Lieferant' : 'Lieferant auswählen'}
                                </button>
                                {!lieferant && <p className="text-sm text-slate-600">Du weißt es nicht? Dann ergänzt es das Büro.</p>}
                            </section>
                        )}

                        {mitAufteilung && (
                            <section className="space-y-2">
                                <h3 className="font-semibold text-slate-900">Für wen ist der Einkauf?</h3>
                                <Auswahl<ScanAufteilung>
                                    name="Für wen ist der Einkauf?"
                                    optionen={[
                                        { wert: 'VOLLSTAENDIG', text: 'Ganz für die Firma' },
                                        { wert: 'TEILWEISE', text: 'Nur Teile', hinweis: 'Du wählst danach aus, welche Positionen für die Firma sind.' },
                                    ]}
                                    wert={aufteilung}
                                    onWahl={setAufteilung}
                                />
                            </section>
                        )}
                    </>
                )}

                {/* Nur zum Nachlesen, daher unter allem, was man tun kann. */}
                <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
                    {angaben.map(([bezeichnung, wert]) => (
                        <div key={bezeichnung} className="contents">
                            <dt className="text-slate-600">{bezeichnung}</dt>
                            <dd className="break-words font-medium text-slate-900">{wert}</dd>
                        </div>
                    ))}
                </dl>
            </div>

            {bearbeitbar && (
                <footer className="border-t border-slate-200 bg-white p-4">
                    {!art && <p id="scan-art-fehlt" className="mb-2 text-sm text-slate-600">Wähl zuerst aus, was das ist.</p>}
                    <button
                        type="button"
                        onClick={() => void speichere()}
                        disabled={!art || !geaendert || speichert}
                        aria-describedby={art ? undefined : 'scan-art-fehlt'}
                        title={art && !geaendert ? 'Noch nichts geändert' : undefined}
                        className={HAUPTKNOPF}
                    >
                        {speichert && <Loader2 aria-hidden="true" className="h-5 w-5 motion-safe:animate-spin" />}
                        Speichern
                    </button>
                </footer>
            )}

            <SupplierSelectionModal
                isOpen={sucht}
                onClose={() => setSucht(false)}
                onSelect={gewaehlt => {
                    setLieferant(gewaehlt && { id: gewaehlt.id, name: gewaehlt.firmenname })
                    setSucht(false)
                }}
            />
        </div>
    )
}
