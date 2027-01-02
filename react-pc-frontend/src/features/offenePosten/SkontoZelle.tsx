import { Check } from 'lucide-react';
import { formatProzent } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';

interface Props {
    /** `null`: Die Rechnung hat kein Skonto. */
    prozent: number | null | undefined;
    /** Tage bis zum letzten Skonto-Tag, 0 = heute. */
    verbleibendeTage: number | null;
    abgelaufen: boolean;
    bezahlt: boolean;
    /** Beim Bezahlen wurde Skonto abgezogen. */
    genutzt: boolean;
}

const SCHILD = 'inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-medium';

const restText = (tage: number) => (tage === 0 ? 'nur noch heute' : `noch ${tage} ${tage === 1 ? 'Tag' : 'Tage'}`);
const restFarbe = (tage: number) => (tage <= 2 ? 'bg-red-100 text-red-700' : tage <= 5 ? 'bg-amber-100 text-amber-700' : 'bg-green-100 text-green-700');

/** Skonto einer Eingangs- oder Kundenrechnung: Prozent, darunter Restzeit, „abgelaufen“ oder „genutzt“. */
export function SkontoZelle({ prozent, verbleibendeTage, abgelaufen, bezahlt, genutzt }: Props) {
    if (prozent == null) return <span className="text-slate-400">–</span>;
    return (
        <div className="flex flex-col items-center gap-1">
            <span className="whitespace-nowrap font-medium text-slate-700">{formatProzent(prozent)}</span>
            {!bezahlt && abgelaufen && <span className={cn(SCHILD, 'bg-slate-100 text-slate-500')}>abgelaufen</span>}
            {!bezahlt && !abgelaufen && verbleibendeTage != null && (
                <span className={cn(SCHILD, restFarbe(verbleibendeTage))}>{restText(verbleibendeTage)}</span>
            )}
            {bezahlt && genutzt && (
                <span className={cn(SCHILD, 'bg-green-100 text-green-700')}><Check aria-hidden className="h-3 w-3" />genutzt</span>
            )}
        </div>
    );
}
