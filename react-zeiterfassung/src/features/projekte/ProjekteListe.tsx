import { Briefcase, ChevronRight, MapPin } from 'lucide-react'
import { LeerHinweis, ListenKarte } from '../../components/ListenKarte'
import { ProjektArtChip } from '../../components/ProjektArtChip'
import type { Projekt } from './projekt'

interface Props {
    projekte: Projekt[]
    onWaehle: (id: number) => void
}

/** Liste der offenen Projekte in der Handy-App; ein Tipp öffnet das Projekt. */
export function ProjekteListe({ projekte, onWaehle }: Props) {
    return (
        <div className="p-4 space-y-2">
            {projekte.map(projekt => (
                <ListenKarte key={projekt.id} icon={Briefcase} onClick={() => onWaehle(projekt.id)} rechts={<NummerUndPfeil nummer={projekt.projektNummer} />}>
                    <div className="flex items-center gap-2 mb-0.5">
                        <p className="text-slate-900 font-medium truncate">{projekt.name}</p>
                        <ProjektArtChip art={projekt.projektArt} />
                    </div>
                    <p className="text-slate-500 text-sm truncate">{projekt.kundenName}</p>
                    {projekt.kundenOrt && (
                        <p className="text-slate-400 text-xs flex items-center gap-1 mt-1">
                            <MapPin aria-hidden="true" className="w-3 h-3 flex-shrink-0" />
                            <span className="truncate">{projekt.kundenOrt}</span>
                        </p>
                    )}
                </ListenKarte>
            ))}
            {projekte.length === 0 && <LeerHinweis icon={Briefcase} text="Keine Projekte gefunden" />}
        </div>
    )
}

function NummerUndPfeil({ nummer }: { nummer: string }) {
    return (
        <div className="flex flex-shrink-0 flex-col items-end gap-1">
            <span className="text-xs text-slate-500 bg-slate-100 px-2 py-1 rounded whitespace-nowrap">{nummer}</span>
            <ChevronRight aria-hidden="true" className="w-4 h-4 text-slate-400" />
        </div>
    )
}
