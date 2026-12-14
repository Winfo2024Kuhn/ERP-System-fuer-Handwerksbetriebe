/**
 * Dateityp (MIME) einer Datei, die nicht frisch vom Rechner kommt.
 *
 * <p>Beim Hochladen rät Browser oder Betriebssystem den Typ und der Server
 * speichert ihn so. Lädt man die Datei später wieder (z. B. als E-Mail-Anhang
 * aus den Projekt-Dateien), kommen dabei Werte wie `application/x-pdf`,
 * `binary/octet-stream` oder `application/pdf; charset=binary` zurück. Bei
 * einer bekannten Endung ist die Endung verlässlicher.</p>
 */

const TYP_JE_ENDUNG: Record<string, string> = {
    pdf: 'application/pdf',
    jpg: 'image/jpeg',
    jpeg: 'image/jpeg',
    png: 'image/png',
    gif: 'image/gif',
    webp: 'image/webp',
    heic: 'image/heic',
    heif: 'image/heif',
    bmp: 'image/bmp',
    tif: 'image/tiff',
    tiff: 'image/tiff',
    txt: 'text/plain',
    csv: 'text/csv',
    doc: 'application/msword',
    docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    xls: 'application/vnd.ms-excel',
    xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    odt: 'application/vnd.oasis.opendocument.text',
    ods: 'application/vnd.oasis.opendocument.spreadsheet',
    ppt: 'application/vnd.ms-powerpoint',
    pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
    odp: 'application/vnd.oasis.opendocument.presentation',
    rtf: 'application/rtf',
    xml: 'application/xml',
    msg: 'application/vnd.ms-outlook',
    zip: 'application/zip',
};

/** Allgemeine Typen sagen nichts über den Inhalt; ein genauerer Wert geht vor. */
const ALLGEMEINE_TYPEN = new Set(['application/octet-stream', 'binary/octet-stream']);

const RUECKFALL = 'application/octet-stream';

/** Typ zur Endung des Dateinamens, `null` bei unbekannter oder fehlender Endung. */
export function mimeTypAusDateiname(dateiname: string | null | undefined): string | null {
    const name = (dateiname ?? '').toLowerCase();
    const punkt = name.lastIndexOf('.');
    if (punkt < 0) return null;
    return TYP_JE_ENDUNG[name.slice(punkt + 1)] ?? null;
}

/** Typ ohne Parameter (`; charset=…`), ohne Leerzeichen, klein geschrieben. */
export function bereinigterMimeTyp(typ: string | null | undefined): string {
    return (typ ?? '').split(';')[0].trim().toLowerCase();
}

/**
 * Typ für eine Datei: bekannte Endung zuerst, sonst der erste brauchbare der
 * übrigen Werte (bereinigt, allgemeine nur, wenn nichts Genaueres da ist),
 * zuletzt `application/octet-stream`.
 */
export function dateitypFuer(dateiname: string | null | undefined, ...kandidaten: (string | null | undefined)[]): string {
    const ausEndung = mimeTypAusDateiname(dateiname);
    if (ausEndung) return ausEndung;
    const bereinigt = kandidaten.map(bereinigterMimeTyp).filter(Boolean);
    return bereinigt.find(typ => !ALLGEMEINE_TYPEN.has(typ)) ?? RUECKFALL;
}
