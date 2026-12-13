/**
 * Höchstens so viele Mails fragt der stille Abruf auf einmal an. Der Server kappt Ordnerlisten bei derselben
 * Grenze (Spam, Newsletter und Papierkorb seit #386); mehr anzufragen hieße, die Liste still zu kürzen.
 */
export const MAX_SEITE = 200;

/**
 * Führt das Ergebnis des stillen Abrufs (`neu`, ab Offset 0, höchstens `grenze` Mails) mit der bisher
 * gezeigten Liste zusammen. War mehr geladen als die Grenze, bleibt der nachgeladene Rest stehen: Er schließt
 * hinter der letzten Mail an, die in beiden Listen vorkommt, damit sich verschobene Mails weder doppeln noch
 * verloren gehen. Liefert der Server weniger als angefragt, ist seine Antwort die ganze Liste.
 */
export function stillAktualisiert<T extends { id: number }>(
    alt: T[], neu: T[], grenze: number,
): { emails: T[]; hasMore: boolean } {
    // Kürzere Antwort als angefragt: Das ist schon die ganze Liste (alles gelesen, aus der Frist gefallen …).
    if (alt.length <= grenze || neu.length < grenze) return { emails: neu, hasMore: neu.length >= grenze };

    const neueIds = new Set(neu.map(mail => mail.id));
    let letzteGemeinsame = -1;
    alt.forEach((mail, index) => { if (neueIds.has(mail.id)) letzteGemeinsame = index; });
    // Ohne Überschneidung sind alle neu: die ganze bisherige Liste schließt an.
    const anschluss = letzteGemeinsame >= 0 ? letzteGemeinsame + 1 : 0;
    const rest = alt.slice(anschluss).filter(mail => !neueIds.has(mail.id));
    return { emails: [...neu, ...rest], hasMore: true };
}
