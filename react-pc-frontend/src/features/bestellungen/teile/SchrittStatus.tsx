import { AlertCircle, CheckCircle2 } from 'lucide-react';
import { cn } from '../../../lib/utils';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import type { NaechsterSchritt } from '../naechsterSchritt';
import { BelegLink } from './BelegLink';

const FARBE = { neutral: 'text-slate-600', achtung: 'text-amber-800', gut: 'text-emerald-700' };

interface Props {
    kette: DokumentenKette;
    schritt: NaechsterSchritt;
    onOeffnen: (dokument: KetteDokument) => void;
    className?: string;
}

/** Eine Zeile neben oder über dem Hauptknopf: „Rechnung fehlt noch“ oder „RE-4711 passt sicher“. */
export function SchrittStatus({ kette, schritt, onOeffnen, className }: Props) {
    const rechnung = schritt.art === 'rechnung-gefunden' ? kette.rechnungsVorschlag?.rechnung : undefined;
    const Symbol = schritt.pruefen ? AlertCircle : CheckCircle2;
    return (
        <div role="group" aria-label={schritt.art === 'abschluss' ? 'Abschluss' : 'Nächster Schritt'} className={cn('flex min-w-0 items-center gap-2 text-[13px] leading-5', className)}>
            {rechnung ? (
                <>
                    <BelegLink dokument={rechnung} onOeffnen={onOeffnen} className="font-medium" />
                    <span className={cn('flex shrink-0 items-center gap-1 font-medium', FARBE[schritt.ton])}>
                        <Symbol className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>{schritt.pruefen ? 'bitte prüfen' : 'passt sicher'}</span>
                    </span>
                </>
            ) : <p className={cn('min-w-0 truncate', FARBE[schritt.ton])} title={schritt.text} data-kuerzung-erlaubt="">{schritt.text}</p>}
        </div>
    );
}
