/**
 * Hilfen für den E-Rechnung-Export (ZUGFeRD): Der Server liefert bei fehlenden
 * Firmendaten eine lesbare Meldung (HTTP 422, Feld "message"). Die soll der
 * Nutzer sehen, statt eines allgemeinen "fehlgeschlagen".
 */

/** Liest "message" aus einer Fehlerantwort des Servers; sonst der übergebene Ersatztext. */
export async function fehlermeldungAusAntwort(response: Response, ersatz: string): Promise<string> {
    try {
        const body: unknown = await response.json();
        if (body && typeof body === 'object' && 'message' in body) {
            const message = (body as { message?: unknown }).message;
            if (typeof message === 'string' && message.trim() !== '') {
                return message;
            }
        }
    } catch {
        // Kein JSON im Fehlerkörper: Ersatztext genügt.
    }
    return ersatz;
}

/**
 * Prüft VOR dem Buchen, ob die Firmendaten für eine E-Rechnung reichen. Sonst wäre die
 * Rechnung gebucht und gesperrt, aber das PDF käme nie zustande.
 * Wirft einen Error mit der lesbaren Meldung des Servers.
 */
export async function pruefeFirmendatenFuerERechnung(): Promise<void> {
    const response = await fetch('/api/dokument-generator/zugferd-pruefung');
    if (!response.ok) {
        throw new Error(await fehlermeldungAusAntwort(
            response,
            'Die Firmendaten reichen für eine E-Rechnung noch nicht aus.',
        ));
    }
}

export const LEITWEG_HINWEIS = 'Öffentlicher Auftraggeber ohne Leitweg-ID. Das Rechnungsportal der Behörde lehnt die Rechnung dann wahrscheinlich ab. Trag die Leitweg-ID beim Kunden nach.';

/**
 * Hinweis (blockiert nichts) vor dem Versand einer E-Rechnung: Ist der Kunde ein
 * öffentlicher Auftraggeber ohne Leitweg-ID, kommt der Text zurück, sonst null.
 * Klappt das Laden des Kunden nicht, gibt es keinen Hinweis: Der Versand soll
 * daran nicht hängen, die E-Rechnung entsteht trotzdem.
 */
export async function leitwegHinweisFuerKunde(kundeId: number | undefined): Promise<string | null> {
    if (!kundeId) return null;
    try {
        const response = await fetch(`/api/kunden/${kundeId}`);
        if (!response.ok) return null;
        const kunde = await response.json() as { kundenart?: string; leitwegId?: string | null };
        return kunde.kundenart === 'OEFFENTLICH' && !kunde.leitwegId?.trim() ? LEITWEG_HINWEIS : null;
    } catch (err) {
        console.warn('Kunde für den Leitweg-Hinweis nicht ladbar:', err);
        return null;
    }
}

/**
 * Alles, was vor einer E-Rechnung geprüft wird: Firmendaten (wirft bei Lücken, dann wird
 * nichts gebucht) und danach der Leitweg-Hinweis zum Kunden. Was mit dem Hinweis passiert,
 * entscheidet `beiHinweis`: der Mailweg zeigt einen Toast und geht weiter (`true`), der
 * Exportweg fragt nach, weil dort sofort gebucht wird. `false` heißt: abbrechen.
 * @returns true, wenn es weitergehen soll.
 */
export async function pruefeVorERechnung(
    kundeId: number | undefined,
    beiHinweis: (text: string) => boolean | Promise<boolean>,
): Promise<boolean> {
    await pruefeFirmendatenFuerERechnung();
    const hinweis = await leitwegHinweisFuerKunde(kundeId);
    return hinweis ? beiHinweis(hinweis) : true;
}
