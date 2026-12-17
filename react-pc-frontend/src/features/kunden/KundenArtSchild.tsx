import React from 'react';
import type { KundenArt } from '../../lib/kundenSteuerAngaben';
import { KUNDENART_TEXTE } from './kundenArt';

/** Kleines, ruhiges Schild mit Symbol und Kurzname der Kundenart (Karte der Übersicht, Kopf der Akte). */
export const KundenArtSchild: React.FC<{ art: KundenArt }> = ({ art }) => {
    const { kurz, titel, symbol: Symbol } = KUNDENART_TEXTE[art];
    return (
        <span title={titel} className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs font-medium text-slate-600">
            <Symbol className="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
            {kurz}
        </span>
    );
};
