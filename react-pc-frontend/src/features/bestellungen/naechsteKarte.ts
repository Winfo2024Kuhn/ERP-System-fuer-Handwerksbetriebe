/** Warten, bis die Karte weg und das Menü ganz zu ist; erst dann nimmt der Fokus die neue Stelle an. */
const WARTE_MS = 50;

const karteMit = (bereich: HTMLElement | null, ketteId: string) =>
    Array.from(bereich?.querySelectorAll<HTMLElement>('[data-kette-id]') ?? []).find(k => k.dataset.ketteId === ketteId);

/** Womit man auf einer Karte weiterarbeitet: das Menü, sonst der Hauptknopf (Abgelegtes hat oft kein Menü). */
const knopfVon = (karte?: HTMLElement) =>
    karte?.querySelector<HTMLElement>('[data-karten-menue]:not(:disabled)') ?? karte?.querySelector<HTMLElement>('[data-karten-hauptknopf]:not(:disabled)');

/**
 * Vor dem Ablegen oder Zurückholen rufen: merkt sich die nächste Karte (am Ende der Liste: die vorige).
 * Die gelieferte Funktion setzt danach den Fokus dorthin; war es die letzte Karte, auf `ersatz`.
 * Ging es schief (`bleibt`), bekommt die Karte selbst den Fokus zurück. Wer inzwischen woanders
 * weiterarbeitet, wird nicht gestört; ist die Seite inzwischen weg, passiert nichts.
 */
export function merkeNaechsteKarte(bereich: HTMLElement | null, ketteId: string, ersatz: () => HTMLElement | null | undefined) {
    const ids = Array.from(bereich?.querySelectorAll<HTMLElement>('[data-kette-id]') ?? []).map(k => k.dataset.ketteId);
    const stelle = ids.indexOf(ketteId);
    const nachbar = stelle < 0 ? undefined : ids[stelle + 1] ?? ids[stelle - 1];
    return (bleibt = false) => void window.setTimeout(() => {
        // Sonst holt sich eine verlassene Seite über `ersatz` den Fokus auf der neuen
        if (!bereich?.isConnected) return;
        const eigene = karteMit(bereich, ketteId);
        const aktiv = document.activeElement;
        if (aktiv && aktiv !== document.body && !eigene?.contains(aktiv)) return;
        const ziel = bleibt
            ? eigene?.querySelector<HTMLElement>('[data-karten-hauptknopf]')
            : nachbar === undefined ? undefined : knopfVon(karteMit(bereich, nachbar));
        (ziel ?? ersatz())?.focus();
    }, WARTE_MS);
}
