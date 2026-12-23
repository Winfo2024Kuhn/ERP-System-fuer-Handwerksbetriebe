/** Von einem `DOMRect` reicht das, um ein Popover daran auszurichten. */
export type Anker = Pick<DOMRect, 'left' | 'top' | 'bottom'>;

const ABSTAND = 8;
const RAND = 8;
/** Weniger Platz unter dem Anker: nach oben klappen, wenn dort mehr ist. */
const GENUG_PLATZ = 320;

/**
 * Lage eines Popovers an Chip oder Summenzeile (`position: fixed`). Nach oben
 * hängt es an `bottom`, damit es beim Wachsen nicht über seinen Anker rutscht.
 */
export function ankerLage(anker: Anker, breite: number, fenster: { breite: number; hoehe: number }) {
    const left = Math.max(RAND, Math.min(anker.left, fenster.breite - breite - RAND));
    const unten = fenster.hoehe - anker.bottom - ABSTAND - RAND;
    const oben = anker.top - ABSTAND - RAND;
    return unten < GENUG_PLATZ && oben > unten
        ? { bottom: fenster.hoehe - anker.top + ABSTAND, left, maxHeight: oben }
        : { top: anker.bottom + ABSTAND, left, maxHeight: unten };
}
