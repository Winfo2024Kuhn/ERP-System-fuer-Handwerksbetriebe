import { ChevronRight, MapPin, Phone, Truck } from 'lucide-react'
import { anrufbareNummer } from '../../lib/telefon'
import type { Lieferant } from './lieferant'

interface Props {
    lieferanten: Lieferant[]
    onWaehle: (id: number) => void
}

/** Liste der Lieferanten in der Handy-App; ein Tipp öffnet den Lieferanten. */
export function LieferantenListe({ lieferanten, onWaehle }: Props) {
    if (lieferanten.length === 0) {
        return (
            <div className="p-4">
                <div className="text-center py-12 text-slate-500">
                    <Truck aria-hidden="true" className="w-12 h-12 mx-auto mb-3 opacity-30" />
                    <p>Keine Lieferanten gefunden</p>
                </div>
            </div>
        )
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
        <button
            type="button"
            onClick={() => onWaehle(lieferant.id)}
            className="w-full bg-white border border-slate-200 rounded-xl p-4 text-left transition-colors hover:border-rose-200 hover:shadow-sm active:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            <div className="flex items-center gap-3">
                <div className="w-12 h-12 bg-rose-50 rounded-xl flex items-center justify-center flex-shrink-0">
                    <Truck aria-hidden="true" className="w-5 h-5 text-rose-600" />
                </div>
                {/* Kürzung gewollt: die Detailseite zeigt den vollen Text. */}
                <div className="flex-1 min-w-0" data-kuerzung-erlaubt>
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
                </div>
                <ChevronRight aria-hidden="true" className="w-4 h-4 flex-shrink-0 text-slate-400" />
            </div>
        </button>
    )
}
