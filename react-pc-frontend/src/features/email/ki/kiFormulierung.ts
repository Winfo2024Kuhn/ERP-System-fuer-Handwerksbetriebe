import { sanitizeHtml } from '../../../lib/htmlSanitizer';
import { setzeEditorTeileZusammen, zerlegeEditorHtml } from '../mailEditorHtml';
import { trenneFesteTeile } from './festeTeile';
import { frageMailKi, type KiAblehnung } from './kiAnfrage';
import type { KiBezug } from './kiBezug';
import { klartextFuerKi } from './klartextFuerKi';

/**
 * Schreibstil für „Text verbessern“ (`stil` im Body von `POST /api/email/beautify`).
 * - `RECHTSCHREIBUNG`: nur Fehler korrigieren, Stil bleibt (Standard)
 * - `FOERMLICH`: mit „Sie“, höflich und geschäftlich
 * - `LOCKER`: mit „Du“, freundlich
 * - `VERLAUF`: Anrede und Ton wie in der zitierten Vorgänger-Mail
 */
export type KiStil = 'RECHTSCHREIBUNG' | 'FOERMLICH' | 'LOCKER' | 'VERLAUF';

/** Meldung, wenn „Ton des Verlaufs übernehmen“ ohne zitierte Mail gewählt wird. */
export const KEIN_VERLAUF_MELDUNG = 'Kein Mail-Verlauf vorhanden. Bitte einen anderen Stil wählen.';

export type KiFormulierung =
    | { status: 'ok'; html: string }
    /** `nurVorlage`: Es steht Text da, aber nur welcher aus der Vorlage. */
    | { status: 'kein-text'; nurVorlage: boolean }
    | { status: 'kein-vorschlag' }
    /** Die KI hat Angaben des Nutzers verloren; sein Text bleibt stehen. */
    | { status: 'unvollstaendig'; punkte: string[] }
    | KiAblehnung;

/** Satz für den Nutzer, wenn es keinen neuen Text gibt. Immer als Text anzeigen, nie als HTML. */
export function meldungZu(ergebnis: Exclude<KiFormulierung, { status: 'ok' }>): string {
    switch (ergebnis.status) {
        case 'kein-text': return ergebnis.nurVorlage
            ? 'Schreib erst etwas Eigenes dazu. Den Text aus der Vorlage ändert die KI nicht.'
            : 'Schreib erst deinen Text. Dann kann die KI ihn verbessern.';
        case 'kein-vorschlag': return 'Die KI hat keinen brauchbaren Vorschlag geliefert. Dein Text bleibt, wie er ist.';
        case 'unvollstaendig': return 'Die KI hat etwas weggelassen. Dein Text bleibt, wie er ist. '
            + `Es fehlte: ${ergebnis.punkte.map(punkt => `„${punkt}“`).join(', ')}`;
        case 'abgelehnt': return ergebnis.meldung;
    }
}

/**
 * Lässt den eigenen Text im Editor von der KI verbessern (`POST /api/email/beautify`).
 * Er geht als HTML hin und kommt als HTML zurück. Vorlagentext, Tabellen, Signatur und
 * Zitat bleiben hier und unverändert (siehe `festeTeile.ts`); fehlt die Signatur im Editor,
 * kommt `ersatzSignaturHtml` dazu. Das Zitat geht als Zusammenhang mit.
 * Wirft bei HTTP- oder Netzwerkfehlern; die Meldung zeigt der Aufrufer.
 */
export async function formuliereMitKi(
    editorHtml: string,
    { bezug, ersatzSignaturHtml, stil }: { bezug?: KiBezug; ersatzSignaturHtml?: string; stil?: KiStil } = {},
): Promise<KiFormulierung> {
    const teile = zerlegeEditorHtml(editorHtml);
    const { anfrage, einsetzen } = trenneFesteTeile(teile.eigenerHtml);
    if (!anfrage) return { status: 'kein-text', nurVorlage: teile.eigenerHtml.includes('data-stammtext') };

    const context = klartextFuerKi(teile.zitatHtml) || null;
    if (stil === 'VERLAUF' && !context) return { status: 'abgelehnt', meldung: KEIN_VERLAUF_MELDUNG };

    const antwort = await frageMailKi('/api/email/beautify', {
        body: anfrage, context, ...(stil ? { stil } : {}), ...(bezug ? { bezug } : {}),
    });
    if (antwort.status === 'abgelehnt') return antwort;

    const { body, fehlendePunkte } = antwort.daten;
    const punkte = Array.isArray(fehlendePunkte) ? fehlendePunkte.filter((p): p is string => typeof p === 'string' && !!p.trim()) : [];
    if (punkte.length) return { status: 'unvollstaendig', punkte };
    const vorschlag = typeof body === 'string' ? sanitizeHtml(body).trim() : '';
    const eigener = vorschlag ? einsetzen(vorschlag) : null;
    if (!eigener) return { status: 'kein-vorschlag' };
    return { status: 'ok', html: setzeEditorTeileZusammen(eigener, teile, ersatzSignaturHtml) };
}
