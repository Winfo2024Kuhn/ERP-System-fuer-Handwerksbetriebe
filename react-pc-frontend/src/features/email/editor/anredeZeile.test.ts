import { describe, expect, it, vi } from 'vitest';
import { istGesperrterStammtext, markiereStammtext } from '../stammtext';
import { erkenneAnrede, ersetzeAnredeZeile, vorlagenAnrede } from './anredeZeile';

function editorMit(html: string): HTMLDivElement {
    const editor = document.createElement('div');
    editor.contentEditable = 'true';
    // Testaufbau mit festem, eigenem HTML (keine Fremddaten).
    editor.innerHTML = html;
    return editor;
}

const MAIL = '<p>Sehr geehrter Herr Mustermann,</p><p><br></p><p>anbei die Stundenaufstellung.</p><p>Mit freundlichen Grüßen</p>';

describe('ersetzeAnredeZeile', () => {
    it('tauscht nur die Anredezeile und lässt den übrigen Text stehen', () => {
        const editor = editorMit(MAIL.replace('anbei die', 'anbei wie besprochen die'));
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Frau Musterfrau,')).toBe(true);
        expect(editor.innerHTML).toBe('<p>Sehr geehrte Frau Musterfrau,</p><p><br></p><p>anbei wie besprochen die Stundenaufstellung.</p><p>Mit freundlichen Grüßen</p>');
    });

    it('löst am Feld ein input-Ereignis aus', () => {
        const editor = editorMit(MAIL);
        const gehoert = vi.fn();
        editor.addEventListener('input', gehoert);
        ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Damen und Herren,');
        expect(gehoert).toHaveBeenCalledTimes(1);
    });

    it('findet die Zeile auch, wenn davor etwas eingefügt wurde', () => {
        const editor = editorMit(`<p>Vorab: kurze Notiz</p>${MAIL}`);
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Damen und Herren,')).toBe(true);
        expect(editor.querySelectorAll('p')[1].textContent).toBe('Sehr geehrte Damen und Herren,');
        expect(editor.querySelectorAll('p')[0].textContent).toBe('Vorab: kurze Notiz');
    });

    it('lässt eine selbst umgeschriebene Anrede in Ruhe', () => {
        const editor = editorMit(MAIL.replace('Sehr geehrter Herr Mustermann,', 'Hallo Max,'));
        const vorher = editor.innerHTML;
        const gehoert = vi.fn();
        editor.addEventListener('input', gehoert);
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Damen und Herren,')).toBe(false);
        expect(editor.innerHTML).toBe(vorher);
        expect(gehoert).not.toHaveBeenCalled();
    });

    it('erzwingt nichts, wenn die Anrede gelöscht wurde', () => {
        const editor = editorMit('<p>anbei die Stundenaufstellung.</p>');
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Damen und Herren,')).toBe(false);
        expect(editor.innerHTML).toBe('<p>anbei die Stundenaufstellung.</p>');
    });

    it('nimmt den innersten Absatz, nicht einen umschließenden Block', () => {
        const editor = editorMit('<div><p>Sehr geehrter Herr Mustermann,</p></div><p>Text</p>');
        ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Frau Musterfrau,');
        expect(editor.innerHTML).toBe('<div><p>Sehr geehrte Frau Musterfrau,</p></div><p>Text</p>');
    });

    it('setzt Namen als Text, nie als HTML', () => {
        const editor = editorMit(MAIL);
        ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrte Frau <img src=x onerror=alert(1)><script>alert(2)</script>,');
        expect(editor.querySelector('img')).toBeNull();
        expect(editor.querySelector('script')).toBeNull();
        expect(editor.querySelector('p')?.textContent).toBe('Sehr geehrte Frau <img src=x onerror=alert(1)><script>alert(2)</script>,');
    });

    it('macht ohne Editor oder bei gleicher Anrede nichts', () => {
        expect(ersetzeAnredeZeile(null, 'a', 'b')).toBe(false);
        const editor = editorMit(MAIL);
        const gehoert = vi.fn();
        editor.addEventListener('input', gehoert);
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrter Herr Mustermann,', 'Sehr geehrter Herr Mustermann,')).toBe(false);
        expect(gehoert).not.toHaveBeenCalled();
    });
});

