/** Teile, aus denen die Beschriftung eines Projekts entsteht. Fehlende Teile sind erlaubt. */
export interface ProjektAnzeigeTeile {
    auftragsnummer?: string | null;
    bauvorhaben?: string | null;
    kunde?: string | null;
}

const wert = (text: string | null | undefined) => text?.trim() || '';

/**
 * Einheitliche Beschriftung eines Projekts: „2026/11/09600 – Handlauf (Max Mustermann)“.
 * Teile ohne Wert fallen weg (kein führender Strich, keine leeren Klammern);
 * ohne jeden Wert kommt `''` zurück, damit der Aufrufer seinen Ersatztext wählt.
 */
export function projektAnzeige({ auftragsnummer, bauvorhaben, kunde }: ProjektAnzeigeTeile): string {
    const kopf = [wert(auftragsnummer), wert(bauvorhaben)].filter(Boolean).join(' – ');
    const k = wert(kunde);
    if (!kopf) return k;
    return k ? `${kopf} (${k})` : kopf;
}
