import { describe, expect, it } from 'vitest';
import { fuegePlatzhalterEin, leseHtmlDatei, PLATZHALTER_GRUPPEN } from './eigenesHtml';

describe('fuegePlatzhalterEin', () => {
    it('setzt an der Schreibmarke ein und ersetzt eine Markierung', () => {
        expect(fuegePlatzhalterEin('<p></p>', 3, 3, 'NAME')).toEqual({ html: '<p>{{NAME}}</p>', marke: 11 });
        expect(fuegePlatzhalterEin('<p>XX</p>', 3, 5, 'FIRMA').html).toBe('<p>{{FIRMA}}</p>');
    });
    it('fügt Bilder als fertiges Bild ein, in einem Attribut nur den Platzhalter', () => {
        expect(fuegePlatzhalterEin('', 0, 0, 'LOGO').html).toBe('<img src="{{LOGO}}" alt="Logo" width="150">');
        expect(fuegePlatzhalterEin('<img src="">', 10, 10, 'LOGO').html).toBe('<img src="{{LOGO}}">');
    });
    it('kennt alle Platzhalter aus dem Vertrag', () => {
        expect(PLATZHALTER_GRUPPEN.flatMap((g) => g.platzhalter.map((p) => p.name)).sort()).toEqual([
            'ABTEILUNG', 'ADRESSE', 'BANNER', 'EMAIL', 'EMAIL_LINK', 'FARBE', 'FAX', 'FIRMA', 'FOTO', 'LOGO', 'MOBIL', 'MOBIL_LINK',
            'NAME', 'POSITION', 'SLOGAN', 'TELEFON', 'TELEFON_LINK', 'WEBSITE', 'WEBSITE_LINK', 'ZUSATZ',
        ]);
    });
});

describe('leseHtmlDatei', () => {
    it('liest UTF-8 und ältere Windows-Dateien mit richtigen Umlauten', async () => {
        expect(await leseHtmlDatei(new File(['<p>Grüße</p>'], 'signatur.html'))).toBe('<p>Grüße</p>');
        expect(await leseHtmlDatei(new File([new Uint8Array([0x47, 0x72, 0xfc, 0xdf, 0x65])], 'signatur.HTM'))).toBe('Grüße');
    });
    it('lehnt andere, leere und zu große Dateien verständlich ab', async () => {
        await expect(leseHtmlDatei(new File(['x'], 'signatur.docx'))).rejects.toThrow('Nur HTML-Dateien (.html oder .htm) sind möglich.');
        await expect(leseHtmlDatei(new File(['  '], 'leer.html'))).rejects.toThrow('Die Datei ist leer.');
        await expect(leseHtmlDatei(new File(['x'.repeat(3_000_001)], 'gross.html'))).rejects.toThrow('Die Datei ist zu groß');
    });
});
