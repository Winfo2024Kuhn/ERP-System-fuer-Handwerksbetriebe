import { describe, expect, it } from 'vitest';
import { listenFussText } from './listenFuss';

describe('listenFussText', () => {
    it('zeigt „X von Y“, wenn der Ordner mehr hat als geladen', () => {
        expect(listenFussText({ sichtbar: 50, gesamt: 140, art: 'mails' })).toBe('50 von 140 Nachrichten');
    });

    it('zeigt nur die Zahl, wenn alles da ist oder keine Gesamtzahl gilt', () => {
        expect(listenFussText({ sichtbar: 1, gesamt: 1, art: 'mails' })).toBe('1 Nachricht');
        expect(listenFussText({ sichtbar: 3, gesamt: null, art: 'treffer' })).toBe('3 Treffer');
        expect(listenFussText({ sichtbar: 1, gesamt: null, art: 'entwuerfe' })).toBe('1 Entwurf');
        expect(listenFussText({ sichtbar: 2, gesamt: 9, art: 'entwuerfe' })).toBe('2 von 9 Entwürfe');
    });
});
