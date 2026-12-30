import { formatBetrag } from '../../lib/dezimalZahl';
import type { BelegWoerter } from './belegWoerter';
import type { Geschaeftsdaten } from './zuordnungApi';

const datumText = (iso: string | null | undefined): string => {
    if (!iso) return '–';
    const datum = new Date(iso);
    return Number.isNaN(datum.getTime()) ? '–' : datum.toLocaleDateString('de-DE');
};

interface Props {
    daten: Geschaeftsdaten | null;
    woerter: BelegWoerter;
    /** Im Positionsmodus einzeilig, damit mehr Platz für Ziele und Positionen bleibt. */
    einzeilig: boolean;
}

/** Nummer, Datum und Beträge des Belegs, der gerade zugeordnet wird. */
export function BelegDaten({ daten, woerter, einzeilig }: Props) {
    const angaben = [
        { titel: woerter.nummer, wert: daten?.dokumentNummer || '–' },
        { titel: 'Datum:', wert: datumText(daten?.dokumentDatum) },
        { titel: 'Netto:', wert: `${formatBetrag(daten?.betragNetto || null)} €`, klasse: 'text-rose-600' },
        { titel: 'Brutto:', wert: `${formatBetrag(daten?.betragBrutto || null)} €` },
    ];
    return (
        <div className="rounded-xl bg-slate-50 p-4">
            <h4 className={`text-sm font-semibold text-slate-700 ${einzeilig ? 'mb-2' : 'mb-3'}`}>{woerter.daten}</h4>
            <div className={`grid ${einzeilig ? 'grid-cols-4' : 'grid-cols-2'} gap-4 text-sm`}>
                {angaben.map(({ titel, wert, klasse }) => (
                    <div key={titel} className="min-w-0">
                        <span className="text-slate-500">{titel}</span>
                        <p className={`break-words font-medium ${klasse ?? ''}`}>{wert}</p>
                    </div>
                ))}
            </div>
            {woerter.mindert && (
                <p className="mt-3 text-sm text-slate-600">Beträge ohne Minus eintragen. Sie werden von den Kosten abgezogen.</p>
            )}
        </div>
    );
}
