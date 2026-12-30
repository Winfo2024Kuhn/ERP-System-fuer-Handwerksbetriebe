import type { ReactNode } from 'react';
import { formatDatum } from '../../../lib/datum';
import { cn } from '../../../lib/utils';
import { belegBetrag } from '../belegAngaben';
import type { KetteDokument } from '../ketteTypen';
import { BelegLink } from '../teile/BelegLink';
import { belegKurz } from './vorschlagTexte';

interface Props {
    /** Name der Radio-Gruppe. */
    gruppe: string;
    dokument: KetteDokument;
    gewaehlt: boolean;
    onWaehlen: () => void;
    onOeffnen: (dokument: KetteDokument) => void;
    children?: ReactNode;
}

/** Eine Auftragsbestätigung zum Auswählen, mit Datum, Betrag und Link zum PDF. */
export function AbAuswahl({ gruppe, dokument, gewaehlt, onWaehlen, onOeffnen, children }: Props) {
    const id = `${gruppe}-${dokument.id}`;
    return (
        <li className={cn('flex items-start gap-3 rounded-lg border px-4 py-3 transition-colors', gewaehlt ? 'border-rose-300 bg-rose-50' : 'border-slate-200 bg-white hover:bg-slate-50')}>
            <input id={id} type="radio" name={gruppe} checked={gewaehlt} onChange={onWaehlen} className="mt-1 h-4 w-4 shrink-0 accent-rose-600" />
            <div className="min-w-0 flex-1 text-sm leading-6">
                <label htmlFor={id} className="block cursor-pointer break-words">
                    <span className="font-medium text-slate-900">{belegKurz(dokument)}</span>
                    <span className="tabular-nums text-slate-600"> · {[formatDatum(dokument.dokumentDatum), belegBetrag(dokument)].filter(Boolean).join(' · ')}</span>
                </label>
                {children}
            </div>
            <BelegLink dokument={dokument} onOeffnen={onOeffnen} text="Ansehen" className="shrink-0 text-sm leading-6" />
        </li>
    );
}
