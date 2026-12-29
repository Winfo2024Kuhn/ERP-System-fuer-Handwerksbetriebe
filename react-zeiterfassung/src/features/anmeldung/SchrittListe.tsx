import type { LucideIcon } from 'lucide-react'

export interface Schritt {
    titel: string
    text?: string
    /** Symbol, nach dem man auf dem Handy sucht. */
    symbol?: LucideIcon
}

/** Nummerierte Schritte einer kurzen Anleitung. */
export function SchrittListe({ schritte }: { schritte: Schritt[] }) {
    return (
        // role="list": Safari liest eine Liste ohne Aufzählungszeichen sonst nicht als Liste vor.
        <ol role="list" className="space-y-4">
            {schritte.map(({ titel, text, symbol: Symbol }, index) => (
                <li key={titel} className="flex items-start gap-3">
                    <span aria-hidden="true" className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-rose-50 text-sm font-semibold tabular-nums text-rose-700">
                        {index + 1}
                    </span>
                    <div className="min-w-0 flex-1 pt-0.5">
                        <p className="text-sm font-medium text-slate-900">{titel}</p>
                        {text && <p className="mt-0.5 text-sm text-slate-600">{text}</p>}
                    </div>
                    {Symbol && (
                        <span aria-hidden="true" className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-slate-200 bg-slate-50 text-slate-700">
                            <Symbol className="h-5 w-5" />
                        </span>
                    )}
                </li>
            ))}
        </ol>
    )
}
