import { Loader2 } from 'lucide-react'
import { cn } from '../../lib/utils'
import { betragText } from './anzeige'
import { summen, type Position } from './positionen'

const KNOPF = 'min-h-12 rounded-xl border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-900 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500'
const angaben = (p: Position) => [
    p.menge !== null && `${p.menge.toLocaleString('de-DE')}${p.einheit ? ` ${p.einheit}` : ''}`,
    p.einzelpreis !== null && `je ${betragText(p.einzelpreis)}`,
    p.mwstSatz !== null && `${p.mwstSatz.toLocaleString('de-DE')} % MwSt`,
].filter(Boolean).join(' · ')

interface Props {
    positionen: Position[]
    gewaehlt: ReadonlySet<number>
    onSchalte: (id: number) => void
    onAlle: (ids: Set<number>) => void
    speichert: boolean
    onSpeichern: () => void
}

/** Positionen zum Anhaken mit Summe und „Speichern“ fest unten. */
export function PositionsListe({ positionen, gewaehlt, onSchalte, onAlle, speichert, onSpeichern }: Props) {
    const summe = summen(positionen, gewaehlt)
    return (
        <>
            <div className="flex items-center justify-between gap-2 border-b border-slate-200 bg-white px-4 py-2">
                <p className="text-sm text-slate-600">{gewaehlt.size} von {positionen.length} ausgewählt</p>
                <div className="flex gap-2">
                    <button type="button" onClick={() => onAlle(new Set(positionen.map(p => p.id)))} className={KNOPF}>Alle</button>
                    <button type="button" onClick={() => onAlle(new Set())} className={KNOPF}>Keine</button>
                </div>
            </div>

            <main className="min-h-0 flex-1 space-y-2 overflow-y-auto overflow-x-hidden p-4">
                {positionen.map(position => {
                    const an = gewaehlt.has(position.id)
                    return (
                        <label
                            key={position.id}
                            className={cn(
                                'flex min-h-14 cursor-pointer items-start gap-3 rounded-xl border p-3 focus-within:ring-2 focus-within:ring-rose-500',
                                an ? 'border-rose-600 bg-rose-50' : 'border-slate-300 bg-white active:bg-slate-100',
                            )}
                        >
                            <input type="checkbox" checked={an} onChange={() => onSchalte(position.id)} className="mt-0.5 h-5 w-5 shrink-0 accent-rose-600" />
                            <span className="min-w-0 flex-1">
                                <span className="block break-words font-medium text-slate-900">{position.beschreibung}</span>
                                <span className="block text-sm text-slate-600">{angaben(position)}</span>
                            </span>
                            <span className="shrink-0 font-semibold tabular-nums text-slate-900">
                                {position.betragBrutto === null ? '–' : betragText(position.betragBrutto)}
                            </span>
                        </label>
                    )
                })}
            </main>

            <footer className="space-y-3 border-t border-slate-200 bg-white p-4">
                <dl className="grid grid-cols-3 gap-2 text-center">
                    {[['Netto', summe.netto], ['MwSt', summe.mwst], ['Brutto', summe.brutto]].map(([name, betrag]) => (
                        <div key={name}>
                            <dt className="text-xs text-slate-600">{name}</dt>
                            <dd className="font-semibold tabular-nums text-slate-900">{betragText(Number(betrag))}</dd>
                        </div>
                    ))}
                </dl>
                {summe.jeSatz.length > 1 && (
                    <p className="text-center text-xs text-slate-600">
                        MwSt: {summe.jeSatz.map(([satz, betrag]) => `${satz.toLocaleString('de-DE')} %: ${betragText(betrag)}`).join(' · ')}
                    </p>
                )}
                <button
                    type="button"
                    onClick={onSpeichern}
                    disabled={speichert}
                    className="flex min-h-14 w-full items-center justify-center gap-2 rounded-xl bg-rose-600 text-lg font-bold text-white active:bg-rose-700 disabled:bg-slate-200 disabled:text-slate-500 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2"
                >
                    {speichert && <Loader2 aria-hidden="true" className="h-5 w-5 motion-safe:animate-spin" />}
                    Speichern
                </button>
            </footer>
        </>
    )
}
