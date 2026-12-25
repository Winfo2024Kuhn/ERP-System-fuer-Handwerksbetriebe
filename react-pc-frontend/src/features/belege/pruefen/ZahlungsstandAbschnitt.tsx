import { useId } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { PruefAbschnitt } from './PruefAbschnitt';
import type { Zahlungswahl } from './pruefRegeln';

interface Props {
    wahl: Zahlungswahl;
    onChange: (wahl: Zahlungswahl) => void;
    /** Verknüpfte Eingangsrechnung: Dann steht ein Link dorthin darunter. */
    eingangsrechnungId?: number | null;
}

/** „Ist die Rechnung schon bezahlt?“ Die Auswahl geht so an den Server, wie sie hier steht. */
export function ZahlungsstandAbschnitt({ wahl, onChange, eingangsrechnungId }: Props) {
    const gruppe = useId();
    return (
        <PruefAbschnitt
            titel="Ist die Rechnung schon bezahlt?"
            text="Wähl aus, ob du die Rechnung noch bezahlen musst."
            info={{
                hintergrund: 'Deine Auswahl gilt, auch wenn die KI etwas anderes erkannt hat.',
                wirkung: 'Noch nicht bezahlt: Die Rechnung steht unter Offene Posten bei den Eingangsrechnungen. Schon bezahlt: Sie taucht dort nicht auf.',
            }}
        >
            <label className="flex items-center gap-2 text-sm text-slate-800">
                <input type="radio" name={gruppe} className="accent-rose-600" checked={wahl.bezahlt} onChange={() => onChange({ ...wahl, bezahlt: true })} />
                Ja, bezahlt am …
            </label>
            {wahl.bezahlt && (
                <div className="mt-2 max-w-xs">
                    <DatePicker aria-label="Bezahlt am" value={wahl.bezahltAm} onChange={bezahltAm => onChange({ ...wahl, bezahltAm })} />
                </div>
            )}
            <label className="mt-2 flex items-center gap-2 text-sm text-slate-800">
                <input type="radio" name={gruppe} className="accent-rose-600" checked={!wahl.bezahlt} onChange={() => onChange({ ...wahl, bezahlt: false })} />
                Nein, noch nicht bezahlt
            </label>
            {eingangsrechnungId && (
                <a className="mt-3 inline-block text-sm font-medium text-rose-700 hover:underline" target="_blank" rel="noreferrer" href="/rechnungsuebersicht">
                    Zur Eingangsrechnung
                </a>
            )}
        </PruefAbschnitt>
    );
}
