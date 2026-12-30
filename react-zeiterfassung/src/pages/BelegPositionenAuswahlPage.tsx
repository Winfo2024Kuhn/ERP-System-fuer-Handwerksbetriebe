import { useEffect, useState } from 'react'
import { AlertTriangle, ListChecks, Loader2 } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { ListenKopf } from '../components/ListenKopf'
import { useToast } from '../components/ui/toast'
import { PositionsListe } from '../features/dokumente-scannen/PositionsListe'
import { ApiFehler } from '../lib/apiAnfrage'
import { ladeScan, speichereAenderung, speicherePositionen } from '../features/dokumente-scannen/scanApi'
import { scanSeiteOffen } from '../features/dokumente-scannen/scanBeobachter'
import { SCAN_SEITE } from '../features/dokumente-scannen/scanWege'
import { useBelegPositionen } from '../features/dokumente-scannen/useBelegPositionen'
import { zurueck } from '../lib/zurueck'

/** „Nur Teile“ am Kassenbon: Der Nutzer hakt an, welche Positionen für die Firma sind. */
export default function BelegPositionenAuswahlPage() {
    const id = Number(useParams<{ id: string }>().id)
    const navigate = useNavigate()
    const toast = useToast()
    const { beleg, fehler, gewaehlt, setGewaehlt, schalte } = useBelegPositionen(id)
    const [speichert, setSpeichert] = useState(false)
    const zurListe = () => zurueck(navigate, SCAN_SEITE)

    // Gehört zur Scan-Seite: Was hier fertig wird, steht gleich danach in der Liste.
    useEffect(() => scanSeiteOffen(), [])

    const speichere = async (arbeit: () => Promise<unknown>, erfolg: string) => {
        setSpeichert(true)
        try {
            await arbeit()
            toast.success(erfolg)
            zurListe()
        } catch (f) {
            toast.error(f instanceof ApiFehler ? f.message : 'Die Auswahl konnte nicht gespeichert werden.')
            setSpeichert(false)
        }
    }
    const ganzFuerFirma = () => speichere(async () => {
        const { art, lieferantId, version } = await ladeScan(id)
        await speichereAenderung(id, { art: art ?? 'BELEG', lieferantId, aufteilung: 'VOLLSTAENDIG', version })
    }, 'Beleg gespeichert.')

    const gelesen = beleg?.kiAnalyseStatus === 'DONE' || beleg?.kiAnalyseStatus === 'FAILED'

    return (
        <div className="flex h-full flex-col bg-slate-50">
            <ListenKopf
                icon={ListChecks}
                titel="Positionen auswählen"
                untertitel={beleg?.belegNummer ? `Beleg ${beleg.belegNummer}` : 'Was ist für die Firma?'}
                onZurueck={zurListe}
            />

            {gelesen && beleg.positionen.length > 0 && (
                <PositionsListe
                    positionen={beleg.positionen}
                    gewaehlt={gewaehlt}
                    onSchalte={schalte}
                    onAlle={setGewaehlt}
                    speichert={speichert}
                    onSpeichern={() => void speichere(() => speicherePositionen(id, [...gewaehlt]), 'Auswahl gespeichert.')}
                />
            )}

            {gelesen && beleg.positionen.length === 0 && (
                <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
                    <AlertTriangle aria-hidden="true" className="h-10 w-10 text-amber-600" />
                    <p className="font-semibold text-slate-900">Keine Positionen gelesen</p>
                    <p className="text-sm text-slate-600">Ist alles für die Firma, tippe auf den Knopf.</p>
                    <button
                        type="button"
                        onClick={() => void ganzFuerFirma()}
                        disabled={speichert}
                        className="min-h-14 w-full max-w-sm rounded-xl bg-rose-600 px-4 text-lg font-bold text-white active:bg-rose-700 disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2"
                    >
                        Ganz für die Firma
                    </button>
                    <p className="text-sm text-slate-600">Du kannst es auch dem Büro überlassen.</p>
                </div>
            )}

            {!gelesen && (
                <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
                    {fehler?.endgueltig
                        ? <AlertTriangle aria-hidden="true" className="h-10 w-10 text-amber-600" />
                        : <Loader2 aria-hidden="true" className="h-10 w-10 text-rose-600 motion-safe:animate-spin" />}
                    <p role="status" className="font-medium text-slate-900">{fehler ? fehler.text : 'Die Positionen werden gelesen …'}</p>
                    {!fehler && <p className="text-sm text-slate-600">Das dauert meist nur ein paar Sekunden.</p>}
                </div>
            )}
        </div>
    )
}
