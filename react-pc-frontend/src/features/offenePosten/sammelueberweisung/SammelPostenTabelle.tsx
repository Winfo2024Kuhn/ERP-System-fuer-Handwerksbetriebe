import { Ban } from 'lucide-react';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { formatIban } from '../../../lib/iban';
import { cn } from '../../../lib/utils';
import { betragEntwurf, mehrAlsRechnung, pruefeGezahlt } from '../bezahlt/gezahltBetrag';
import { SkontoSchnellwahl } from '../bezahlt/SkontoSchnellwahl';
import type { BetragEntwuerfe, VorschauPosten } from './sammelRechnung';

interface Props {
    posten: readonly VorschauPosten[];
    entwuerfe: BetragEntwuerfe;
    fehler: Readonly<Record<number, string>>;
    /** Übersicht gehört noch zum alten Datum: gedimmt, aber bedienbar. */
    veraltet: boolean;
    onBetrag: (id: number, text: string) => void;
}

const KOPF = 'px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-slate-500';

/** Je Rechnung Empfänger, IBAN, Verwendungszweck und der Betrag als Eingabefeld. Gesperrte stehen ausgegraut mit Grund dabei. */
export function SammelPostenTabelle({ posten, entwuerfe, fehler, veraltet, onBetrag }: Props) {
    return (
        <table className={cn('w-full motion-safe:transition-opacity', veraltet && 'opacity-60')} aria-busy={veraltet || undefined}>
            <thead className="sticky top-0 z-10 bg-slate-50">
                <tr className="border-b border-slate-200">
                    <th className={KOPF}>Lieferant und Rechnung</th>
                    <th className={KOPF}>Empfänger</th>
                    <th className={KOPF}>Verwendungszweck</th>
                    <th className={cn(KOPF, 'text-right')}>Betrag</th>
                </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
                {posten.map(p => (
                    <PostenZeile key={p.id} posten={p} entwurf={entwuerfe[p.id]?.text ?? ''} fehler={fehler[p.id]} onBetrag={onBetrag} />
                ))}
            </tbody>
        </table>
    );
}

function PostenZeile({ posten: p, entwurf, fehler, onBetrag }: {
    posten: VorschauPosten; entwurf: string; fehler?: string; onBetrag: (id: number, text: string) => void;
}) {
    const gesperrt = Boolean(p.sperrgrund);
    const geprueft = pruefeGezahlt(entwurf);
    const wert = 'wert' in geprueft ? geprueft.wert : null;
    const nummer = p.dokumentNummer || String(p.id);
    return (
        <tr className={cn('align-top', gesperrt ? 'bg-slate-50 text-slate-400' : 'bg-white')} data-gesperrt={gesperrt || undefined}>
            <td className="px-3 py-3 text-sm">
                <p className={cn('font-medium', gesperrt ? 'text-slate-500' : 'text-slate-900')}>{p.lieferantName}</p>
                <p className="text-slate-500">{nummer}</p>
            </td>
            <td className="px-3 py-3 text-sm">
                {p.iban ? <p className="whitespace-nowrap font-mono tabular-nums text-slate-700">{formatIban(p.iban)}</p> : <p className="text-slate-400">–</p>}
                {p.kontoinhaber && <p className="text-xs text-slate-500">{p.kontoinhaber}</p>}
            </td>
            <td className="px-3 py-3 text-sm text-slate-600 break-words">{p.verwendungszweck}</td>
            <td className="px-3 py-3 text-right">
                {gesperrt ? (
                    <p className="ml-auto flex max-w-[14rem] items-start justify-end gap-1.5 text-sm text-slate-600">
                        <Ban aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                        {/* Fertiger Text vom Server, auch lange Gründe brechen innerhalb der Spalte um. */}
                        <span className="min-w-0 break-words">{p.sperrgrund}</span>
                    </p>
                ) : (
                    <div className="ml-auto flex w-44 flex-col items-end gap-1.5">
                        <div className="relative w-full">
                            <DecimalInput
                                aria-label={`Betrag für ${nummer}`}
                                value={entwurf}
                                onChange={text => onBetrag(p.id, text)}
                                error={fehler}
                                className="h-9 pr-7 text-right font-semibold tabular-nums"
                            />
                            <span aria-hidden className="pointer-events-none absolute right-2.5 top-0 flex h-9 items-center text-sm text-slate-500">€</span>
                        </div>
                        {!fehler && wert !== null && mehrAlsRechnung(wert, p.betragBrutto) && (
                            <p className="text-xs text-amber-700">Mehr als der Rechnungsbetrag</p>
                        )}
                        {p.skontoBetrag != null && p.skontoBetrag < p.betragBrutto && (
                            <SkontoSchnellwahl
                                kompakt
                                mitSkonto={p.skontoBetrag}
                                brutto={p.betragBrutto}
                                wert={wert}
                                zusatz={nummer}
                                onWaehle={betrag => onBetrag(p.id, betragEntwurf(betrag))}
                            />
                        )}
                    </div>
                )}
            </td>
        </tr>
    );
}
