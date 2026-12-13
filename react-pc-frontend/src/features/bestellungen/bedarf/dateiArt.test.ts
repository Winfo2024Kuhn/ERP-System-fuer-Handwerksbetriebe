/** Dateiart der Anhänge im Bestell-Dialog: Endung, Bild/PDF. Symbole: lib/dateiSymbol.ts. */
import { describe, expect, it } from 'vitest';
import { dateiEndung, istBildDatei, istPdfDatei } from './dateiArt';

describe('dateiArt', () => {
    it('liest die Endung klein geschrieben', () => {
        expect(dateiEndung('Aufmass.PDF')).toBe('pdf');
        expect(dateiEndung('plan.v2.xlsx')).toBe('xlsx');
        expect(dateiEndung('ohneEndung')).toBe('ohneendung');
        expect(dateiEndung('')).toBe('');
    });

    it('erkennt Bilder und PDFs an der Endung', () => {
        for (const name of ['a.jpg', 'a.JPEG', 'a.png', 'a.gif', 'a.webp', 'a.bmp']) expect(istBildDatei(name)).toBe(true);
        expect(istBildDatei('a.pdf')).toBe(false);
        expect(istPdfDatei('Bestellung.pdf')).toBe(true);
        expect(istPdfDatei('Bestellung.png')).toBe(false);
    });
});
