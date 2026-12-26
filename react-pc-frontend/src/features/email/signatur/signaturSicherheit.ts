import { toSafeResourceUrl } from '../../../lib/htmlSanitizer';

/**
 * Prüft Bilder und Links im Signatur-Formular: nur erlaubte Schemata und
 * Bildtypen kommen in die Anzeige. Das HTML selbst baut und prüft das Backend.
 */

/** Größe, ab der ein eingebettetes Bild abgelehnt wird (wie im Backend). */
export const MAX_BILD_BYTES = 1024 * 1024;

const ERLAUBTE_BILD_TYPEN = ['png', 'jpeg', 'gif', 'webp'] as const;

/** Nur `data:image/(png|jpeg|gif|webp);base64,…` bis `maxBytes` (in Signaturen 1 MB). */
export function istErlaubtesBildDataUri(wert: string | null | undefined, maxBytes = MAX_BILD_BYTES): boolean {
    if (!wert || !wert.startsWith('data:image/')) return false;
    const komma = wert.indexOf(',');
    if (komma < 0) return false;
    const kopf = wert.slice(0, komma).toLowerCase();
    const typOk = ERLAUBTE_BILD_TYPEN.some((typ) => kopf === `data:image/${typ};base64`);
    if (!typOk) return false;
    const daten = wert.slice(komma + 1);
    if (!daten || !/^[A-Za-z\d+/]+={0,2}$/.test(daten)) return false;
    return dataUriBytes(wert) <= maxBytes;
}

/** Ungefähre Dateigröße eines Base64-Data-URIs in Bytes. */
export function dataUriBytes(wert: string): number {
    const komma = wert.indexOf(',');
    if (komma < 0) return 0;
    const daten = wert.slice(komma + 1);
    const polster = daten.endsWith('==') ? 2 : daten.endsWith('=') ? 1 : 0;
    return Math.max(0, Math.floor((daten.length * 3) / 4) - polster);
}

/** Bildquelle: https-Link oder erlaubter Data-URI, sonst leer. */
export function sichereBildUrl(eingabe: string | null | undefined): string {
    const wert = (eingabe ?? '').trim();
    if (!wert) return '';
    if (wert.startsWith('data:')) return istErlaubtesBildDataUri(wert) ? wert : '';
    const geprueft = toSafeResourceUrl(wert, ['https:']);
    return geprueft.startsWith('https://') ? geprueft : '';
}

/** Es steht etwas im Bildfeld, das (noch) kein Bild ergibt, z. B. ein halb getippter Link. */
export const istUngueltigesBild = (wert: string): boolean => wert.trim() !== '' && !sichereBildUrl(wert);

/**
 * Dropbox-Freigabelinks zeigen eine Webseite statt des Bildes. Mit `raw=1`
 * liefert Dropbox das Bild selbst – das hängen wir automatisch an.
 */
export function bildLinkAufbereiten(eingabe: string): string {
    const wert = eingabe.trim();
    if (!wert.startsWith('https://')) return wert;
    try {
        const url = new URL(wert);
        const istDropbox = url.hostname === 'dropbox.com' || url.hostname.endsWith('.dropbox.com');
        if (!istDropbox || url.searchParams.get('raw') === '1') return wert;
        url.searchParams.delete('dl');
        url.searchParams.set('raw', '1');
        return url.href;
    } catch {
        return wert;
    }
}
