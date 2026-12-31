/** Regeln für „Seiten für diesen Mitarbeiter“ bei einer Sammel-PDF. Format und Seitenzahl prüft `lib/pdfSeiten.ts`. */

/** Hat die PDF mehr als eine Seite, müssen die Seiten des Mitarbeiters angegeben sein (wie beim Server). */
export function seitenFehlen(eingabe: string, gesamt: number | null): boolean {
    return gesamt != null && gesamt > 1 && !eingabe.trim();
}

/** Grund für das gesperrte „Speichern“, solange die Seiten fehlen. */
export const seitenPflichtGrund = (name: string) => `Bitte die Seiten für ${name} angeben.`;
