import { describe, expect, it } from 'vitest';
import { BELEG_DATEI, DOKUMENT_DATEI, RECHNUNG_DATEI, dateiArt, dateiFehler } from './dateiRegel';

const datei = (name: string, type = '', groesse = 3) => Object.defineProperty(new File(['abc'], name, { type }), 'size', { value: groesse });

describe('dateiFehler', () => {
    it('nimmt PDF, XML und Fotos an, auch wenn der Browser keinen Typ nennt', () => {
        for (const name of ['a.PDF', 'a.xml', 'a.jpg', 'a.jpeg', 'a.png']) expect(dateiFehler(datei(name), DOKUMENT_DATEI)).toBeNull();
        expect(dateiFehler(datei('a.docx'), DOKUMENT_DATEI)).toBe('Diese Datei geht hier nicht. Nimm PDF, XML, JPG oder PNG.');
        expect(dateiFehler(datei('falsch.pdf', 'text/html'), DOKUMENT_DATEI)).toBeTruthy();
    });

    it('lehnt leere und zu große Dateien ab', () => {
        expect(dateiFehler(datei('a.pdf', '', 0), RECHNUNG_DATEI)).toBe('Die Datei ist leer.');
        expect(dateiFehler(datei('a.pdf', '', 25 * 1024 * 1024 + 1), RECHNUNG_DATEI)).toBe('Die Datei ist zu groß. Erlaubt sind 25 MB.');
        expect(dateiFehler(datei('a.pdf', '', 25 * 1024 * 1024), RECHNUNG_DATEI)).toBeNull();
    });

    it('Belege sind Bild oder PDF, keine XML', () => {
        expect(dateiFehler(datei('bon.webp', 'image/webp'), BELEG_DATEI)).toBeNull();
        expect(dateiFehler(datei('bon.pdf', 'application/pdf'), BELEG_DATEI)).toBeNull();
        expect(dateiFehler(datei('rechnung.xml', 'text/xml'), BELEG_DATEI)).toBeTruthy();
    });
});

it('dateiArt nimmt den Typ des Browsers, sonst die Endung', () => {
    expect(dateiArt(datei('a.jpg', 'image/jpeg'))).toBe('image/jpeg');
    expect(dateiArt(datei('a.PDF'))).toBe('application/pdf');
    expect(dateiArt(datei('a.jpg'))).toBe('image/jpeg');
    expect(dateiArt(datei('a.xyz'))).toBe('');
});
