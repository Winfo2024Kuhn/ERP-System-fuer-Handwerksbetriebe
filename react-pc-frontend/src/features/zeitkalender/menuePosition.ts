/** Geschätzte Höhe mit allen Einträgen (Admin) bzw. nur mit „Korrekturen ansehen“. */
const HOEHE_ADMIN = 320;
const HOEHE_KURZ = 130;
/** min-w-64 (256 px) plus Rand und Schatten. */
const BREITE = 280;

/** Schiebt das Rechtsklick-Menü nach oben bzw. links, wenn es sonst aus dem Fenster ragt. */
export function menuePosition(x: number, y: number, fensterBreite: number, fensterHoehe: number, istAdmin: boolean): { x: number; y: number } {
    const hoehe = istAdmin ? HOEHE_ADMIN : HOEHE_KURZ;
    return {
        x: x + BREITE > fensterBreite ? x - BREITE : x,
        y: y + hoehe > fensterHoehe ? y - hoehe : y,
    };
}
