import { describe, expect, it } from 'vitest';
import { zitatHtml, zitatKopf, zitatKopfDatum } from './zitat';

describe('zitatKopfDatum', () => {
    it('schreibt Datum und Uhrzeit deutsch', () => {
        expect(zitatKopfDatum('2026-12-01T09:30:00')).toBe('01.12.2026, 09:30 Uhr');
    });

    it('bleibt ohne Datum leer statt „Invalid Date“', () => {
        expect(zitatKopfDatum(undefined)).toBe('');
        expect(zitatKopfDatum('')).toBe('');
    });
});

describe('zitatKopf', () => {
    it('nennt Datum und Absender', () => {
        expect(zitatKopf('2026-12-01T09:30:00', 'Max Mustermann', 'schrieb')).toBe('Am 01.12.2026, 09:30 Uhr schrieb Max Mustermann:');
        expect(zitatKopf('2026-12-01T09:30:00', 'Sie', 'schrieben', 'an max@example.com'))
            .toBe('Am 01.12.2026, 09:30 Uhr schrieben Sie an max@example.com:');
    });

    it('bildet ohne Datum einen vollständigen Satz statt „Am  schrieb …“', () => {
        expect(zitatKopf(undefined, 'Max Mustermann', 'schrieb')).toBe('Max Mustermann schrieb:');
        expect(zitatKopf('', 'Sie', 'schrieben', 'an max@example.com')).toBe('Sie schrieben an max@example.com:');
    });
});

describe('zitatHtml', () => {
    it('entfernt Skripte, Stile und Stilvorlagen und lässt den Inhalt stehen', () => {
        const html = zitatHtml('<p>Hallo Max</p><script>alert(1)</script><style>p{}</style><link rel="stylesheet" href="x.css">');
        expect(html).toBe('<p>Hallo Max</p>');
    });

    it('entfernt aus einer vollständigen HTML-Mail Titel, Meta-Angaben und Basis-Adresse', () => {
        const html = zitatHtml('<html><head><title>Rundschreiben</title><meta charset="utf-8"><base href="https://example.com/">'
            + '</head><body><p>Hallo Max</p></body></html>');
        expect(html).toBe('<p>Hallo Max</p>');
    });

    it('führt beim Bereinigen nichts aus', () => {
        let ausgefuehrt = false;
        (window as unknown as { zitatTest: () => void }).zitatTest = () => { ausgefuehrt = true; };
        zitatHtml('<img src="x" onerror="window.zitatTest()">');
        expect(ausgefuehrt).toBe(false);
    });

    it('gibt bei leerem Text einen leeren Text zurück', () => {
        expect(zitatHtml(undefined)).toBe('');
    });

    it('behält die Zeilen einer reinen Textmail, sonst klebte die Anschrift in einer Zeile', () => {
        expect(zitatHtml('Hallo,\r\npasst Dienstag?\n\nErika Musterfrau\nMusterweg 5'))
            .toBe('Hallo,<br>passt Dienstag?<br><br>Erika Musterfrau<br>Musterweg 5');
        expect(zitatHtml('Von Erika <b>Musterfrau</b>\nMusterweg 5')).toBe('Von Erika <b>Musterfrau</b><br>Musterweg 5');
    });

    it('lässt Umbrüche im Quelltext einer HTML-Mail in Ruhe', () => {
        expect(zitatHtml('<p>Erika\nMusterfrau</p>\n<p>Musterweg 5</p>')).toBe('<p>Erika\nMusterfrau</p>\n<p>Musterweg 5</p>');
        expect(zitatHtml('Erika\nMusterfrau<br>Musterweg 5')).toBe('Erika\nMusterfrau<br>Musterweg 5');
    });
});
