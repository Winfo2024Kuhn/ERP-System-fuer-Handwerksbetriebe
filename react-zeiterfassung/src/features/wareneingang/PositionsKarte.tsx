import { AlertTriangle, Camera, ChevronRight, Clock, XCircle } from 'lucide-react'
import { cn } from '../../lib/utils'
import { alsMenge, hinweisAnzeige, MANGEL_TEXT, mengeText, vorbelegung, type PositionsEingabe } from './kontrolle'
import type { Position } from './wareneingang'

interface Props {
    /** `null` bei einer ergänzten Position. */
    position: Position | null
    eingabe: PositionsEingabe | undefined
    fotos: number
    onOeffnen: () => void
}

/** Eine Position im Vergleich: bestellt, laut Lieferschein, angekommen. Antippen öffnet das Sheet. */
export function PositionsKarte({ position, eingabe, fotos, onOeffnen }: Props) {
    const stand = eingabe ?? vorbelegung(position!)
    const mangel = stand.mangel
    const hinweis = position && hinweisAnzeige(position.hinweis)
    const angaben = position && [position.abmessung, position.werkstoff, position.artikelnummer && `Art.-Nr. ${position.artikelnummer}`].filter(Boolean).join(' · ')
    const mengen: [string, string][] = [
        ['Bestellt', mengeText(position?.bestellt ?? null, position?.bestelltEinheit ?? position?.einheit ?? null)],
        ['Laut Lieferschein', mengeText(alsMenge(stand.lautLieferschein), stand.einheit)],
        ['Angekommen', mengeText(alsMenge(stand.angekommen), stand.einheit)],
    ]
    return (
        <button
            type="button"
            onClick={onOeffnen}
            className={cn(
                'w-full rounded-xl border p-4 text-left active:bg-slate-100 disabled:opacity-60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                mangel ? 'border-red-300 bg-red-50' : hinweis?.ton === 'gelb' ? 'border-amber-300 bg-amber-50' : 'border-slate-200 bg-white',
            )}
        >
            <span className="flex items-start gap-2">
                <span className="min-w-0 flex-1">
                    <span className="block hyphens-auto break-words font-semibold text-slate-900">{stand.bezeichnung}</span>
                    {angaben && <span className="block break-words text-sm text-slate-600">{angaben}</span>}
                </span>
                <ChevronRight aria-hidden="true" className="mt-0.5 h-5 w-5 shrink-0 text-slate-400" />
            </span>
            {hinweis && (
                <span className={cn('mt-1.5 flex items-start gap-1.5 text-sm font-medium', hinweis.ton === 'gelb' ? 'text-amber-900' : 'text-slate-600')}>
                    {hinweis.ton === 'gelb' ? <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" /> : <Clock aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />}
                    <span>{hinweis.text}</span>
                </span>
            )}
            <span className="mt-3 grid grid-cols-3 gap-2">
                {mengen.map(([name, menge]) => (
                    <span key={name} className="flex min-w-0 flex-col justify-between">
                        <span className="block text-xs text-slate-600">{name}</span>
                        {/* Lange Mengen kleiner, damit sie vor der Einheit umbrechen und nicht mitten in der Zahl. */}
                        <span className={cn('block break-words leading-6 tabular-nums text-slate-900', menge.length > 11 ? 'text-sm' : name === 'Angekommen' ? 'text-lg' : 'text-base', name === 'Angekommen' ? 'font-bold' : 'font-medium')}>{menge.replace('\u00a0', ' ')}</span>
                    </span>
                ))}
            </span>
            {!!position?.schonGeliefert && (
                <span className="mt-2 block text-sm text-slate-600">Früher schon geliefert: {mengeText(position.schonGeliefert, position.bestelltEinheit ?? position.einheit)}</span>
            )}
            {mangel && (
                <span className="mt-3 flex items-start gap-1.5 text-sm font-semibold text-red-800">
                    <XCircle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                    <span>{MANGEL_TEXT[mangel]}</span>
                </span>
            )}
            {stand.bemerkung.trim() && <span className="mt-1 block break-words text-sm text-slate-700">{stand.bemerkung}</span>}
            {fotos > 0 && (
                <span className="mt-1 flex items-center gap-1.5 text-sm text-slate-700"><Camera aria-hidden="true" className="h-4 w-4 shrink-0" />{fotos === 1 ? '1 Foto' : `${fotos} Fotos`}</span>
            )}
        </button>
    )
}
