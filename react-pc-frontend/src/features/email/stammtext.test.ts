/**
 * Text aus der Vorlage: markieren, als gesperrt erkennen, Markierung vor dem Versand entfernen.
 * DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it } from 'vitest';
import { parseHtmlInert } from '../../lib/htmlSanitizer';
import { entferneStammtextMarken, istGesperrterStammtext, markiereStammtext } from './stammtext';

const VORLAGE = '<p>Sehr geehrter Herr Mustermann,</p><p>im Anhang finden Sie das Angebot.<br>Bei Fragen rufen Sie an.</p>'
    + '<p><br></p><p><strong>Bauvorhaben:</strong> <span style="color:#C00000">Balkon</span><br></p>';
const LOSE = 'Sehr geehrter Herr Mustermann,<br><br>im Anhang <b>das Angebot</b>.<br>Danke.';
const FREIGABE = '<div style="margin:24px 0;border-left:3px solid #500010;"><p>Online annehmen</p>'
    + '<table role="presentation"><tbody><tr><td><a href="https://example.org/a">Jetzt ansehen</a></td></tr></tbody></table></div>';

const dom = (html: string) => parseHtmlInert(html);
const texte = (html: string) => [...dom(html).querySelectorAll('[data-stammtext]')].map(e => e.textContent);
const ohneMarken = (html: string) => { const d = dom(html); entferneStammtextMarken(d); return d.innerHTML; };

describe('markiereStammtext', () => {
    it('markiert jede Textzeile der Vorlage für sich, leere Zeilen nicht', () => {
        expect(texte(markiereStammtext(VORLAGE))).toEqual([
            'Sehr geehrter Herr Mustermann,', 'im Anhang finden Sie das Angebot.', 'Bei Fragen rufen Sie an.', 'Bauvorhaben: Balkon',
        ]);
    });
    it('markiert lose Zeilen zwischen Umbrüchen samt Fettschrift', () => {
        expect(texte(markiereStammtext(LOSE))).toEqual(['Sehr geehrter Herr Mustermann,', 'im Anhang das Angebot.', 'Danke.']);
    });
    it('markiert Tabellen, Knöpfe und den Kasten zum Online-Annehmen als Ganzes', () => {
        const html = markiereStammtext(`${FREIGABE}<table><tbody><tr><td>A</td><td>B</td></tr></tbody></table>`);
        const marken = [...dom(html).querySelectorAll('[data-stammtext]')];
        expect(marken.map(e => e.tagName)).toEqual(['DIV', 'TABLE']);
    });
    it('markiert Listenpunkte einzeln', () => {
        expect(texte(markiereStammtext('<ul><li>Eins</li><li>Zwei</li></ul>'))).toEqual(['Eins', 'Zwei']);
    });
    it('lässt Signatur und zitierte Mail aus', () => {
        const html = markiereStammtext('<p>Hallo</p><div class="email-signature"><p>Max</p></div><div class="email-quote">Alt</div>');
        expect(texte(html)).toEqual(['Hallo']);
    });
    it('nutzt nur Kennungen aus Ziffern und Kleinbuchstaben', () => {
        for (const e of dom(markiereStammtext(VORLAGE)).querySelectorAll('[data-stammtext]')) {
            expect(e.getAttribute('data-stammtext')).toMatch(/^[0-9a-z]{1,32}$/);
        }
    });
    it.each([VORLAGE, LOSE, FREIGABE])('ohne Marken steht wieder genau die Vorlage da', (html) => {
        expect(ohneMarken(markiereStammtext(html))).toBe(ohneMarken(html));
        expect(ohneMarken(markiereStammtext(html))).toBe(dom(html).innerHTML);
    });
});

describe('istGesperrterStammtext', () => {
    const erste = (html: string) => dom(html).querySelector('[data-stammtext]')!;
    it('gilt, solange der Text derselbe ist, auch bei anderem Leerraum', () => {
        const e = erste(markiereStammtext('<p>Guten Tag Max</p>'));
        expect(istGesperrterStammtext(e)).toBe(true);
        e.textContent = ' Guten\u00a0Tag  Max ';
        expect(istGesperrterStammtext(e)).toBe(true);
    });
    it('eine geänderte Zeile ist eigener Text', () => {
        const e = erste(markiereStammtext('<p>Guten Tag Max</p>'));
        e.textContent = 'Guten Tag Max, wie besprochen';
        expect(istGesperrterStammtext(e)).toBe(false);
    });
    it('eine beim Enter kopierte Marke sperrt die neue Zeile nicht', () => {
        const e = erste(markiereStammtext('<p>Guten Tag Max</p>'));
        const kopie = e.cloneNode(false) as Element;
        expect(istGesperrterStammtext(kopie)).toBe(false);
        kopie.textContent = 'Eigener Satz';
        expect(istGesperrterStammtext(kopie)).toBe(false);
    });
});

describe('entferneStammtextMarken', () => {
    it('behält Spans mit eigener Gestaltung und entfernt Platzhalter-Angaben', () => {
        expect(ohneMarken('<span data-stammtext="a1" style="color: red;">A</span><div data-fest="1">x</div>'))
            .toBe('<span style="color: red;">A</span><div>x</div>');
    });
});
