import { useEffect, useMemo, useRef } from 'react'
import { Building2, ScanLine } from 'lucide-react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { ListenKopf } from '../components/ListenKopf'
import ScannerModal from '../components/ScannerModal'
import { InfoAbschnitt, InfoButton } from '../components/ui/info-button'
import { useToast } from '../components/ui/toast'
import { artenSatz, SCAN_HINWEIS, type Scan } from '../features/dokumente-scannen/scan'
import type { ScanVorgabe } from '../features/dokumente-scannen/scanApi'
import { NichtErlaubtDialog } from '../features/dokumente-scannen/NichtErlaubtDialog'
import { ScanDetail } from '../features/dokumente-scannen/ScanDetail'
import { ScanLeiste } from '../features/dokumente-scannen/ScanLeiste'
import { ScanListe } from '../features/dokumente-scannen/ScanListe'
import { legeScanAb, ScanNichtGespeichert } from '../features/dokumente-scannen/scanWarteschlange'
import { SCAN_SEITE } from '../features/dokumente-scannen/scanWege'
import { useScanKamera } from '../features/dokumente-scannen/useScanKamera'
import { useScanListe } from '../features/dokumente-scannen/useScanListe'
import { useScanRechte } from '../features/dokumente-scannen/useScanRechte'
import { zurueck } from '../lib/zurueck'

/**
 * „Dokumente scannen“: Kamera auf, Foto, fertig. Das Programm erkennt im Hintergrund, was es ist
 * und von wem. Die Liste zeigt, was daraus geworden ist und wo der Nutzer nachhelfen kann.
 */
