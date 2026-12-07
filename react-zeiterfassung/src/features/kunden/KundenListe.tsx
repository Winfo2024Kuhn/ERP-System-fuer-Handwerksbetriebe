import { MapPin, Phone, Users } from 'lucide-react'
import { LeerHinweis, ListenKarte } from '../../components/ListenKarte'
import { anrufbareNummer } from '../../lib/telefon'
import type { Kunde } from './kunde'

interface Props {
    kunden: Kunde[]
    onWaehle: (id: number) => void
}

/** Liste der Kunden in der Handy-App; ein Tipp öffnet den Kunden. */
export function KundenListe({ kunden, onWaehle }: Props) {
    return (
        <div className="p-4 space-y-2">
            {kunden.map(kunde => {
                // Festnetz zuerst, sonst Handy – eine reine Vorwahl zählt nicht als Nummer.
                const nummer = anrufbareNummer(kunde.telefon) ?? anrufbareNummer(kunde.mobiltelefon)
                return (
                    <ListenKarte key={kunde.id} icon={Users} onClick={() => onWaehle(kunde.id)}>
                        <p className="text-slate-900 font-medium truncate">{kunde.name}</p>
                        {kunde.ort && (
                            <p className="text-slate-500 text-sm flex items-center gap-1">
                                <MapPin aria-hidden="true" className="w-3 h-3 flex-shrink-0" />
                                <span className="truncate">{kunde.ort}</span>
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
            })}
            {kunden.length === 0 && <LeerHinweis icon={Users} text="Keine Kunden gefunden" />}
        </div>
    )
}
