import { Info } from 'lucide-react';
import { SegmentAuswahl } from '../../ui/segment-auswahl';
import { formatDatum } from '../../../lib/datum';
import { LeistungInfo } from './LeistungInfo';
import { LeistungszeitFelder } from './LeistungszeitFelder';
import type { LeistungWahl } from './leistungFrageRegeln';

const UEBERSCHRIFT = 'Wann wurde die Arbeit ausgeführt?';

export interface LeistungFrageProps {
    /** Datum, das nach der Wahl im selben Dialog oben auf der Rechnung steht; leer, solange keins gewählt ist. */
    rechnungsdatum: string;
    wert: LeistungWahl;
    onChange: (wert: LeistungWahl) => void;
}

/** Rückfrage im ersten Dialog vor dem Buchen, wenn kein Leistungsdatum eingetragen ist. */
export function LeistungFrage({ rechnungsdatum, wert, onChange }: LeistungFrageProps) {
    return (
        <div className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-3">
            <div className="flex items-center gap-1">
                <p className="text-sm font-medium text-slate-700">{UEBERSCHRIFT}</p>
                <LeistungInfo />
            </div>
            <SegmentAuswahl
                beschriftung={UEBERSCHRIFT}
                optionen={[
                    { wert: 'rechnungsdatum', text: `Rechnungsdatum nehmen${rechnungsdatum ? ` (${formatDatum(rechnungsdatum)})` : ''}` },
                    { wert: 'eintragen', text: 'Datum eintragen' },
                ]}
                wert={wert.art}
                onChange={art => onChange({ ...wert, art: art as LeistungWahl['art'] })}
                className="flex w-full flex-col items-stretch gap-0.5"
            />
            {wert.art === 'eintragen' && (
                <LeistungszeitFelder pflicht entwurf={wert.entwurf} onChange={entwurf => onChange({ ...wert, entwurf })} />
            )}
        </div>
    );
}

/** Weder Text noch Vorlage haben den Platzhalter: Das PDF nennt kein Leistungsdatum. */
export function LeistungHinweis() {
    return (
        <p className="flex items-start gap-2 text-xs leading-relaxed text-slate-600">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
            <span>
                Das Leistungsdatum steht nur in der E-Rechnung. Für das PDF den Platzhalter {'{{LEISTUNGSDATUM}}'} in den Textbaustein setzen.
            </span>
        </p>
    );
}
