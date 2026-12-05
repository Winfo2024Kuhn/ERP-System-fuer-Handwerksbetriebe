import { Link } from 'react-router-dom';
import { ArrowRight, FileText, Receipt } from 'lucide-react';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { anteilText, quelleText, streckungText, ursprungLink, vorschauArt } from './buchungFormat';
import type { Buchung } from './auswertungApi';

interface Props {
    buchung: Buchung;
    /** Öffnet die Vorschau der Datei; nur aufgerufen, wenn es eine Datei gibt. */
    onVorschau: (buchung: Buchung) => void;
}

const FLAECHE = 'flex min-w-0 flex-1 items-center gap-4 px-4 py-3 text-left';

/**
 * Eine Buchung der Kostenstelle. Mit Datei ist die Zeile ein echter Knopf, der die Vorschau öffnet;
 * ohne Datei ist sie nur Text und sagt „keine Datei“. Der Sprung zum Ursprung steht als eigener Link daneben.
 */
export function BuchungZeile({ buchung, onVorschau }: Props) {
    const hatDatei = vorschauArt(buchung) !== null;
    const link = ursprungLink(buchung);
    const verteilt = streckungText(buchung);
    const anteil = anteilText(buchung.prozent);
    const istRechnung = buchung.quelle === 'LIEFERANT_DOKUMENT';
    const ArtSymbol = istRechnung ? FileText : Receipt;

    const inhalt = (
        <>
            <span className="w-24 shrink-0 text-sm tabular-nums text-slate-700">{formatDatum(buchung.datum) || 'ohne Datum'}</span>
            <span className="min-w-0 flex-1">
                <span className="flex flex-wrap items-baseline gap-x-2">
                    <span className="break-words font-medium text-slate-900">{buchung.lieferantName || 'Ohne Lieferant'}</span>
                    {buchung.nummer && <span className="break-all text-sm text-slate-600">{buchung.nummer}</span>}
                </span>
                {buchung.beschreibung && (
                    <span className="block truncate text-sm text-slate-600" title={buchung.beschreibung} data-kuerzung-erlaubt="">{buchung.beschreibung}</span>
                )}
                {verteilt && <span className="block text-xs text-slate-600">{verteilt}</span>}
            </span>
            <span className="w-44 shrink-0">
                <span className="inline-flex items-center gap-1 whitespace-nowrap rounded border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs text-slate-700">
                    <ArtSymbol className="h-3.5 w-3.5" aria-hidden="true" />
                    {quelleText(buchung.quelle)}
                </span>
                {!hatDatei && <span className="mt-0.5 block text-xs text-slate-500">keine Datei</span>}
            </span>
            <span className="w-36 shrink-0 text-right">
                <span className="block font-semibold tabular-nums text-slate-900">{formatEur(buchung.betragImZeitraum)}</span>
                <span className="block text-xs text-slate-600">{anteil ? `netto · ${anteil}` : 'netto'}</span>
            </span>
        </>
    );

    return (
        <li className="flex items-stretch">
            {hatDatei ? (
                <button
                    type="button"
                    onClick={() => onVorschau(buchung)}
                    title="Vorschau öffnen"
                    className={`${FLAECHE} cursor-pointer transition-colors hover:bg-slate-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500`}
                >
                    {inhalt}
                </button>
            ) : (
                <div className={FLAECHE}>{inhalt}</div>
            )}
            <div className="flex w-44 shrink-0 items-center justify-end pr-4">
                {link && (
                    <Link
                        to={link.adresse}
                        className="inline-flex items-center gap-1 rounded px-2 py-1 text-sm text-rose-700 hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        {link.text}
                        <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </Link>
                )}
            </div>
        </li>
    );
}
