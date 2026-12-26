import { describe, expect, it } from 'vitest';
import { betreffLesbar, betreffRoh, betreffVorschau, chipsSchuetzen, ohneAltenTitel, vonEditor, vorschauHtml, zuEditor } from './platzhalter';

const TEXT = '<p>Ich bin vom {{start}} bis {{ende}} weg.</p>';
const WERTE = { start: '23.12.2026', ende: '10.01.2027' };

describe('Platzhalter in der Nachricht', () => {
    it('stehen im Feld als lesbare Chips und kommen unverändert wieder heraus', () => {
        const imFeld = zuEditor(TEXT);
        expect(imFeld).not.toContain('{{');
        expect(imFeld).toMatch(/data-platzhalter="start"[^>]*>Beginn<\/span>/);
        expect(imFeld).toMatch(/data-platzhalter="ende"[^>]*>Ende<\/span>/);
        expect(vonEditor(imFeld)).toBe(TEXT);
    });

    it('macht aus alter Klartext-Nachricht sicheres HTML mit Zeilenumbrüchen', () => {
        expect(vonEditor(zuEditor('Müller & Sohn\nbis {{ende}}'))).toBe('Müller &amp; Sohn<br>bis {{ende}}');
    });

    it('schützt Chips vor dem Hineintippen, auch frisch eingefügte', () => {
        const feld = document.createElement('div');
        feld.append(Object.assign(document.createElement('span'), { textContent: 'Beginn' }));
        (feld.firstChild as HTMLElement).dataset.platzhalter = 'start';
        chipsSchuetzen(feld);
        expect((feld.firstChild as HTMLElement).getAttribute('contenteditable')).toBe('false');
    });

    it('löst einen unbekannten Chip in seinen Text auf', () => {
        expect(vonEditor('<p><span data-platzhalter="boese">Hallo</span></p>')).toBe('<p>Hallo</p>');
    });

    it('zeigt in der Vorschau echte Daten, ohne Datum Auslassungspunkte, und nie fremdes Skript', () => {
        expect(vorschauHtml(TEXT, WERTE)).toBe('<p>Ich bin vom 23.12.2026 bis 10.01.2027 weg.</p>');
        expect(vorschauHtml(TEXT, {})).toBe('<p>Ich bin vom … bis … weg.</p>');
        expect(vorschauHtml('<p>Hallo<img src="x" onerror="alert(1)"></p>', WERTE)).not.toContain('onerror');
        expect(vorschauHtml('<p>{{start}}</p>', { start: '<img src=x>' })).toBe('<p>&lt;img src=x&gt;</p>');
    });

    it('Groß- und Kleinschreibung der Platzhalter ist egal', () => {
        expect(vorschauHtml('<p>{{START}} bis {{Ende}}</p>', WERTE)).toBe('<p>23.12.2026 bis 10.01.2027</p>');
        expect(vonEditor(zuEditor('<p>{{START}} bis {{Ende}}</p>'))).toBe('<p>{{start}} bis {{ende}}</p>');
    });

    it('zeigt statt des alten internen Titels überall „Abwesenheit“, wie beim Versand', () => {
        expect(vorschauHtml('<p>{{title}}, {{Title}}</p>', WERTE)).toBe('<p>Abwesenheit, Abwesenheit</p>');
        expect(zuEditor('<p>{{title}}</p>')).toBe('<p>Abwesenheit</p>');
    });

    it('nimmt den alten internen Titel nicht in eine neue Nachricht mit', () => {
        expect(ohneAltenTitel('<p>{{title}}: bis {{ende}}</p>')).toBe('<p>: bis {{ende}}</p>');
        expect(ohneAltenTitel('{{TITLE}} weg')).toBe(' weg');
    });
});

describe('Betreff', () => {
    it('zeigt Platzhalter lesbar und sendet sie wieder als Code', () => {
        const roh = 'Automatische Antwort: {{subject}}';
        expect(betreffLesbar(roh)).toBe('Automatische Antwort: [Betreff der Mail]');
        expect(betreffRoh(betreffLesbar(roh))).toBe(roh);
        expect(betreffRoh('Weg bis [Ende]')).toBe('Weg bis {{ende}}');
    });

    it('Vorschau: leer bekommt den Standard, sonst echte Werte', () => {
        expect(betreffVorschau('', WERTE, 'Ihr Angebot')).toBe('Automatische Antwort: Ihr Angebot');
        expect(betreffVorschau('Weg bis {{ende}}', WERTE, 'Ihr Angebot')).toBe('Weg bis 10.01.2027');
    });

    it('Groß- und Kleinschreibung ist egal, der alte interne Titel heißt „Abwesenheit“', () => {
        expect(betreffLesbar('{{Title}} bis {{ENDE}}')).toBe('Abwesenheit bis [Ende]');
        expect(betreffVorschau('{{Title}} bis {{ENDE}}: {{Subject}}', WERTE, 'Ihr Angebot')).toBe('Abwesenheit bis 10.01.2027: Ihr Angebot');
    });
});
