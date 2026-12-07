import type { ReactNode } from 'react'
import { ChevronRight, Loader2, type LucideIcon } from 'lucide-react'

interface Props {
    icon: LucideIcon
    onClick: () => void
    /** Texte in der Mitte; lange Texte dort mit `truncate` kürzen (die Detailseite zeigt alles). */
    children: ReactNode
    /** Inhalt rechts, Standard ist der Pfeil. */
    rechts?: ReactNode
}

/** Eine Zeile in den Listen der Handy-App (Projekte, Anfragen, Kunden, Lieferanten). Ein Tipp öffnet den Eintrag. */
export function ListenKarte({ icon: Icon, onClick, children, rechts }: Props) {
    return (
        <button
            type="button"
            onClick={onClick}
            className="w-full bg-white border border-slate-200 rounded-xl p-4 text-left transition-colors hover:border-rose-200 hover:shadow-sm active:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            <div className="flex items-center gap-3">
                <div className="w-12 h-12 bg-rose-50 rounded-xl flex items-center justify-center flex-shrink-0">
                    <Icon aria-hidden="true" className="w-5 h-5 text-rose-600" />
                </div>
                {/* Kürzung gewollt: die Detailseite zeigt den vollen Text. */}
                <div className="flex-1 min-w-0" data-kuerzung-erlaubt>
                    {children}
                </div>
                {rechts ?? <ChevronRight aria-hidden="true" className="w-4 h-4 flex-shrink-0 text-slate-400" />}
            </div>
        </button>
    )
}

/** Leere Liste: Symbol und Satz, klar verschieden vom Laden. */
export function LeerHinweis({ icon: Icon, text }: { icon: LucideIcon; text: string }) {
    return (
        <div className="text-center py-12 text-slate-500">
            <Icon aria-hidden="true" className="w-12 h-12 mx-auto mb-3 opacity-30" />
            <p>{text}</p>
        </div>
    )
}

/** Ladekreis für Liste oder Detail. */
export function LadeKreis({ label }: { label: string }) {
    return (
        <div className="flex justify-center py-12" role="status" aria-label={label}>
            <Loader2 aria-hidden="true" className="w-8 h-8 animate-spin text-rose-600" />
        </div>
    )
}
