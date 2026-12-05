import { formatEur } from '../../lib/dezimalZahl';
import type { Buchung, BuchungQuelle } from './auswertungApi';

const prozentFormat = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1 });
const BILD_ENDUNG = /\.(png|jpe?g|gif|webp|bmp|heic)$/i;

/** Art-Kennzeichen einer Buchung. Belege aus Aufteilung und direkte Belege heißen beide „Beleg & Kasse“. */
export function quelleText(quelle: BuchungQuelle): string {
    return quelle === 'LIEFERANT_DOKUMENT' ? 'Lieferantenrechnung' : 'Beleg & Kasse';
}

/**
 * Welche Vorschau zur Datei einer Buchung passt: PDF und unbekannte Dateien im Dokumentfenster,
 * Bilder im Bildbetrachter. Ohne Datei gibt es keine Vorschau.
 */
export function vorschauArt(buchung: Buchung): 'pdf' | 'bild' | 'datei' | null {
    if (!buchung.dateiUrl) return null;
    const typ = (buchung.mimeType ?? '').toLowerCase();
    const name = buchung.dateiName ?? '';
    if (typ.includes('pdf') || /\.pdf$/i.test(name)) return 'pdf';
    if (typ.startsWith('image/') || BILD_ENDUNG.test(name)) return 'bild';
    // Weder Typ noch Name bekannt: Lieferantenrechnungen und Belege sind fast immer PDFs.
    return typ || name ? 'datei' : 'pdf';
}

/** „verteilt über 3 Jahre (2025–2027), Rechnung 300,00 €“ oder `null`, wenn nicht über Jahre verteilt. */
export function streckungText(buchung: Buchung): string | null {
    const jahre = buchung.streckungJahre;
    if (jahre == null || jahre <= 1) return null;
    const start = buchung.streckungStartJahr;
    const laufzeit = start == null ? '' : ` (${start}–${start + jahre - 1})`;
    return `verteilt über ${jahre} Jahre${laufzeit}, Rechnung ${formatEur(buchung.betrag)}`;
}

/** Anteil der Kostenstelle an der Rechnung: „50 %“ nur unter 100 %, ohne Prozentwert „fester Betrag“. */
export function anteilText(prozent: number | null): string | null {
    if (prozent === null) return 'fester Betrag';
    if (prozent >= 100) return null;
    return `${prozentFormat.format(prozent)}\u00a0%`;
}

/** Sprung zum Ursprung einer Buchung, soweit das Programm dafür eine Adresse hat. */
export function ursprungLink(buchung: Buchung): { adresse: string; text: string } | null {
    if (buchung.quelle === 'LIEFERANT_DOKUMENT') {
        if (buchung.lieferantId == null) return null;
        return { adresse: `/lieferanten?lieferantId=${encodeURIComponent(buchung.lieferantId)}&tab=dokumente`, text: 'Zum Lieferanten' };
    }
    if (buchung.belegId == null) return null;
    return { adresse: `/belege-kasse?belegId=${encodeURIComponent(buchung.belegId)}`, text: 'Zum Beleg' };
}

/** „140 Buchungen · 12.345,67 €“ über der Liste. */
export function buchungenZaehlerText(gesamt: number, summe: number): string {
    return `${gesamt} ${gesamt === 1 ? 'Buchung' : 'Buchungen'} · ${formatEur(summe)}`;
}

/** Dateiname aus dem Kopf `Content-Disposition` einer Download-Antwort; fehlt er, der Ersatzname. */
export function dateinameAusKopf(kopf: string | null, ersatz: string): string {
    if (!kopf) return ersatz;
    const kodiert = /filename\*=UTF-8''([^;]+)/i.exec(kopf);
    if (kodiert) {
        try {
            return decodeURIComponent(kodiert[1].trim());
        } catch {
            return ersatz;
        }
    }
    return /filename="([^"]+)"/i.exec(kopf)?.[1] ?? ersatz;
}

/** So viele Zeilen schreibt der Server höchstens in die Datei für Excel. Muss zum Backend passen (`EXPORT_MAX`). */
export const EXPORT_HOECHSTENS = 10_000;

/** Tooltip am Knopf „Für Excel herunterladen“; sagt dazu, wenn die Datei nicht alle Buchungen enthält. */
export function exportHinweis(gesamt: number): string {
    const text = 'Lädt die Liste so herunter, wie sie gerade gefiltert ist.';
    return gesamt > EXPORT_HOECHSTENS ? `${text} Es werden die ersten ${EXPORT_HOECHSTENS.toLocaleString('de-DE')} Buchungen heruntergeladen.` : text;
}
