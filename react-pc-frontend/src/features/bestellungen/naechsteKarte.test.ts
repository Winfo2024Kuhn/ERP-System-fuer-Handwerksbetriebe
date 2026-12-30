import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { merkeNaechsteKarte } from './naechsteKarte';

const seite = (ids: number[]) => {
    document.body.innerHTML = `<button id="reiter">Bestellt</button><div id="inhalt">${ids.map(id => `<div data-kette-id="${id}"><button data-karten-menue="" id="menue-${id}">…</button></div>`).join('')}</div>`;
    return document.getElementById('inhalt');
};
const reiter = () => document.getElementById('reiter');

describe('merkeNaechsteKarte', () => {
    beforeEach(() => vi.useFakeTimers());
    afterEach(() => { vi.useRealTimers(); document.body.innerHTML = ''; });

    it('setzt den Fokus auf die nächste Karte, nach der letzten auf den Ersatz', () => {
        const weiter = merkeNaechsteKarte(seite([1, 2]), '1', reiter);
        document.querySelector('[data-kette-id="1"]')?.remove();
        weiter();
        vi.runAllTimers();
        expect(document.activeElement?.id).toBe('menue-2');

        const letzte = merkeNaechsteKarte(seite([1]), '1', reiter);
        document.querySelector('[data-kette-id="1"]')?.remove();
        letzte();
        vi.runAllTimers();
        expect(document.activeElement?.id).toBe('reiter');
    });

    it('ist die Seite inzwischen weg, bleibt der Fokus der neuen Seite in Ruhe', () => {
        merkeNaechsteKarte(seite([1]), '1', reiter)();
        seite([5]);
        vi.runAllTimers();
        expect(document.activeElement).toBe(document.body);
    });
});
