import { useState } from 'react'
import { Plus } from 'lucide-react'
import { ZWEITKNOPF } from '../../components/ui/knoepfe'
import { neueKennung } from '../../services/dateiSpeicher'
import { FotoAuswahl } from './FotoAuswahl'
import { NochKeinePositionen } from './NochKeinePositionen'
import { MAX_FOTOS, MAX_POSITIONEN, neueEingabe, teileAuf, vorbelegung } from './kontrolle'
import { PositionsKarte } from './PositionsKarte'
import { PositionSheet } from './PositionSheet'
import type { useKontrolle } from './useKontrolle'
import type { Position } from './wareneingang'

type Stand = ReturnType<typeof useKontrolle>

/** Alle Positionen einer Lieferung, Abweichungen zuerst, dazu Ergänztes und Fotos zur ganzen Lieferung. */
export function KontrollListe({ stand, lage }: { stand: Stand; lage: NonNullable<Stand['lage']> }) {
    const { detail: { positionen }, entwurf: { eingaben }, fotos } = lage
    /** Kennung der offenen Position, bei einer neuen eine frische. */
    const [offenId, setOffenId] = useState<string | null>(null)
    const { abweichend, uebrige } = teileAuf(positionen)
    const ergaenzte = eingaben.filter(e => e.ergaenzt)
    const frei = MAX_FOTOS - fotos.length
    const eingabeVon = (id: string) => eingaben.find(e => e.id === id)
    const fotosVon = (id: string | null) => fotos.filter(f => f.position === id)

    const karte = (id: string, position: Position | null) => (
        <PositionsKarte key={id} position={position} eingabe={eingabeVon(id)} fotos={fotosVon(id).length} onOeffnen={() => setOffenId(id)} />
    )
    const gruppe = (titel: string, karten: React.ReactNode[]) => karten.length > 0 && (
        <section aria-label={titel} className="space-y-3">
            <h2 className="font-semibold text-slate-900">{titel}{karten.length > 1 && <span className="font-normal text-slate-600"> ({karten.length})</span>}</h2>
            {karten}
        </section>
    )
    const offenePosition = positionen.find(p => p.schluessel === offenId) ?? null

    return (
        // Während des Sendens gesperrt: Was jetzt noch dazukäme, wäre in der Kontrolle nicht dabei.
        <fieldset disabled={stand.sendet} className="min-w-0 space-y-5">
            {(stand.wirdGelesen || positionen.length === 0) && <NochKeinePositionen stand={stand} />}
            {gruppe('Bitte genau ansehen', abweichend.map(p => karte(p.schluessel, p)))}
            {gruppe(abweichend.length > 0 ? 'Weitere Positionen' : 'Positionen', uebrige.map(p => karte(p.schluessel, p)))}
            {gruppe('Von dir ergänzt', ergaenzte.map(e => karte(e.id, null)))}
            {!stand.wirdGelesen && ergaenzte.length < MAX_POSITIONEN - positionen.length && (
                <button type="button" onClick={() => setOffenId(`neu-${neueKennung()}`)} className={ZWEITKNOPF}>
                    <Plus aria-hidden="true" className="h-5 w-5" />
                    Position hinzufügen
                </button>
            )}
            <section aria-label="Fotos zur ganzen Lieferung" className="space-y-2">
                <h2 className="font-semibold text-slate-900">Fotos zur ganzen Lieferung <span className="font-normal text-slate-600">(freiwillig)</span></h2>
                <FotoAuswahl fotos={fotosVon(null)} frei={frei} onNeu={dateien => stand.fotografiere(dateien, null)} onEntfernen={id => void stand.entferneFotos([id])} />
            </section>

            {offenId !== null && !stand.sendet && (
                <PositionSheet
                    key={offenId}
                    position={offenePosition}
                    anfang={eingabeVon(offenId) ?? (offenePosition ? vorbelegung(offenePosition) : neueEingabe(offenId))}
                    entfernbar={!offenePosition && !!eingabeVon(offenId)}
                    fotos={fotosVon(offenId)}
                    freieFotos={frei}
                    onFotos={dateien => stand.fotografiere(dateien, offenId)}
                    onFotosEntfernen={ids => void stand.entferneFotos(ids)}
                    onUebernehmen={stand.uebernehme}
                    onEntfernen={() => void stand.entfernePosition(offenId)}
                    onSchliessen={() => setOffenId(null)}
                />
            )}
        </fieldset>
    )
}
