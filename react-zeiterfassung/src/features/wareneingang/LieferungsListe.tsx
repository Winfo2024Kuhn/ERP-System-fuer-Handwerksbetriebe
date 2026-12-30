import { useNavigate } from 'react-router-dom'
import { Loader2, PackageCheck, Truck } from 'lucide-react'
import { LadeFehler } from '../../components/LadeFehler'
import { LeerHinweis, ListenKarte } from '../../components/ListenKarte'
import { SuchEingabe } from '../../components/SuchFeld'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { useToast } from '../../components/ui/toast'
import { datumText } from '../dokumente-scannen/anzeige'
import { lieferscheinText } from './anzeige'
import { useLieferungen } from './useLieferungen'
import { kontrollAdresse } from './wareneingangWege'

/** Lieferungen, die noch niemand kontrolliert hat, neueste zuerst. */
export function LieferungsListe() {
    const navigate = useNavigate()
    const toast = useToast()
    const { suche, setSuche, stand, fehler, laedtMehr, mehrLaden, neuLaden } = useLieferungen()
    const mehr = () => void mehrLaden().then(satz => { if (satz) toast.error(satz) })

    return (
        <section aria-label="Lieferung auswählen" className="space-y-3">
            <h2 className="font-semibold text-slate-900">Kein Papier dabei? Lieferung auswählen</h2>
            <SuchEingabe wert={suche} onAendern={setSuche} label="Lieferung suchen" platzhalter="Lieferant oder Nummer" />

            {fehler && <LadeFehler text={fehler} onNeuLaden={neuLaden} />}
            {!stand && !fehler && (
                <div role="status" aria-label="Lieferungen werden geladen" className="space-y-3">
                    {[0, 1, 2].map(i => <div key={i} className="h-24 rounded-xl bg-slate-200 motion-safe:animate-pulse" />)}
                </div>
            )}
            {stand && !fehler && stand.eintraege.length === 0 && (
                <LeerHinweis icon={PackageCheck} text={suche.trim() ? 'Keine Lieferung gefunden.' : 'Alles kontrolliert. Gerade ist keine Lieferung offen.'} />
            )}

            {stand?.eintraege.map(l => (
                <ListenKarte key={l.id} icon={Truck} onClick={() => navigate(kontrollAdresse(l.id))}>
                    <p className="break-words font-semibold text-slate-900">{l.lieferantName}</p>
                    <p className="break-words text-sm text-slate-600">{lieferscheinText(l)}</p>
                    <p className="text-sm text-slate-500">Eingegangen am {datumText(l.eingegangenAm)}{l.ausEmail && <>, <span className="whitespace-nowrap">per E-Mail</span></>}</p>
                </ListenKarte>
            ))}

            {stand && stand.eintraege.length > 0 && (
                <p role="status" className="text-center text-sm text-slate-600">{stand.eintraege.length} von {stand.gesamt} Lieferungen</p>
            )}
            {stand && stand.eintraege.length < stand.gesamt && (
                <button type="button" onClick={mehr} disabled={laedtMehr} className={ZWEITKNOPF}>
                    {laedtMehr && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                    Mehr laden
                </button>
            )}
        </section>
    )
}
