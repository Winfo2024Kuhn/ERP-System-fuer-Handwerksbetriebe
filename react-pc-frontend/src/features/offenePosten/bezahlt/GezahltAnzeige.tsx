import { AlertTriangle, Pencil } from 'lucide-react';
import { formatEur } from '../../../lib/dezimalZahl';
import { istGutschrift, type Eingangsrechnung } from '../eingangsrechnung';
import { zeigeGezahlt } from './gezahltBetrag';

const BESTAETIGEN_TIPP =
    'Die Rechnung wurde automatisch als bezahlt markiert. Weil Skonto möglich war, prüfe bitte den tatsächlich gezahlten Betrag.';

interface Props {
    item: Eingangsrechnung;
    /** Zeile wird gerade gespeichert. */
    gesperrt: boolean;
    onAendern: () => void;
}

/**
 * Unter dem Brutto-Betrag einer bezahlten Rechnung: „Betrag bestätigen“ (amber), wenn sie automatisch mit
 * Skonto-Möglichkeit bezahlt wurde, sonst „gezahlt: …“, wenn der Betrag abweicht. Beides öffnet den Bezahlt-Dialog.
 */
export function GezahltAnzeige({ item, gesperrt, onAendern }: Props) {
    if (!item.bezahlt || istGutschrift(item)) return null;
    const betrag = item.tatsaechlichGezahlt ?? item.betragBrutto;
    if (item.gezahltBestaetigen) {
        return (
            <button
                type="button"
                onClick={onAendern}
                disabled={gesperrt}
                title={BESTAETIGEN_TIPP}
                aria-label={`Betrag bestätigen: ${betrag != null ? formatEur(betrag) : 'unbekannt'}`}
                className="mt-1 inline-flex items-center gap-1 rounded-full border border-amber-300 bg-amber-50 px-2 py-0.5 text-xs font-semibold text-amber-800 transition-colors hover:bg-amber-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-60"
            >
                <AlertTriangle aria-hidden className="h-3.5 w-3.5" />
                Betrag bestätigen
            </button>
        );
    }
    if (!zeigeGezahlt(item) || betrag == null) return null;
    return (
        <button
            type="button"
            onClick={onAendern}
            disabled={gesperrt}
            title="Gezahlten Betrag bearbeiten"
            aria-label={`Gezahlten Betrag bearbeiten: ${formatEur(betrag)}`}
            className="group mt-0.5 inline-flex items-center gap-1 rounded text-xs font-normal text-emerald-700 hover:text-emerald-900 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-60"
        >
            <span className="tabular-nums">gezahlt: {formatEur(betrag)}</span>
            <Pencil aria-hidden className="h-3 w-3 opacity-60 group-hover:opacity-100" />
        </button>
    );
}
