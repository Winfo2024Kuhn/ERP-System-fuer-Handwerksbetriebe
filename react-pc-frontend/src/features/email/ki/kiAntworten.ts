import { sanitizeHtml } from '../../../lib/htmlSanitizer';
import { setzeEditorTeileZusammen, zerlegeEditorHtml } from '../mailEditorHtml';
import { ersetzeEigenenText, trenneFesteTeile } from './festeTeile';
import { frageMailKi, type KiAblehnung } from './kiAnfrage';
import type { KiBezug } from './kiBezug';
import { klartextFuerKi } from './klartextFuerKi';

export interface AntwortAnfrage {
    /** Zitierte Mail als Klartext. */
    verlauf: string;
    stichworte: string;
    betreff: string;
    bezug?: KiBezug;
}

export interface AntwortVorschlag { titel: string; body: string }

/** Höchstlänge der Stichworte im Backend. */
export const MAX_STICHWORTE = 5000;
const MAX_BETREFF = 500;
const MAX_VORSCHLAEGE = 3;

/** Baut die Anfrage aus dem Editor: zitierte Mail als Verlauf, schon getippter eigener Text als Stichworte. */
export function baueAntwortAnfrage(editorHtml: string, betreff: string, bezug: KiBezug | undefined): AntwortAnfrage {
    const teile = zerlegeEditorHtml(editorHtml);
    return {
        verlauf: klartextFuerKi(teile.zitatHtml),
        stichworte: klartextFuerKi(trenneFesteTeile(teile.eigenerHtml).anfrage),
        betreff: betreff.trim().slice(0, MAX_BETREFF),
        ...(bezug ? { bezug } : {}),
    };
}

/** Holt zwei bis drei fertige Antworten (`POST /api/email/ki-antworten`). Wirft bei HTTP- oder Netzwerkfehlern. */
export async function holeAntwortVorschlaege(
    anfrage: AntwortAnfrage, signal?: AbortSignal,
): Promise<{ status: 'ok'; vorschlaege: AntwortVorschlag[] } | KiAblehnung> {
    const antwort = await frageMailKi('/api/email/ki-antworten', {
        ...anfrage, stichworte: anfrage.stichworte.trim() || null, betreff: anfrage.betreff || null,
    }, signal);
    if (antwort.status === 'abgelehnt') return antwort;
    const liste = Array.isArray(antwort.daten.vorschlaege) ? antwort.daten.vorschlaege as Partial<AntwortVorschlag>[] : [];
    return {
        status: 'ok',
        vorschlaege: liste
            .filter(v => typeof v?.body === 'string' && v.body.trim())
            .slice(0, MAX_VORSCHLAEGE)
            .map((v, i) => ({ titel: v.titel?.trim() || `Vorschlag ${i + 1}`, body: v.body! })),
    };
}

/** Setzt eine Antwort anstelle des eigenen Textes ein; Vorlage, Tabellen, Signatur und Zitat bleiben. */
export function setzeAntwortEin(editorHtml: string, antwortHtml: string, ersatzSignaturHtml?: string): string {
    const teile = zerlegeEditorHtml(editorHtml);
    return setzeEditorTeileZusammen(ersetzeEigenenText(teile.eigenerHtml, sanitizeHtml(antwortHtml)), teile, ersatzSignaturHtml);
}
