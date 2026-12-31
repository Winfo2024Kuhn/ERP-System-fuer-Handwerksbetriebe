/**
 * Seitenangaben einer PDF als Text („1,3-4“): prüfen, aufzählen, zusammenfassen. Genutzt bei den
 * Lohnabrechnungen (Sammel-PDF) und den Werkstoffzeugnissen (Teile). Gleiche Regeln und Meldungen
 * wie beim Server (`PdfSeitenAuswahl`).
 */

export const SEITEN_FORMAT_MELDUNG = 'Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.';
/** Grenze der Lohnabrechnungen; die Werkstoffzeugnisse erlauben mehr. */
const MAX_ZEICHEN = 50;
const ZAHL = /^\d{1,4}$/;

export type SeitenPruefung = { ok: true; wert: string } | { ok: false; meldung: string };

/** Bereiche aus „1,3-4“ als [von, bis] (1-basiert) oder `null`, wenn das Format nicht stimmt. */
function zerlege(text: string): [number, number][] | null {
    const bereiche: [number, number][] = [];
    for (const teil of text.split(',')) {
        const grenzen = teil.split('-').map(s => s.trim());
        if (grenzen.length > 2 || grenzen.some(g => !ZAHL.test(g))) return null;
        const [von, bis = von] = grenzen.map(Number);
        if (von < 1 || bis < von) return null;
        bereiche.push([von, bis]);
    }
    return bereiche;
}

/** Prüft das Format und die Seitenzahl; leer ist hier erlaubt (ganze PDF), ob das reicht, entscheidet der Aufrufer. `gesamt` ist die Seitenzahl der PDF, falls bekannt, `maxZeichen` die Länge, die der Server annimmt. */
export function pruefeSeiten(eingabe: string, gesamt: number | null, maxZeichen = MAX_ZEICHEN): SeitenPruefung {
    const wert = eingabe.trim();
    if (!wert) return { ok: true, wert: '' };
    const bereiche = wert.length > maxZeichen ? null : zerlege(wert);
    if (!bereiche) return { ok: false, meldung: SEITEN_FORMAT_MELDUNG };
    const ausserhalb = gesamt == null ? undefined : bereiche.find(([, bis]) => bis > gesamt);
    if (ausserhalb && gesamt != null) {
        // Wie der Server: bei einem Bereich die größte Nummer nennen.
        return { ok: false, meldung: `Seite ${ausserhalb[1]} gibt es in der PDF nicht. Sie hat ${gesamt} ${gesamt === 1 ? 'Seite' : 'Seiten'}.` };
    }
    return { ok: true, wert };
}

/** Alle genannten Seiten einzeln („1,3-4“ → 1, 3, 4) oder `null` bei ungültigem Text. */
export function seitenNummern(text: string): number[] | null {
    const bereiche = zerlege(text.trim());
    if (!bereiche) return null;
    return bereiche.flatMap(([von, bis]) => Array.from({ length: bis - von + 1 }, (_, i) => von + i));
}

/** Kleinste genannte Seite, z. B. für den Sprung in der Vorschau; `null` bei leerem oder ungültigem Text. */
export function ersteSeite(text: string | null): number | null {
    const bereiche = text?.trim() ? zerlege(text.trim()) : null;
    return bereiche ? Math.min(...bereiche.map(([von]) => von)) : null;
}

/** Kurzform von Seiten: `[4, 1, 2]` → „1-2,4“ (Gegenstück zu {@link seitenNummern}). */
export function seitenAlsText(seiten: number[]): string {
    const bereiche: [number, number][] = [];
    for (const seite of [...new Set(seiten)].sort((a, b) => a - b)) {
        const letzter = bereiche.at(-1);
        if (letzter && letzter[1] + 1 === seite) letzter[1] = seite;
        else bereiche.push([seite, seite]);
    }
    return bereiche.map(([von, bis]) => (von === bis ? `${von}` : `${von}-${bis}`)).join(',');
}
