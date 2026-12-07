import { describe, expect, it } from 'vitest';
import { brauchtEinzelabruf, mitHervorgehobenemOben } from './hervorgehobenerEintrag';

const e = (id: number, text = '') => ({ id, text });

describe('mitHervorgehobenemOben', () => {
    it('lässt die Liste unverändert, wenn nichts nachgeladen wurde', () => {
        const liste = [e(1), e(2)];
        expect(mitHervorgehobenemOben(liste, null)).toBe(liste);
    });

    it('stellt den nachgeladenen Eintrag an den Anfang', () => {
        expect(mitHervorgehobenemOben([e(1), e(2)], e(90)).map((x) => x.id)).toEqual([90, 1, 2]);
    });

    it('zeigt ihn nicht doppelt, wenn er später über „Mehr laden“ in die Liste kommt', () => {
        const ergebnis = mitHervorgehobenemOben([e(1), e(90, 'aus Liste'), e(2)], e(90, 'oben'));
        expect(ergebnis.map((x) => x.id)).toEqual([90, 1, 2]);
        expect(ergebnis[0].text).toBe('oben');
    });
});

describe('brauchtEinzelabruf', () => {
    const geladen = { eintraege: [e(1), e(2)], laedt: false, fehler: null };

    it('holt nichts ohne Hervorhebung', () => {
        expect(brauchtEinzelabruf(null, geladen)).toBe(false);
    });

    it('holt nichts, wenn der Eintrag schon auf der geladenen Seite steht', () => {
        expect(brauchtEinzelabruf(2, geladen)).toBe(false);
    });

    it('holt einzeln, wenn er nach dem Laden fehlt', () => {
        expect(brauchtEinzelabruf(90, geladen)).toBe(true);
    });

    it('wartet, solange die Liste lädt, und holt nichts bei Fehler der Liste', () => {
        expect(brauchtEinzelabruf(90, { ...geladen, eintraege: [], laedt: true })).toBe(false);
        expect(brauchtEinzelabruf(90, { ...geladen, fehler: 'Kein Recht' })).toBe(false);
    });
});
