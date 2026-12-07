/** PDF für die Dialoge mit PDF-Spalte (Lohnabrechnung, Sammel-PDF, BG-Bescheid): höchstens 20 MB, gleiche Grenze wie der Server. */
export const MAX_PDF_BYTES = 20 * 1024 * 1024;

/** Meldung, wenn die Datei keine PDF oder zu groß ist; sonst `null`. */
export function pruefePdf(datei: File): string | null {
    const istPdf = datei.type === 'application/pdf' || datei.name.toLowerCase().endsWith('.pdf');
    if (!istPdf) return 'Bitte eine PDF-Datei auswählen.';
    if (datei.size > MAX_PDF_BYTES) return 'Die Datei ist zu groß (höchstens 20 MB).';
    return null;
}
