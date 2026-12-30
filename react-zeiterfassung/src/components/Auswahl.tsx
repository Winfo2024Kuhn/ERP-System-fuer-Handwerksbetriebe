import { Check } from 'lucide-react'
import { cn } from '../lib/utils'

interface Props<T extends string | number> {
    name: string
    optionen: { wert: T; text: string; hinweis?: string }[]
    wert: T | null
    onWahl: (wert: T) => void
}

/** Wenige Möglichkeiten untereinander, eine wählbar. Große Tippflächen statt Klappliste. */
export function Auswahl<T extends string | number>({ name, optionen, wert, onWahl }: Props<T>) {
    return (
        <div role="radiogroup" aria-label={name} className="space-y-2">
            {optionen.map(option => {
                const gewaehlt = option.wert === wert
                return (
                    <label
                        key={option.wert}
                        className={cn(
                            'relative flex min-h-12 cursor-pointer items-center gap-3 rounded-xl border px-4 py-2.5 focus-within:ring-2 focus-within:ring-rose-500',
                            gewaehlt ? 'border-rose-600 bg-rose-50' : 'border-slate-300 bg-white active:bg-slate-100',
                        )}
                    >
                        <input
                            type="radio"
                            name={name}
                            className="sr-only"
                            aria-label={option.text}
                            checked={gewaehlt}
                            onChange={() => onWahl(option.wert)}
                        />
                        <span className="min-w-0 flex-1">
                            <span className="block break-words font-medium text-slate-900">{option.text}</span>
                            {option.hinweis && <span className="block text-sm text-slate-600">{option.hinweis}</span>}
                        </span>
                        <span aria-hidden="true" className={cn('flex h-6 w-6 shrink-0 items-center justify-center rounded-full border', gewaehlt ? 'border-rose-600 bg-rose-600 text-white' : 'border-slate-400')}>
                            {gewaehlt && <Check className="h-4 w-4" />}
                        </span>
                    </label>
                )
            })}
        </div>
    )
}
