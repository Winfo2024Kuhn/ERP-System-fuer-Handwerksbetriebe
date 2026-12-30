/**
 * Größte Nachricht, die unser Mailserver (T-Online) noch annimmt.
 *
 * <p>Bewusst mit den dezimalen 20.000.000 Bytes gerechnet und nicht mit 20 MiB:
 * Wo genau der Server die Grenze zieht, ist nicht dokumentiert, und die
 * vorsichtigere Zahl kostet uns nur ein knappes Megabyte.</p>
 */
const MAX_NACHRICHT_BYTES = 20_000_000;

/**
 * Platz für alles, was neben den Anhängen in der Nachricht steckt: Kopfzeilen,
 * HTML-Text, Signatur, das zitierte Original einer Antwort und die
 * MIME-Trennzeilen zwischen den Teilen.
 */
const RESERVE_FUER_NACHRICHT_BYTES = 1024 * 1024;

/**
 * Anhänge reisen in E-Mails Base64-kodiert: Aus je 3 Bytes werden 4 (Faktor
 * 1,333), dazu kommt alle 76 Zeichen ein Zeilenumbruch (rund 1,4 %).
 */
const BASE64_FAKTOR = 1.353;

/**
 * Obergrenze für alle Anhänge einer E-Mail zusammen – gemessen an den rohen
 * Dateigrößen, wie sie hier im Formular stehen.
 *
 * <p>Früher standen hier schlicht 20 MB. Damit meldete das Formular "passt",
 * während die kodierte Nachricht schon bei 27 MB lag und T-Online den Versand
 * ablehnte. Der Fehler fiel dem Nutzer erst beim Senden auf die Füße.</p>
 */
export const MAX_ATTACHMENT_BYTES =
    Math.floor((MAX_NACHRICHT_BYTES - RESERVE_FUER_NACHRICHT_BYTES) / BASE64_FAKTOR);

export const formatFileSize = (bytes: number): string => {
    if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

const RASTERBILD_TYPEN: Record<string, string> = {
    jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', gif: 'image/gif', webp: 'image/webp', bmp: 'image/bmp',
};

/**
 * Sicherer Bildtyp für die Vorschau, `null` = kein Rasterbild. Die Endung zählt vor dem gemeldeten
 * Typ: Eine als .png benannte Webseite bekäme sonst eine Adresse im Programm, die ihr Skript ausführt.
 * SVG bleibt draußen, weil es selbst Skripte enthalten kann.
 */
export function rasterbildTyp(file: File): string | null {
    const endung = file.name.split('.').pop()?.toLowerCase() ?? '';
    const typ = file.type.toLowerCase();
    if (endung === 'svg' || typ.startsWith('image/svg')) return null;
    return RASTERBILD_TYPEN[endung] ?? (typ.startsWith('image/') ? typ : null);
}

export const isImageAttachment = (file: File): boolean => rasterbildTyp(file) !== null;

export const isPdfAttachment = (file: File): boolean =>
    file.type === 'application/pdf' || /\.pdf$/i.test(file.name);

/** Hochgeladene Datei im Formular; `sourceDokumentId` bei Dateien aus Projekt/Anfrage. */
export interface UploadedFile {
    /** Feste Kennung für die Liste (Schlüssel, Entfernen) – nie der Index. */
    id: string;
    file: File;
    sourceDokumentId?: number;
}

let laufendeNummer = 0;

/** Neuer Eintrag mit fester Kennung. */
export function neuerAnhang(file: File, sourceDokumentId?: number): UploadedFile {
    laufendeNummer += 1;
    const eintrag: UploadedFile = { id: `anhang-${laufendeNummer}`, file };
    if (sourceDokumentId !== undefined) eintrag.sourceDokumentId = sourceDokumentId;
    return eintrag;
}

/**
 * Welche Dateien passen noch zu den schon belegten Bytes in die Grenze? Dateien,
 * die nicht passen, fallen weg (`zuGross`); kleinere dahinter dürfen noch rein.
 */
export function passendeAnhaenge(dateien: File[], belegtBytes: number): { angenommen: File[]; zuGross: boolean } {
    const angenommen: File[] = [];
    let groesse = belegtBytes;
    let zuGross = false;
    for (const datei of dateien) {
        if (groesse + datei.size > MAX_ATTACHMENT_BYTES) {
            zuGross = true;
            continue;
        }
        angenommen.push(datei);
        groesse += datei.size;
    }
    return { angenommen, zuGross };
}

/** Meldung, wenn die Anhänge zusammen zu groß werden. */
export const ANHANG_ZU_GROSS = `Anhänge dürfen zusammen höchstens ${formatFileSize(MAX_ATTACHMENT_BYTES)} groß sein.`;
