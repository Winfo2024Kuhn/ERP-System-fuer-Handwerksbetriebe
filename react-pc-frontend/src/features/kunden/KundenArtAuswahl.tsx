import React, { useId, useRef } from 'react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { KUNDENARTEN, type KundenArt } from '../../lib/kundenSteuerAngaben';
import { cn } from '../../lib/utils';
import { KUNDENART_TEXTE } from './kundenArt';

interface KundenArtAuswahlProps {
    wert: KundenArt;
    onAendern: (art: KundenArt) => void;
}

/**
 * Drei Kacheln „Privatkunde | Firma | Öffentlicher Auftraggeber“ oben im Kundenformular.
 * Echte Radio-Gruppe: nur die gewählte Kachel liegt in der Tab-Reihenfolge, Pfeiltasten
 * wechseln die Wahl (wie bei nativen Radio-Knöpfen). Genutzt beim Anlegen und Bearbeiten.
 */
export const KundenArtAuswahl: React.FC<KundenArtAuswahlProps> = ({ wert, onAendern }) => {
    const titelId = useId();
    const knoepfe = useRef<Array<HTMLButtonElement | null>>([]);

    const waehle = (index: number) => {
        const anzahl = KUNDENARTEN.length;
        const ziel = (index + anzahl) % anzahl;
        onAendern(KUNDENARTEN[ziel]);
        knoepfe.current[ziel]?.focus();
    };

    const tasteGedrueckt = (event: React.KeyboardEvent, index: number) => {
        if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
            event.preventDefault();
            waehle(index + 1);
        } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
            event.preventDefault();
            waehle(index - 1);
        }
    };

    return (
        <div>
            <div className="flex items-center gap-1 mb-1.5">
                <span id={titelId} className="text-sm font-medium text-slate-800">Kundenart</span>
                <HintergrundInfo
                    titel="Kundenart"
                    hintergrund="Die Kundenart legt fest, welche Angaben das Programm braucht und was in die E-Rechnung geschrieben wird."
                    wirkung="Firmen bekommen ihre USt-IdNr. auf die E-Rechnung, Behörden ihre Leitweg-ID. Bei Privatkunden fällt beides weg. Bereits verschickte Rechnungen ändern sich nicht."
                />
            </div>
            <div role="radiogroup" aria-labelledby={titelId} className="grid grid-cols-3 gap-3">
                {KUNDENARTEN.map((art, index) => {
                    const text = KUNDENART_TEXTE[art];
                    const Symbol = text.symbol;
                    const gewaehlt = art === wert;
                    return (
                        <button
                            key={art}
                            ref={el => { knoepfe.current[index] = el; }}
                            type="button"
                            role="radio"
                            aria-checked={gewaehlt}
                            tabIndex={gewaehlt ? 0 : -1}
                            onClick={() => onAendern(art)}
                            onKeyDown={event => tasteGedrueckt(event, index)}
                            className={cn(
                                'flex items-start gap-3 rounded-lg border p-3 text-left transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                gewaehlt
                                    ? 'border-rose-500 bg-rose-50 ring-1 ring-rose-500'
                                    : 'border-slate-200 bg-white hover:border-rose-200 hover:bg-slate-50',
                            )}
                        >
                            <Symbol className={cn('w-5 h-5 mt-0.5 shrink-0', gewaehlt ? 'text-rose-600' : 'text-slate-400')} aria-hidden="true" />
                            <span className="min-w-0">
                                <span className={cn('block text-sm font-semibold', gewaehlt ? 'text-rose-700' : 'text-slate-900')}>{text.titel}</span>
                                <span className="block text-xs text-slate-600">{text.untertitel}</span>
                            </span>
                        </button>
                    );
                })}
            </div>
        </div>
    );
};
