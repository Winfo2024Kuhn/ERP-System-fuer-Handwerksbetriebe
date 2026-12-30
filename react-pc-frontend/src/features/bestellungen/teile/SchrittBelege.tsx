import { cn } from '../../../lib/utils';
import { weitereText, type Stufe } from '../belegAngaben';
import type { KetteDokument } from '../ketteTypen';
import { BelegLink } from './BelegLink';

interface Props {
    stufe: Stufe;
    onOeffnen: (dokument: KetteDokument) => void;
    /** Ist die Bestellung aufgeklappt? „+2“ klappt sie auf und wieder zu. */
    offen: boolean;
    onAufklappen: () => void;
    /** Id des aufgeklappten Teils, für Screenreader. */
    bereichId: string;
    className?: string;
}

/** Die Nummern zu einem Schritt, höchstens zwei Zeilen: ein Beleg, zwei Belege oder der neueste mit „+2“. */
export function SchrittBelege({ stufe, onOeffnen, offen, onAufklappen, bereichId, className }: Props) {
    return (
        <div className={cn('min-w-0', className)}>
            {stufe.zeilen.map(({ dokument, weitere }) => (
                <div key={dokument.id} className="flex items-center gap-1">
                    <BelegLink dokument={dokument} onOeffnen={onOeffnen} text={dokument.typ === 'GUTSCHRIFT' ? 'Gutschrift' : undefined} />
                    {weitere > 0 && (
                        <button
                            type="button"
                            aria-expanded={offen}
                            aria-controls={offen ? bereichId : undefined}
                            onClick={onAufklappen}
                            aria-label={weitereText(dokument.typ, weitere, offen)}
                            title={weitereText(dokument.typ, weitere, offen)}
                            className="shrink-0 cursor-pointer rounded px-1 font-medium text-slate-600 transition-colors hover:bg-rose-50 hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                        >
                            +{weitere}
                        </button>
                    )}
                </div>
            ))}
        </div>
    );
}