export default function DokumenteScannenPage() {
    const navigate = useNavigate()
    const toast = useToast()
    const ort = useLocation()
    const [parameter] = useSearchParams()
    const rechte = useScanRechte()
    const liste = useScanListe()
    const { offen: kameraOffen, oeffnen: oeffneKamera, schliessen: schliesseKamera, scannerRef } = useScanKamera()
    const obenRef = useRef<HTMLElement>(null)

    const darfNicht = rechte !== null && !rechte.darfScannen
    // Vom Lieferanten aus: Art und Lieferant stehen schon fest.
    const lieferantId = Number(parameter.get('lieferantId')) || undefined
    const art = parameter.get('art') ?? undefined
    const lieferantName = (ort.state as { lieferantName?: string } | null)?.lieferantName
    const vorgabe = useMemo<ScanVorgabe>(() => ({ art, lieferantId, lieferantName }), [art, lieferantId, lieferantName])

    const offenId = Number(parameter.get('scan'))
    const gesucht = liste.scans.find(s => s.id === offenId)
    const offen = gesucht?.stand === 'NICHT_ERLAUBT' ? undefined : gesucht
    // Aus einem Hinweis geöffnet („Ansehen“) oder in dieser Sitzung abgelehnt.
    const meldung = gesucht?.stand === 'NICHT_ERLAUBT' ? gesucht : liste.meldung

    // Hier steht alles in der Liste, der Hinweis hat sich erledigt.
    useEffect(() => toast.schliesse(SCAN_HINWEIS), [toast])

    // Ein älterer Scan steht nicht auf der ersten Seite: einzeln holen. Jeden nur einmal, sonst
    // käme ein gerade weggetippter Scan zurück, solange er noch in der Adresse steht.
    const { geladen, aktualisiere } = liste
    const schonDa = useRef(new Set<number>())
    const gefunden = !!gesucht
    const gewuenscht = useRef(0)
    useEffect(() => {
        gewuenscht.current = offenId
        return () => { gewuenscht.current = 0 }
    }, [offenId])
    useEffect(() => {
        if (!geladen || !(offenId > 0) || schonDa.current.has(offenId)) return
        schonDa.current.add(offenId)
        if (gefunden) return
        void aktualisiere(offenId).then(fehler => {
            // Der Nutzer kann inzwischen woanders sein.
            if (!fehler || gewuenscht.current !== offenId) return
            toast.error(fehler)
            zurueck(navigate, SCAN_SEITE)
        })
    }, [geladen, offenId, gefunden, aktualisiere, navigate, toast])

    // Recht entzogen, während die Kamera offen ist: zumachen und sagen, was mit den Fotos ist.
    useEffect(() => {
        if (!darfNicht || !kameraOffen) return
        toast.error(scannerRef.current?.hatSeiten()
            ? 'Du darfst keine Dokumente mehr scannen. Deine fotografierten Seiten wurden nicht gespeichert.'
            : 'Du darfst keine Dokumente mehr scannen.')
        schliesseKamera()
    }, [darfNicht, kameraOffen, scannerRef, schliesseKamera, toast])

    const oeffne = (scan: Scan) => {
        if (scan.stand === 'NICHT_ERLAUBT') {
            liste.zeigeMeldung(scan)
            return
        }
        const mitScan = new URLSearchParams(parameter)
        mitScan.set('scan', String(scan.id))
        navigate(`${ort.pathname}?${mitScan}`, { state: ort.state })
    }
    const schliesseDetail = () => {
        const ohneScan = new URLSearchParams(parameter)
        ohneScan.delete('scan')
        zurueck(navigate, `${ort.pathname}?${ohneScan}`)
    }

    const schliesseMeldung = (id: number) => {
        liste.meldungSpaeter(id)
        if (id === offenId) schliesseDetail()
    }

    /** Wirft bei vollem Speicher: Der Scanner bleibt dann mit den Seiten offen und zeigt den Grund. */
    const speichere = async (datei: File, vorschau: Blob | null) => {
        await legeScanAb(datei, vorschau, vorgabe)
        if (obenRef.current) obenRef.current.scrollTop = 0
    }
    const speicherePdfs = async (dateien: File[]) => {
        for (const datei of dateien) {
            await speichere(datei, null).catch((fehler: unknown) => toast.error(
                fehler instanceof ScanNichtGespeichert ? fehler.message : `„${datei.name}“ konnte nicht gespeichert werden.`,
            ))
        }
    }

    return (
        <>
            {/* Hinter einem offenen Scan ist die Liste für Finger und VoiceOver nicht erreichbar. */}
            <div className="flex h-full flex-col bg-slate-50" inert={!!offen || kameraOffen}>
                <ListenKopf
                    icon={ScanLine}
                    titel="Dokumente scannen"
                    untertitel={rechte?.darfScannen ? artenSatz(rechte) : null}
                    onZurueck={() => zurueck(navigate, '/')}
                    info={(
                        <InfoButton titel="Dokumente scannen" className="h-12 w-12">
                            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                                <p>Dein Foto wird gespeichert und automatisch gelesen. Das Programm erkennt, was es ist und von welchem Lieferanten es kommt.</p>
                            </InfoAbschnitt>
                            <InfoAbschnitt titel="Was bewirkt das?">
                                <p>Erkannte Lieferscheine liegen direkt beim Lieferanten. Fehlt etwas, wird der Eintrag gelb: Du kannst es ergänzen oder dem Büro überlassen.</p>
                                <p className="mt-2">Du musst nicht warten. Auf jeder Seite der App sagen wir dir Bescheid, sobald der Scan gelesen ist. Lass die App nur offen, solange „Wird hochgeladen …“ dasteht. Das Lesen läuft danach auch bei geschlossener App weiter.</p>
                                <p className="mt-2">Was du scannen darfst, legt dein Administrator in den Rechten deiner Abteilung fest.</p>
                            </InfoAbschnitt>
                        </InfoButton>
                    )}
                />

                {lieferantId !== undefined && (
                    <div className="flex items-center gap-3 border-b border-slate-200 bg-white px-4 py-2">
                        <Building2 aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-500" />
                        <p className="min-w-0 flex-1 break-words text-sm text-slate-700">
                            Neue Scans kommen zu <strong className="font-semibold text-slate-900">{lieferantName ?? 'diesem Lieferanten'}</strong>.
                        </p>
                        <button
                            type="button"
                            onClick={() => navigate(ort.pathname, { replace: true })}
                            aria-label="Zuordnung zum Lieferanten entfernen"
                            className="min-h-12 shrink-0 rounded-lg px-2 text-sm font-semibold text-slate-700 underline underline-offset-4 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                        >
                            Entfernen
                        </button>
                    </div>
                )}

                <main ref={obenRef} className="min-h-0 flex-1 overflow-y-auto overflow-x-hidden p-4">
                    {darfNicht && (
                        <p className="mb-3 rounded-xl border border-slate-200 bg-white p-4 text-slate-700">
                            Du darfst keine Dokumente scannen. Wende dich an deinen Administrator.
                        </p>
                    )}
                    {!(darfNicht && liste.scans.length === 0) && <ScanListe liste={liste} onOeffnen={oeffne} />}
                </main>
                <p role="status" aria-label="Stand deiner Scans" className="sr-only">{liste.ansage}</p>

                {!darfNicht && <ScanLeiste onScannen={oeffneKamera} onPdf={dateien => void speicherePdfs(dateien)} />}
            </div>

            {offen && (
                <ScanDetail
                    // Neu aufbauen, sobald der Server etwas anderes sagt, z. B. „fertig gelesen“.
                    key={`${offen.id}-${offen.stand}`}
                    scan={offen}
                    rechte={rechte}
                    onSchliessen={schliesseDetail}
                    onGespeichert={liste.uebernehme}
                    onVeraltet={() => void liste.aktualisiere(offen.id)}
                />
            )}

            {kameraOffen && (
                <ScannerModal ref={scannerRef} onClose={schliesseKamera} onSave={speichere} />
            )}

            {meldung && !kameraOffen && !offen && (
                <NichtErlaubtDialog
                    key={meldung.id}
                    scan={meldung}
                    arten={rechte?.arten ?? []}
                    onGesehen={id => { liste.entferne(id); schliesseMeldung(id) }}
                    onAngenommen={scan => { liste.uebernehme(scan); schliesseMeldung(scan.id) }}
                    onSpaeter={schliesseMeldung}
                    onVeraltet={id => void liste.aktualisiere(id)}
                />
            )}
        </>
    )
}
