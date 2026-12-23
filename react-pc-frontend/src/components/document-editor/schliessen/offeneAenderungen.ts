/**
 * Wie es um offene Änderungen steht – die eine Quelle für Speicherstand,
 * Rückfrage beim Schließen und alles, was vorher speichern muss.
 *
 * - `gespeichert`: nichts offen. Gilt immer für festgeschriebene Dokumente
 *   (gebucht, storniert, online angenommen): Dort gibt es nichts zu speichern.
 * - `offen`: Änderungen, die sich speichern lassen.
 * - `nichtSpeicherbar`: Änderungen, aber das Dokument wird gerade nur gelesen
 *   (Bearbeitung verloren oder an jemand anderen gegangen). Sie dürfen nicht
 *   kommentarlos verschwinden.
 */
export type AenderungsLage = 'gespeichert' | 'offen' | 'nichtSpeicherbar';

export function aenderungsLage(
    { geaendert, festgeschrieben, nurLesen }: { geaendert: boolean; festgeschrieben: boolean; nurLesen: boolean },
): AenderungsLage {
    if (!geaendert || festgeschrieben) return 'gespeichert';
    return nurLesen ? 'nichtSpeicherbar' : 'offen';
}