describe('ersetzeAnredeZeile – nur die Anrede, der Rest der Zeile bleibt', () => {
    const HERR = 'Sehr geehrter Herr Max Mustermann';
    const FRAU = 'Sehr geehrte Frau Erika Musterfrau';

    it.each([
        ['Satzzeichen', '<p>Sehr geehrter Herr Max Mustermann!</p>', '<p>Sehr geehrte Frau Erika Musterfrau!</p>'],
        ['Text dahinter', '<p>Sehr geehrter Herr Max Mustermann, anbei <b>das Angebot</b>.</p>', '<p>Sehr geehrte Frau Erika Musterfrau, anbei <b>das Angebot</b>.</p>'],
        ['Umbruch dahinter', '<p>Sehr geehrter Herr Max Mustermann,<br>anbei das Angebot.</p>', '<p>Sehr geehrte Frau Erika Musterfrau,<br>anbei das Angebot.</p>'],
        ['Zeile nach einem Umbruch', '<p>AN-2026-1<br>Sehr geehrter Herr Max Mustermann,</p>', '<p>AN-2026-1<br>Sehr geehrte Frau Erika Musterfrau,</p>'],
        ['geteilte Formatierung', '<p>Sehr geehrter Herr <b>Max Mustermann</b>,</p>', '<p>Sehr geehrte Frau Erika Musterfrau<b></b>,</p>'],
        ['geschütztes Leerzeichen', '<p>Sehr geehrter Herr&nbsp;Max Mustermann,</p>', '<p>Sehr geehrte Frau Erika Musterfrau,</p>'],
        ['Text ohne Absatz', 'Sehr geehrter Herr Max Mustermann,<p>anbei</p>', 'Sehr geehrte Frau Erika Musterfrau,<p>anbei</p>'],
    ])('%s', (_name, vorher, nachher) => {
        const editor = editorMit(vorher);
        expect(ersetzeAnredeZeile(editor, HERR, FRAU)).toBe(true);
        expect(editor.innerHTML).toBe(nachher);
    });

    it('lässt eine erweiterte Anrede stehen', () => {
        const editor = editorMit('<p>Sehr geehrte Damen und Herren der Musterbau GmbH,</p><p>Text Sehr geehrte Damen und Herren,</p>');
        expect(ersetzeAnredeZeile(editor, 'Sehr geehrte Damen und Herren', FRAU)).toBe(false);
    });

    it('tauscht nie in Signatur oder zitierter Mail', () => {
        const editor = editorMit(`<p><br></p><div class="email-signature"><p>${HERR},</p></div><div class="email-quote"><p>${HERR},</p></div>`);
        const vorher = editor.innerHTML;
        expect(ersetzeAnredeZeile(editor, HERR, FRAU)).toBe(false);
        expect(editor.innerHTML).toBe(vorher);
    });

    it('hält eine Vorlagenzeile als Vorlage markiert, damit die KI den Namen nicht bekommt', () => {
        const editor = editorMit(markiereStammtext(`<p>${HERR},</p>`));
        ersetzeAnredeZeile(editor, HERR, FRAU);
        const marke = editor.querySelector('[data-stammtext]')!;
        expect(marke.textContent).toBe(`${FRAU},`);
        expect(istGesperrterStammtext(marke)).toBe(true);
    });
});

describe('erkenneAnrede', () => {
    it('findet die gesetzte Anrede, den längsten passenden Text zuerst', () => {
        const editor = editorMit('<p>Hallo</p><p>Sehr geehrter Herr Max Mustermann,</p>');
        expect(erkenneAnrede(editor, ['Sehr geehrte Damen und Herren', 'Sehr geehrter Herr Max Mustermann'])).toBe('Sehr geehrter Herr Max Mustermann');
        expect(erkenneAnrede(editor, ['Sehr geehrter Herr Max'])).toBeNull();
        expect(erkenneAnrede(null, ['x'])).toBeNull();
    });
});

describe('vorlagenAnrede', () => {
    it.each([
        ['<p>Sehr geehrter Herr Max Mustermann,</p><p>Text</p>', 'Sehr geehrter Herr Max Mustermann'],
        ['<p>Sehr geehrte&nbsp;Damen und Herren,<br>anbei</p>', 'Sehr geehrte Damen und Herren'],
        ['<p>Sehr geehrte Familie Mustermann!</p>', 'Sehr geehrte Familie Mustermann'],
        ['<p>Hallo Max,</p><p>Text</p>', null],
        ['<p>Sehr geehrte Geschäftspartner,</p>', null],
        ['<p>Text</p><div class="email-signature">Sehr geehrter Herr Muster,</div>', null],
        ['', null],
    ])('liest aus %s die Anrede %s', (html, erwartet) => {
        expect(vorlagenAnrede(html)).toBe(erwartet);
    });
});
