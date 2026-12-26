import { BILD_MAX_EINGABE_BYTES, ladeBild, zeichne, zielGroesse } from './bildVerkleinern';
import { dataUriBytes } from './signaturSicherheit';

/** Musterbilder für die KI: groß genug, dass Schrift im Screenshot lesbar bleibt, klein genug für die Anfrage. */

export const MAX_MUSTERBILDER = 3;
/** Längste Kante in Pixeln. Normale Bildschirmfotos bleiben damit in voller Größe. */
export const MUSTER_MAX_KANTE = 2400;
/** Der Server nimmt bis 5 MB je Bild; drei Bilder sollen zusammen schnell übertragen sein. */
export const MUSTER_ZIEL_BYTES = 2 * 1024 * 1024;
export const MUSTER_TYPEN = ['image/png', 'image/jpeg', 'image/webp'];

const MIN_BREITE = 200;
const JPEG_QUALITAETEN = [0.92, 0.85];

export interface Musterbild {
    name: string;
    dataUri: string;
}

/**
 * Bereitet ein Musterbild vor. Es wird immer neu gezeichnet: Dabei fallen auch
 * Zusatzdaten wie der Aufnahmeort weg. Screenshots bleiben PNG, solange sie
 * klein genug sind, weil JPEG feine Schrift verwischt.
 */
export async function verkleinereMusterbild(datei: File): Promise<Musterbild> {
    if (!MUSTER_TYPEN.includes(datei.type)) throw new Error(`„${datei.name}“ geht nicht. Nimm ein Bild im Format PNG, JPG oder WebP.`);
    if (datei.size > BILD_MAX_EINGABE_BYTES) throw new Error(`„${datei.name}“ ist zu groß. Es gehen höchstens 15\u00a0MB.`);

    const bild = await ladeBild(datei).catch(() => { throw new Error(`„${datei.name}“ konnte nicht gelesen werden. Ist die Datei beschädigt?`); });
    const [b, h] = [bild.naturalWidth, bild.naturalHeight];
    let { breite, hoehe } = zielGroesse(b, h, b >= h ? MUSTER_MAX_KANTE : Math.max(1, Math.round((MUSTER_MAX_KANTE * b) / h)));
    if (breite === 0) throw new Error(`„${datei.name}“ konnte nicht gelesen werden. Ist die Datei beschädigt?`);

    if (datei.type !== 'image/jpeg') {
        const png = zeichne(bild, breite, hoehe, true).canvas.toDataURL('image/png');
        if (dataUriBytes(png) <= MUSTER_ZIEL_BYTES) return { name: datei.name, dataUri: png };
    }
    for (;;) {
        const { canvas } = zeichne(bild, breite, hoehe, true);
        for (const qualitaet of JPEG_QUALITAETEN) {
            const jpeg = canvas.toDataURL('image/jpeg', qualitaet);
            if (dataUriBytes(jpeg) <= MUSTER_ZIEL_BYTES || breite <= MIN_BREITE) return { name: datei.name, dataUri: jpeg };
        }
        ({ breite, hoehe } = zielGroesse(breite, hoehe, Math.max(MIN_BREITE, Math.floor(breite * 0.8))));
    }
}
