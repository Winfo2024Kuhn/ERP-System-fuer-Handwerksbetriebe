import { FileText, MapPin } from 'lucide-react'
import { LeerHinweis, ListenKarte } from '../../components/ListenKarte'
import type { Anfrage } from './anfrage'

interface Props {
    anfragen: Anfrage[]
    onWaehle: (id: number) => void
}

/** Liste der offenen Anfragen in der Handy-App; ein Tipp öffnet die Anfrage. */
export function AnfragenListe({ anfragen, onWaehle }: Props) {
    return (
        <div className="p-4 space-y-2">
            {anfragen.map(anfrage => {
                const ort = anfrage.projektOrt || anfrage.kundenOrt
                return (
                    <ListenKarte key={anfrage.id} icon={FileText} onClick={() => onWaehle(anfrage.id)}>
                        <p className="text-slate-900 font-medium truncate">{anfrage.bauvorhaben}</p>
                        <p className="text-slate-500 text-sm truncate">{anfrage.kundenName}</p>
                        {ort && (
                            <p className="text-slate-400 text-xs flex items-center gap-1 mt-1">
                                <MapPin aria-hidden="true" className="w-3 h-3 flex-shrink-0" />
                                <span className="truncate">{ort}</span>
                            </p>
                        )}
                    </ListenKarte>
                )
            })}
            {anfragen.length === 0 && <LeerHinweis icon={FileText} text="Keine Anfragen gefunden" />}
        </div>
    )
}
