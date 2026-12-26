import { Ban, Calendar, Check, Clock, FileText, Loader2, Plane, Stethoscope, Undo2, WifiOff, X, type LucideIcon } from 'lucide-react'
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button'
import { cn } from '../../lib/utils'
import { statusLabel, STATUS_LABELS, typLabel, zeitraumKurz, type AntragStatus, type AntragTyp } from '../../lib/urlaubsantrag'
import type { AntragFilter, MeinAntrag } from './meineAntraegeApi'
import { useMeineAntraege } from './useMeineAntraege'

const FILTER: AntragFilter[] = ['ALLE', ...Object.keys(STATUS_LABELS) as AntragStatus[]]

const LEER: Record<AntragFilter, string> = {
    ALLE: 'Du hast noch keinen Antrag gestellt.',
    OFFEN: 'Du hast keinen offenen Antrag.',
    GENEHMIGT: 'Kein Antrag ist genehmigt.',
    ABGELEHNT: 'Kein Antrag wurde abgelehnt.',
    STORNIERT: 'Kein Antrag ist storniert.',
}

const STATUS: Record<AntragStatus, { symbol: LucideIcon; farbe: string }> = {
    OFFEN: { symbol: Clock, farbe: 'border-amber-200 bg-amber-50 text-amber-800' },
    GENEHMIGT: { symbol: Check, farbe: 'border-emerald-200 bg-emerald-50 text-emerald-800' },
    ABGELEHNT: { symbol: X, farbe: 'border-rose-200 bg-rose-50 text-rose-800' },
    STORNIERT: { symbol: Ban, farbe: 'border-slate-200 bg-slate-100 text-slate-700' },
}

const ART_SYMBOL: Record<AntragTyp, LucideIcon> = { URLAUB: Plane, KRANKHEIT: Stethoscope, FORTBILDUNG: FileText, ZEITAUSGLEICH: Clock }

const KNOPF = 'flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-slate-300 bg-white px-3 text-sm font-semibold text-slate-700 transition-all active:scale-[0.98] disabled:opacity-60'

/** Alle eigenen Anträge, auch vergangene. Wörter und Rückfragen wie am PC unter „Urlaubsanträge“. */
export function MeineAntraege({ onGeaendert }: { onGeaendert: () => void }) {
    const { filter, waehleFilter, eintraege, laedt, fehler, laeuftId, zurueckziehen, gibtMehr, mehrLaden, neuLaden } = useMeineAntraege(onGeaendert)
    const leer = eintraege.length === 0
    return (
        <div className="space-y-4">
            <div className="flex items-start gap-1">
                <div role="group" aria-label="Stand" className="flex flex-1 flex-wrap gap-2">
                    {FILTER.map(wert => (
                        <button
                            key={wert}
                            type="button"
                            aria-pressed={filter === wert}
                            onClick={() => waehleFilter(wert)}
                            className={cn('min-h-11 rounded-full border px-4 text-sm font-medium', filter === wert ? 'border-rose-600 bg-rose-600 text-white' : 'border-slate-200 bg-white text-slate-700')}
                        >
                            {wert === 'ALLE' ? 'Alle' : statusLabel(wert)}
                        </button>
                    ))}
                </div>
                <InfoButton titel="Zurückziehen" className="h-11 w-11">
                    <InfoAbschnitt titel="Was passiert im Hintergrund?">
                        <p>Solange der Antrag offen ist, kannst du ihn selbst zurückziehen. Ist er genehmigt, muss ein Admin zustimmen.</p>
                    </InfoAbschnitt>
                    <InfoAbschnitt titel="Was bewirkt das?">
                        <p>Der Antrag wird storniert. Ein genehmigter bleibt bestehen, bis ein Admin zustimmt. Die Entscheidung siehst du hier und in der Glocke.</p>
                    </InfoAbschnitt>
                </InfoButton>
            </div>

            {leer && laedt ? <div role="status" className="flex justify-center py-8"><Loader2 aria-hidden="true" className="h-6 w-6 text-slate-400 motion-safe:animate-spin" /><span className="sr-only">Deine Anträge werden geladen</span></div>
                : leer && fehler ? (
                    <div className="space-y-4 rounded-2xl border border-slate-200 bg-white px-4 py-8 text-center">
                        <WifiOff aria-hidden="true" className="mx-auto h-8 w-8 text-slate-400" />
                        <p className="text-sm text-slate-700">Deine Anträge sind gerade nicht erreichbar. Prüf deine Verbindung.</p>
                        <button type="button" onClick={() => void neuLaden()} className={KNOPF}>Erneut versuchen</button>
                    </div>
                ) : leer ? (
                    <div className="rounded-2xl border border-slate-200 bg-white px-4 py-10 text-center text-sm text-slate-700">
                        <Calendar aria-hidden="true" className="mx-auto mb-3 h-8 w-8 text-slate-300" />
                        <p>{LEER[filter]}</p>
                    </div>
                ) : (
                    <>
                        <ul className="space-y-3">
                            {eintraege.map(antrag => <AntragKarte key={antrag.id} antrag={antrag} laeuft={laeuftId === antrag.id} onZurueckziehen={() => void zurueckziehen(antrag)} />)}
                        </ul>
                        {gibtMehr && (
                            <button type="button" disabled={laedt} onClick={() => void mehrLaden()} className={KNOPF}>
                                {laedt && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />} Mehr laden
                            </button>
                        )}
                    </>
                )}
        </div>
    )
}

function AntragKarte({ antrag, laeuft, onZurueckziehen }: { antrag: MeinAntrag; laeuft: boolean; onZurueckziehen: () => void }) {
    const Symbol = ART_SYMBOL[antrag.typ] ?? Calendar
    const { symbol, farbe } = STATUS[antrag.status]
    return (
        <li className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <p className="flex items-center gap-2 font-semibold text-slate-900"><Symbol aria-hidden="true" className="h-4 w-4 text-slate-500" />{typLabel(antrag.typ)}</p>
            <p className="mt-1 text-base tabular-nums text-slate-900">{zeitraumKurz(antrag)}</p>
            <div className="mt-2 flex flex-wrap gap-2">
                <Chip symbol={symbol} farbe={farbe}>{statusLabel(antrag.status)}</Chip>
                {antrag.rueckzug === 'BEANTRAGT' && <Chip symbol={Clock} farbe={STATUS.OFFEN.farbe}>Zurückziehen beantragt</Chip>}
            </div>
            {antrag.bemerkung && <p className="mt-2 text-sm text-slate-600 [overflow-wrap:anywhere]">{antrag.bemerkung}</p>}
            {(antrag.rueckzug === 'SOFORT' || antrag.rueckzug === 'MIT_GENEHMIGUNG') && (
                <button type="button" disabled={laeuft} onClick={onZurueckziehen} className={cn(KNOPF, 'mt-3')}>
                    {laeuft ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <Undo2 aria-hidden="true" className="h-4 w-4" />}
                    {antrag.rueckzug === 'SOFORT' ? 'Zurückziehen' : 'Zurückziehen beantragen'}
                </button>
            )}
        </li>
    )
}

function Chip({ symbol: Symbol, farbe, children }: { symbol: LucideIcon; farbe: string; children: string }) {
    return <span className={cn('inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-medium', farbe)}><Symbol aria-hidden="true" className="h-3.5 w-3.5" />{children}</span>
}
