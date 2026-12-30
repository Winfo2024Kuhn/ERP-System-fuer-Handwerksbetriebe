import type { ReactNode } from 'react'
import { ChevronRight, type LucideIcon } from 'lucide-react'

/** Rahmen für eine breite Kachel der Startseite, bei Bedarf mit Hinweiszeilen darunter. */
export function KachelRahmen({ children }: { children: ReactNode }) {
    return <div className="overflow-hidden rounded-xl border border-slate-200 bg-white">{children}</div>
}

/** Der große Teil: Symbol, Name, kurze Zeile dazu. Ein Tipp öffnet die Seite. */
export function KachelKnopf({ icon: Icon, titel, text, onClick }: { icon: LucideIcon; titel: string; text: string; onClick: () => void }) {
    return (
        <button
            type="button"
            onClick={onClick}
            className="flex w-full items-center gap-4 p-4 text-left active:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
        >
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-rose-50">
                <Icon aria-hidden="true" className="h-5 w-5 text-rose-600" />
            </span>
            <span className="min-w-0 flex-1">
                <span className="block font-semibold text-slate-900">{titel}</span>
                <span className="block text-sm text-slate-500">{text}</span>
            </span>
            <ChevronRight aria-hidden="true" className="h-5 w-5 shrink-0 text-slate-400" />
        </button>
    )
}

const TON = {
    rot: 'border-red-200 bg-red-50 text-red-800 active:bg-red-100',
    ruhig: 'border-slate-200 bg-slate-50 text-slate-700 active:bg-slate-100',
}

/** Hinweis unter der Kachel: Hier will jemand nachsehen, was hängen geblieben ist. */
export function KachelZeile({ icon: Icon, text, ton, onClick }: { icon: LucideIcon; text: string; ton: keyof typeof TON; onClick: () => void }) {
    return (
        <button
            type="button"
            onClick={onClick}
            className={`flex min-h-12 w-full items-center gap-2 border-t px-4 text-left text-sm font-medium first:border-t-0 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 ${TON[ton]}`}
        >
            <Icon aria-hidden="true" className="h-4 w-4 shrink-0" />
            <span className="flex-1">{text}</span>
            <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0" />
        </button>
    )
}
