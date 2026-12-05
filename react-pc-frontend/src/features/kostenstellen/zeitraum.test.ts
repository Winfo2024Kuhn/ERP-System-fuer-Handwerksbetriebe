import { describe, expect, it } from 'vitest';
import { durchschnittJeMonat, jahrListe, monatsName, zeitraumText } from './zeitraum';

describe('zeitraum', () => {
    it('nennt Monate beim Namen', () => {
        expect(monatsName(3)).toBe('März');
        expect(monatsName(12)).toBe('Dezember');
        expect(monatsName(13)).toBe('');
    });

    it('bietet das nächste Jahr und sechs Jahre zurück an, das gewählte immer mit', () => {
        expect(jahrListe(2026, 2026)).toEqual([2027, 2026, 2025, 2024, 2023, 2022, 2021, 2020]);
        expect(jahrListe(2026, 2015)).toEqual([2027, 2026, 2025, 2024, 2023, 2022, 2021, 2020, 2015]);
        expect(jahrListe(2026, null)).toHaveLength(8);
    });

    it('beschreibt den Zeitraum in Worten', () => {
        expect(zeitraumText(2026, null)).toBe('2026');
        expect(zeitraumText(2026, 3)).toBe('März 2026');
        expect(zeitraumText(null, null)).toBe('allen Jahren');
    });
});

describe('durchschnittJeMonat', () => {
    const heute = new Date(2026, 3, 15); // 15. April 2026

    it('teilt ein abgeschlossenes Jahr durch zwölf', () => {
        expect(durchschnittJeMonat(1200, 2025, heute)).toBe(100);
    });

    it('teilt das laufende Jahr durch die Monate bis heute (der laufende zählt mit)', () => {
        expect(durchschnittJeMonat(1200, 2026, heute)).toBe(300);
        expect(durchschnittJeMonat(100, 2026, new Date(2026, 0, 1))).toBe(100);
        expect(durchschnittJeMonat(1200, 2026, new Date(2026, 11, 31))).toBe(100);
    });

    it('rundet auf Cent', () => {
        expect(durchschnittJeMonat(100, 2025, heute)).toBe(8.33);
    });

    it('liefert für ein künftiges Jahr nichts', () => {
        expect(durchschnittJeMonat(1200, 2027, heute)).toBeNull();
    });
});
