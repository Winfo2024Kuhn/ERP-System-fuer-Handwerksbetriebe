import type { FrageTexte } from '../../../../hooks/useVerwerfenFrage';
import type { GelesenerEintrag } from './dokumentFormular';

/** Die Datei, die für diesen Eintrag gezeigt und gespeichert wird. */
export interface TeilDatei {
    datei: File;
    /** Die einzelnen Seiten fehlen: Es ist die ganze Sammel-PDF. */
    ganzeDatei: boolean;
}

const fuerDateiname = (text: string) => text.trim().replace(/[\\/:*?"<>|\s]+/g, '_');

/** Nur die Seiten dieser Rechnung. Hat der Server sie nicht herausgelöst, bleibt es die ganze Datei. */
export function teilDatei(ganze: File, { analyzeResponse, pageRange, splitPdfBase64 }: GelesenerEintrag): TeilDatei {
    if (!splitPdfBase64) return { datei: ganze, ganzeDatei: true };
    try {
        const bytes = Uint8Array.from(atob(splitPdfBase64), (zeichen) => zeichen.charCodeAt(0));
        const name = `${fuerDateiname(analyzeResponse.dokumentNummer ?? '') || 'rechnung'}_seiten_${fuerDateiname(pageRange)}.pdf`;
        return { datei: new File([bytes], name, { type: 'application/pdf' }), ganzeDatei: false };
    } catch {
        return { datei: ganze, ganzeDatei: true };
    }
}

export interface SammelStand { gespeichert: number; uebersprungen: number; offen: number }

const rechnungen = (anzahl: number) => `${anzahl} ${anzahl === 1 ? 'Rechnung' : 'Rechnungen'}`;

/** Abschluss einer Sammel-PDF, z. B. „3 Rechnungen gespeichert, 1 übersprungen.“ */
export function gespeichertText({ gespeichert, uebersprungen, offen }: SammelStand, zugeordnet = false): string {
    const teile = [`${gespeichert ? rechnungen(gespeichert) : 'Keine Rechnung'} gespeichert${zugeordnet && gespeichert ? ' und zugeordnet' : ''}`];
    if (uebersprungen) teile.push(`${uebersprungen} übersprungen`);
    if (offen) teile.push(`${offen} nicht gespeichert`);
    return `${teile.join(', ')}.`;
}

/** Rückfrage beim Schließen, solange Rechnungen der Sammel-PDF offen sind. */
export function offeneFrage(offen: number, gespeichert: number): FrageTexte {
    const rest = `${rechnungen(offen)} aus dieser Datei ${offen === 1 ? 'ist' : 'sind'} noch nicht gespeichert.`;
    const schon = gespeichert === 0 ? '' : gespeichert === 1 ? ' Eine ist schon gespeichert und bleibt.' : ` ${gespeichert} sind schon gespeichert und bleiben.`;
    return { title: 'Restliche Rechnungen verwerfen?', message: `${rest}${schon}` };
}
