import { Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { cn } from '../../lib/utils';
import { kannUmstellen, lohnfortzahlungsText, type Krankmeldung } from './krankmeldung';

interface Props {
    meldung: Krankmeldung;
    beschaeftigt: boolean;
    onUmstellen: () => void;
}

/** Rechts auf der Karte: wie lange der Betrieb noch zahlt und, wenn es so weit ist, der Knopf zum Umstellen. */
export function LohnfortzahlungStand({ meldung, beschaeftigt, onUmstellen }: Props) {
    const text = lohnfortzahlungsText(meldung);
    const umstellen = kannUmstellen(meldung);
    if (!text && !umstellen) return null;
    return (
        <div className="flex flex-col items-start gap-1.5 md:items-end">
            {text && <p className={cn('text-sm font-medium tabular-nums', umstellen ? 'text-amber-800' : 'text-slate-700')}>{text}</p>}
            {umstellen && (
                <Button variant="outline" size="sm" className="border-rose-300 text-rose-700 hover:bg-rose-50" onClick={onUmstellen} disabled={beschaeftigt}>
                    {beschaeftigt && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                    Auf Krankengeld umstellen
                </Button>
            )}
        </div>
    );
}
