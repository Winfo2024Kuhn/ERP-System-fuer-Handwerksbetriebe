import { cn } from '../../../lib/utils';
import type { DokumentenKette, KetteDokument } from '../ketteTypen';
import type { NaechsterSchritt } from '../naechsterSchritt';
import { Passung } from '../vorschlag/Vorschlag';
import { BelegLink } from './BelegLink';

const FARBE = { neutral: 'text-slate-600', achtung: 'text-amber-800', gut: 'text-emerald-700' };

interface Props {
    kette: DokumentenKette;
    schritt: NaechsterSchritt;
    onOeffnen: (dokument: KetteDokument) => void;
    /** Neben dem Knopf ist es eng: zwei Zeilen sind zusammen so hoch wie der Knopf. */
    zweizeilig?: boolean;
    className?: string;
}

/** Eine Zeile neben oder über dem Hauptknopf: „Rechnung fehlt noch“ oder „RE-4711 passt sicher“. */
export function SchrittStatus({ kette, schritt, onOeffnen, zweizeilig, className }: Props) {
    const rechnung = schritt.art === 'rechnung-gefunden' ? kette.rechnungsVorschlag?.rechnung : undefined;
    return (
        <div role="group" aria-label={schritt.art === 'abschluss' ? 'Abschluss' : 'Nächster Schritt'} className={cn('flex min-w-0 items-center gap-2 text-[13px] leading-5', className)}>
            {rechnung ? (
                <>
                    <BelegLink dokument={rechnung} onOeffnen={onOeffnen} className="font-medium" />
                    <Passung sicher={!schritt.pruefen} />
                </>
            ) : <p className={cn('min-w-0', zweizeilig ? 'line-clamp-2 break-words leading-[18px]' : 'truncate', FARBE[schritt.ton])} title={schritt.text} data-kuerzung-erlaubt="">{schritt.text}</p>}
        </div>
    );
}
