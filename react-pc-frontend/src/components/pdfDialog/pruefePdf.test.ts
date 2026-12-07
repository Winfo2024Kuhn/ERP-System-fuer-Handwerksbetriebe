import { describe, expect, it } from 'vitest';
import { MAX_PDF_BYTES, pruefePdf } from './pruefePdf';

const pdf = (name: string, groesse = 1000, typ = 'application/pdf') => {
    const datei = new File(['x'], name, { type: typ });
    Object.defineProperty(datei, 'size', { value: groesse });
    return datei;
};

describe('pruefePdf', () => {
    it('nimmt eine PDF bis 20 MB an, auch mit großer Endung', () => {
        expect(MAX_PDF_BYTES).toBe(20 * 1024 * 1024);
        expect(pruefePdf(pdf('lohn.PDF', MAX_PDF_BYTES))).toBeNull();
    });
    it('lehnt andere Dateien und zu große ab', () => {
        expect(pruefePdf(pdf('lohn.jpg', 1000, 'image/jpeg'))).toBe('Bitte eine PDF-Datei auswählen.');
        expect(pruefePdf(pdf('lohn.pdf', MAX_PDF_BYTES + 1))).toBe('Die Datei ist zu groß (höchstens 20 MB).');
    });
});
