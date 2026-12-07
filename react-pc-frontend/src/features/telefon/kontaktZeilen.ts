import type { Sprachnachricht, TelefonAnruf } from './types';

/** Eine Zeile im Reiter „Anrufe“ einer Akte: Anruf (ggf. mit seiner Nachricht) oder Nachricht ohne Anruf. */
export type KontaktZeile =
    | { art: 'anruf'; zeitpunkt: string; anruf: TelefonAnruf; nachricht: Sprachnachricht | null }
    | { art: 'nachricht'; zeitpunkt: string; nachricht: Sprachnachricht };

interface WeitereSeiten {
    anrufeMehr: boolean;
    nachrichtenMehr: boolean;
}

/** Ältester Zeitpunkt einer Liste, die noch mehr hat – Einträge davor fehlen evtl. noch. */
function grenze(liste: { zeitpunkt: string }[], mehr: boolean): string | null {
    return mehr && liste.length > 0 ? liste[liste.length - 1].zeitpunkt : null;
}

/**
 * Führt die beiden seitenweise geladenen Listen (Anrufe, Nachrichten, je neueste zuerst) zu einer
 * Zeitleiste zusammen. Gehört eine Nachricht zu einem Anruf, steht sie unter ihm statt doppelt.
 * Hat eine Liste noch weitere Seiten, bleibt alles zurück, was älter ist als ihr ältester geladener
 * Eintrag – sonst sähe die Zeitleiste lückenlos aus, obwohl dazwischen noch etwas fehlt.
 * Verglichen wird als Text: Das geht nur, weil der Server alle Zeitpunkte gleich als lokale
 * ISO-Zeit mit Sekunden liefert (`2026-12-07T08:05:00`). Fehlen Sekunden oder kommt eine Zeitzone
 * dazu, stimmt die Reihenfolge nicht mehr – dann vorher in Zahlen umwandeln.
 */
export function kontaktZeilen(anrufe: TelefonAnruf[], nachrichten: Sprachnachricht[], mehr: WeitereSeiten): KontaktZeile[] {
    const grenzen = [grenze(anrufe, mehr.anrufeMehr), grenze(nachrichten, mehr.nachrichtenMehr)].filter((g): g is string => g !== null);
    const ab = grenzen.length > 0 ? grenzen.reduce((a, b) => (a > b ? a : b)) : null;
    const sichtbar = (zeitpunkt: string) => ab === null || zeitpunkt >= ab;

    const nachrichtNachId = new Map(nachrichten.map((n) => [n.id, n]));
    const verbraucht = new Set<number>();
    const zeilen: KontaktZeile[] = anrufe.filter((a) => sichtbar(a.zeitpunkt)).map((anruf) => {
        const nachricht = anruf.sprachnachrichtId ? nachrichtNachId.get(anruf.sprachnachrichtId) ?? null : null;
        if (nachricht) verbraucht.add(nachricht.id);
        return { art: 'anruf', zeitpunkt: anruf.zeitpunkt, anruf, nachricht };
    });
    nachrichten
        .filter((n) => !verbraucht.has(n.id) && sichtbar(n.zeitpunkt))
        .forEach((nachricht) => zeilen.push({ art: 'nachricht', zeitpunkt: nachricht.zeitpunkt, nachricht }));
    return zeilen.sort((a, b) => b.zeitpunkt.localeCompare(a.zeitpunkt));
}
