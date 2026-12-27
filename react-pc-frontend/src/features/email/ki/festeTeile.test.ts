/**
 * Feste Stücke (Text aus der Vorlage, Tabellen) bleiben im Browser, die KI sieht nur Platzhalter.
 * DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it } from 'vitest';
import { parseHtmlInert } from '../../../lib/htmlSanitizer';
import { entferneStammtextMarken, markiereStammtext } from '../stammtext';
import { trenneFesteTeile } from './festeTeile';

const m = markiereStammtext;
const F = (n: number) => `<div data-fest="${n}"></div>`;
function rein(html: string | null) {
    if (html === null) return null;
    const d = parseHtmlInert(html);
    entferneStammtextMarken(d);
    return d.innerHTML;
}

describe('trenneFesteTeile – was die KI bekommt', () => {
    it('schickt ohne feste Stücke den ganzen Text', () => {
        expect(trenneFesteTeile('<p>Eins</p><p><br></p><p>Zwei</p>').anfrage).toBe('<p>Eins</p><p><br></p><p>Zwei</p>');
    });
    it('ersetzt benachbarte Vorlagenzeilen samt Leerzeilen durch einen Platzhalter', () => {
        const html = `${m('<p>Anrede,</p><p><br></p><p>im Anhang<br>das Angebot</p>')}<p>mein satz</p>${m('<p>Danke</p>')}`;
        const { anfrage } = trenneFesteTeile(html);
        expect(anfrage).toBe(`${F(1)}<p>mein satz</p>${F(2)}`);
    });
    it('meldet ohne eigenen Text null', () => {
        expect(trenneFesteTeile(m('<p>Anrede,</p><p>Angebot anbei</p>')).anfrage).toBeNull();
        expect(trenneFesteTeile('<p><br></p>').anfrage).toBeNull();
        expect(trenneFesteTeile('<table><tbody><tr><td>8,0</td></tr></tbody></table>').anfrage).toBeNull();
    });
    it('hält eigene Tabellen zurück, der Text darum geht mit', () => {
        const { anfrage } = trenneFesteTeile('<p>davor</p><table><tbody><tr><td>8,0</td></tr></tbody></table><p>danach</p>');
        expect(anfrage).toBe(`<p>davor</p>${F(1)}<p>danach</p>`);
    });
    it('eine eigene Zeile mitten im Vorlagen-Absatz geht als eigener Absatz', () => {
        const html = m('<p>Zeile A<br>Zeile B</p>').replace('<br>', '<br>eigene zeile<br>');
        expect(trenneFesteTeile(html).anfrage).toBe(`${F(1)}<p>eigene zeile</p>${F(2)}`);
    });
    it('Vorlagentext mitten im eigenen Satz geht nicht mit', () => {
        const zeile = m('<p>im Anhang das Angebot</p>').replace('<p>', '<p>hallo ').replace('</p>', ' bis bald</p>');
        const { anfrage } = trenneFesteTeile(zeile);
        expect(anfrage).toBe(`<p>hallo</p>${F(1)}<p>bis bald</p>`);
    });
});

describe('trenneFesteTeile – Antwort einsetzen', () => {
    it('lässt die Vorlage zeichengleich stehen und tauscht nur den eigenen Text', () => {
        const oben = m('<p style="color: red;">Anrede,</p><p><br></p>');
        const unten = m('<p><br></p><p>Danke<br>Tschüss</p>');
        const { einsetzen } = trenneFesteTeile(`${oben}<p>mein satz</p>${unten}`);
        expect(einsetzen(`${F(1)}<p>Mein Satz.</p><p>Noch einer.</p>${F(2)}`)).toBe(`${oben}<p>Mein Satz.</p><p>Noch einer.</p>${unten}`);
    });
    it('setzt eine Zeile im Absatz als Zeile ein, nicht als neuen Absatz', () => {
        const html = m('<p>Zeile A<br>Zeile B</p>').replace('<br>', '<br>eigene zeile<br>');
        expect(rein(trenneFesteTeile(html).einsetzen(`${F(1)}<p>Eigene <b>Zeile</b>.</p><p>Zwei.</p>${F(2)}`)))
            .toBe('<p>Zeile A<br>Eigene <b>Zeile</b>.<br><br>Zwei.<br>Zeile B</p>');
    });
    it('behält Leerzeichen rund um Vorlagentext im Satz', () => {
        const zeile = m('<p>das Angebot</p>').replace('<p>', '<p>hallo ').replace('</p>', ' bis bald</p>');
        expect(rein(trenneFesteTeile(zeile).einsetzen(`<p>Hallo,</p>${F(1)}<p>Bis bald!</p>`))).toBe('<p>Hallo, das Angebot Bis bald!</p>');
    });
    it('macht aus einer Liste in der Zeile lesbare Zeilen', () => {
        const html = m('<p>A<br>B</p>').replace('<br>', '<br>eigen<br>');
        expect(rein(trenneFesteTeile(html).einsetzen(`${F(1)}<ul><li>eins</li><li>zwei</li></ul>${F(2)}`))).toBe('<p>A<br>- eins<br>- zwei<br>B</p>');
    });
    it('fasst eigenen Text über mehrere Absätze an einer Stelle zusammen', () => {
        const html = `${m('<p>A</p>').replace('</p>', '<br>eigen eins</p>')}<p>eigen zwei</p>${m('<p>B</p>').replace('<p>', '<p>eigen drei<br>')}`;
        expect(trenneFesteTeile(html).anfrage).toBe(`${F(1)}<p>eigen eins</p><p>eigen zwei</p><p>eigen drei</p>${F(2)}`);
        expect(rein(trenneFesteTeile(html).einsetzen(`${F(1)}<p>Neu.</p>${F(2)}`))).toBe('<p>A</p><p>Neu.</p><p>B</p>');
    });
    it('findet auch ohne eigenen Absatz dazwischen die richtige Stelle', () => {
        const html = `<div>${m('<p>A</p>').replace('</p>', '<br>eins</p>')}${m('<p>B</p>').replace('<p>', '<p>zwei<br>')}</div>`;
        expect(rein(trenneFesteTeile(html).einsetzen(`${F(1)}<p>Neu.</p>${F(2)}`))).toBe('<div><p>A</p><p>Neu.</p><p>B</p></div>');
    });
    it('nimmt ohne feste Stücke die Antwort, wie sie ist', () => {
        expect(trenneFesteTeile('<p>eins</p>').einsetzen('<p>Eins.</p>')).toBe('<p>Eins.</p>');
    });
    it.each([
        ['fehlt', `${F(1)}<p>Neu.</p>`],
        ['doppelt', `${F(1)}<p>Neu.</p>${F(1)}${F(2)}`],
        ['vertauscht', `${F(2)}<p>Neu.</p>${F(1)}`],
        ['mit Inhalt', `<div data-fest="1">x</div><p>Neu.</p>${F(2)}`],
        ['verschachtelt', `<ul><li>${F(1)}</li></ul><p>Neu.</p>${F(2)}`],
        ['Text an fremder Stelle', `<p>Vorweg</p>${F(1)}<p>Neu.</p>${F(2)}`],
        ['eigener Text weg', `${F(1)}${F(2)}`],
    ])('verwirft die Antwort: Platzhalter %s', (_fall, antwort) => {
        expect(trenneFesteTeile(`${m('<p>A</p>')}<p>eigen</p>${m('<p>B</p>')}`).einsetzen(antwort)).toBeNull();
    });
});
