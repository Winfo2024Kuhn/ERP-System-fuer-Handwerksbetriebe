/** Dateiart der Anhänge im Bestell-Dialog, erkannt an der Endung. Symbole: `lib/dateiSymbol.ts`. */

const BILD_ENDUNGEN = ['jpg', 'jpeg', 'png', 'gif', 'webp', 'bmp'];

export const dateiEndung = (dateiname: string): string =>
    dateiname.split('.').pop()?.toLowerCase() || '';

export const istBildDatei = (dateiname: string): boolean => BILD_ENDUNGEN.includes(dateiEndung(dateiname));

export const istPdfDatei = (dateiname: string): boolean => dateiEndung(dateiname) === 'pdf';
