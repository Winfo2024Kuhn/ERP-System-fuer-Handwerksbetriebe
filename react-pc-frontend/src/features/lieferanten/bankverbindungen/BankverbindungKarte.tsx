import { useId } from 'react';
import { Edit2, Loader2, Power, RotateCcw, ShieldAlert, ShieldCheck, Star } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { formatDatum } from '../../../lib/datum';
import { formatIban } from '../../../lib/iban';
import { cn } from '../../../lib/utils';
import { quelleText, type LieferantBankverbindung } from './bankverbindung';

interface Props {
    bankverbindung: LieferantBankverbindung;
    darfBestaetigen: boolean;
    /** Diese Karte wird gerade gespeichert. */
    inArbeit: boolean;
    /** Eine andere Aktion läuft: Knöpfe gesperrt. */
    gesperrt: boolean;
    onBestaetigen: () => void;
    onBearbeiten: () => void;
    onAktiv: (aktiv: boolean) => void;
}

const SCHILD = 'inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-xs font-semibold';

/** Eine Bankverbindung: IBAN groß in Vierergruppen, Inhaber, Bank, Herkunft; unbestätigte amber mit „Bestätigen“. */
export function BankverbindungKarte({ bankverbindung: b, darfBestaetigen, inArbeit, gesperrt, onBestaetigen, onBearbeiten, onAktiv }: Props) {
    const ibanId = useId();
    const iban = formatIban(b.iban);
    const offen = b.aktiv && !b.bestaetigt;
    return (
        <li
            aria-labelledby={ibanId}
            aria-busy={inArbeit || undefined}
            data-bestaetigt={b.bestaetigt}
            className={cn(
                'flex flex-col gap-3 rounded-lg border bg-white p-4 shadow-sm',
                offen ? 'border-amber-300 bg-amber-50/40' : 'border-slate-200',
                !b.aktiv && 'bg-slate-50 shadow-none',
            )}
        >
            <div className={cn('flex flex-wrap items-start justify-between gap-2', !b.aktiv && 'opacity-60')}>
                <div className="min-w-0">
                    <p id={ibanId} className="whitespace-nowrap font-mono text-base font-semibold tracking-wide text-slate-900 tabular-nums">{iban}</p>
                    <p className="text-sm text-slate-700 break-words">{b.kontoinhaber || <span className="text-slate-400">Kontoinhaber nicht angegeben</span>}</p>
                    <p className="text-sm text-slate-500">{[b.bankName, b.bic].filter(Boolean).join(' · ') || 'Bank und BIC nicht angegeben'}</p>
                </div>
                <div className="flex flex-wrap gap-1.5">
                    {b.standard && <span className={cn(SCHILD, 'bg-rose-50 text-rose-700')}><Star aria-hidden className="h-3 w-3" />Standard</span>}
                    {!b.aktiv && <span className={cn(SCHILD, 'bg-slate-200 text-slate-700')}>Deaktiviert</span>}
                    {offen && <span className={cn(SCHILD, 'bg-amber-100 text-amber-800')}><ShieldAlert aria-hidden className="h-3 w-3" />Nicht bestätigt</span>}
                </div>
            </div>

            <p className={cn('text-xs text-slate-500', !b.aktiv && 'opacity-60')}>
                {[
                    quelleText(b.quelle),
                    b.zuletztGesehenAm ? `zuletzt auf einer Rechnung am ${formatDatum(b.zuletztGesehenAm)}` : null,
                ].filter(Boolean).join(' · ')}
                {b.bestaetigt && (
                    <span className="ml-1 inline-flex items-center gap-1 text-emerald-700">
                        · <ShieldCheck aria-hidden className="h-3.5 w-3.5" />
                        {`bestätigt${b.bestaetigtAm ? ` am ${formatDatum(b.bestaetigtAm)}` : ''}${b.bestaetigtVon ? ` von ${b.bestaetigtVon}` : ''}`}
                    </span>
                )}
            </p>

            <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
                {offen && (darfBestaetigen ? (
                    <Button size="sm" variant="outline" onClick={onBestaetigen} disabled={gesperrt}
                        className="border-amber-300 bg-white text-amber-800 hover:bg-amber-50">
                        {inArbeit ? <Loader2 aria-hidden className="mr-1.5 h-4 w-4 motion-safe:animate-spin" /> : <ShieldCheck aria-hidden className="mr-1.5 h-4 w-4" />}
                        Bestätigen
                    </Button>
                ) : (
                    <p className="text-xs text-amber-800">Bestätigen dürfen alle, die Rechnungen genehmigen dürfen.</p>
                ))}
                <div className="ml-auto flex gap-1">
                    <Button size="sm" variant="ghost" onClick={onBearbeiten} disabled={gesperrt} aria-label={`${iban} bearbeiten`}
                        className="text-slate-600 hover:bg-slate-100 hover:text-slate-900">
                        <Edit2 aria-hidden className="mr-1.5 h-4 w-4" />Bearbeiten
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => onAktiv(!b.aktiv)} disabled={gesperrt}
                        aria-label={`${iban} ${b.aktiv ? 'deaktivieren' : 'aktivieren'}`}
                        title={b.aktiv ? 'Kommt nicht mehr in Überweisungen; bleibt zur Nachvollziehbarkeit gespeichert.' : undefined}
                        className="text-slate-600 hover:bg-slate-100 hover:text-slate-900">
                        {b.aktiv ? <Power aria-hidden className="mr-1.5 h-4 w-4" /> : <RotateCcw aria-hidden className="mr-1.5 h-4 w-4" />}
                        {b.aktiv ? 'Deaktivieren' : 'Aktivieren'}
                    </Button>
                </div>
            </div>
        </li>
    );
}
