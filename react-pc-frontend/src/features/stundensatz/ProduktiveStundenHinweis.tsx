import { Link } from 'react-router-dom';
import { AlertTriangle, PencilLine } from 'lucide-react';
import { ProduktiveStundenInfo } from '../mitarbeiter/lohnInfos';
import { produktiveStundenLink, wochenstundenText } from '../mitarbeiter/produktiveStunden';
import type { StundenZeile } from './stundensatzTypen';

const LINK = 'inline-flex items-center gap-1 rounded font-medium text-rose-700 underline-offset-2 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

/**
 * Unter dem Namen des Geschäftsführers in „Verkaufbare Stunden“: woher seine
 * Stunden kommen. Gepflegt wird die Angabe nur im Mitarbeiter-Editor.
 */
export function ProduktiveStundenHinweis({ zeile }: { zeile: StundenZeile }) {
    if (!zeile.istGeschaeftsfuehrer || zeile.keineVerkaufbarenStunden) return null;
    const angabe = zeile.produktiveStundenProWoche;
    const link = (
        <Link to={produktiveStundenLink(zeile.mitarbeiterId)} className={LINK} aria-label={`Stunden pro Woche ${angabe === null ? 'angeben' : 'bearbeiten'} für ${zeile.name}`}>
            <PencilLine aria-hidden="true" className="h-3.5 w-3.5" />
            {angabe === null ? 'Angeben' : 'Bearbeiten'}
        </Link>
    );

    if (angabe === null) {
        return (
            <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs">
                <span className={zeile.sollIstDefault ? 'inline-flex items-center gap-1 font-medium text-amber-700' : 'text-slate-500'}>
                    {zeile.sollIstDefault && <AlertTriangle aria-hidden="true" className="h-3.5 w-3.5 shrink-0" />}
                    {zeile.sollIstDefault
                        ? 'Produktive Stunden pro Woche fehlt noch, gerechnet mit 8\u00a0Std. pro Werktag.'
                        : 'Keine Wochenangabe, gerechnet mit dem Zeitkonto.'}
                </span>
                <ProduktiveStundenInfo />
                {link}
            </div>
        );
    }
    return (
        <div className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-slate-600">
            <span>
                {zeile.stundenAusWochenangabe
                    ? `aus deiner Angabe: ${wochenstundenText(angabe)}`
                    : `Deine Angabe: ${wochenstundenText(angabe)}, gezählt werden die Zeitbuchungen`}
            </span>
            <ProduktiveStundenInfo />
            {link}
        </div>
    );
}
