/**
 * Dateiart-Symbole aus `public/` (PDF, Excel, Tenado, HiCAD) für Anhang- und
 * Dokumentlisten. Andere Dateien bekommen `null`; dann zeigt der Aufrufer ein
 * Lucide-Symbol (z. B. `File`).
 */
const ORDNER = import.meta.env.BASE_URL || '/';

const SYMBOLE: Record<string, string> = {
    pdf: 'pdf_icon.jpg',
    xls: 'excel_image.jpg',
    xlsx: 'excel_image.jpg',
    xlsm: 'excel_image.jpg',
    xlsb: 'excel_image.jpg',
    tcd: 'tenado_logo.jpg',
    sza: 'hicad_logo.png',
};

export function dateiSymbolUrl(dateiname: string | null | undefined): string | null {
    const name = (dateiname ?? '').toLowerCase();
    const punkt = name.lastIndexOf('.');
    if (punkt < 0) return null;
    const symbol = SYMBOLE[name.slice(punkt + 1)];
    return symbol ? `${ORDNER}${symbol}` : null;
}
