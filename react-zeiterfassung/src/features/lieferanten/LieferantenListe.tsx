import { MapPin, Phone, Truck } from 'lucide-react'
import { LeerHinweis, ListenKarte } from '../../components/ListenKarte'
import { anrufbareNummer } from '../../lib/telefon'
import type { Lieferant } from './lieferant'

interface Props {
    lieferanten: Lieferant[]
    onWaehle: (id: number) => void
}

/** Liste der Lieferanten in der Handy-App; ein Tipp öffnet den Lieferanten. */
export function LieferantenListe({ lieferanten, onWaehle }: Props) {
    if (lieferanten.length === 0) {
        return <div className="p-4"><LeerHinweis icon={Truck} text="Keine Lieferanten gefunden" /></div>
    }
    return (
        <div className="p-4 space-y-2">
            {lieferanten.map(lieferant => (
                <LieferantZeile key={lieferant.id} lieferant={lieferant} onWaehle={onWaehle} />
            ))}
        </div>
    )
}

function LieferantZeile({ lieferant, onWaehle }: { lieferant: Lieferant; onWaehle: (id: number) => void }) {
    // Festnetz zuerst, sonst Handy – eine reine Vorwahl zählt nicht als Nummer.
    const nummer = anrufbareNummer(lieferant.telefon) ?? anrufbareNummer(lieferant.mobiltelefon)
    return (
        <ListenKarte icon={Truck} onClick={() => onWaehle(lieferant.id)}>
            <p className="text-slate-900 font-medium truncate">{lieferant.lieferantenname}</p>
            {lieferant.aliasName && (
                <p className="text-slate-600 text-sm truncate">auch: {lieferant.aliasName}</p>
            )}
            {lieferant.ort && (
                <p className="text-slate-500 text-sm flex items-center gap-1">
                    <MapPin aria-hidden="true" className="w-3 h-3 flex-shrink-0" />
                    <span className="truncate">{lieferant.ort}</span>
                </p>
            )}
            {nummer && (
                <p className="text-slate-400 text-xs flex items-center gap-1 mt-1">
                    <Phone aria-hidden="true" className="w-3 h-3 flex-shrink-0" />
                    <span className="truncate">{nummer}</span>
                </p>
            )}
        </ListenKarte>
    )
}
