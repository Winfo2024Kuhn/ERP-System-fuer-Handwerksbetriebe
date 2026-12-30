import { Search } from 'lucide-react'

interface Props {
    wert: string
    onAendern: (wert: string) => void
    platzhalter: string
    /** Name für Screenreader, z. B. „Projekt suchen“. */
    label: string
}

/** Suchfeld ohne Rahmen, für die Mitte einer Seite. Entprellt wird im Lade-Hook. */
export function SuchEingabe({ wert, onAendern, platzhalter, label }: Props) {
    return (
        <div className="relative">
            <Search aria-hidden="true" className="absolute left-3 top-1/2 -translate-y-1/2 w-5 h-5 text-slate-400" />
            <input
                type="text"
                value={wert}
                onChange={(e) => onAendern(e.target.value)}
                placeholder={platzhalter}
                aria-label={label}
                className="w-full pl-10 pr-4 py-3 bg-slate-50 border border-slate-200 rounded-xl text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-rose-500"
            />
        </div>
    )
}

/** Suchfeld unter dem Kopf der Listen-Seiten der Handy-App. */
export function SuchFeld(props: Props) {
    return <div className="p-4 bg-white border-b border-slate-100"><SuchEingabe {...props} /></div>
}
