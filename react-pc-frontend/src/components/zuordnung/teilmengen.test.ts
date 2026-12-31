import { describe, expect, it } from 'vitest';
import { aufteilungSperrgrund, mengeInTausendsteln, restText, tausendstelAlsZahl, teilbarGrund } from './teilmengen';

describe('Teilmengen in Tausendsteln', () => {
    it('liest deutsche Eingaben genau', () => {
        expect(mengeInTausendsteln('2,5')).toBe(2500);
        expect(mengeInTausendsteln('0,001')).toBe(1);
        expect(mengeInTausendsteln(' 12 ')).toBe(12000);
        expect(mengeInTausendsteln('')).toBeNull();
        for (const falsch of ['1.5', '1,2345', '-1', 'abc', '1,', '99999999999999']) expect(mengeInTausendsteln(falsch)).toBeNull();
    });

    it('rechnet ohne Rundungsfehler', () => {
        // 0,1 + 0,2 ist als Kommazahl nicht 0,3
        expect(mengeInTausendsteln('0,1')! + mengeInTausendsteln('0,2')!).toBe(mengeInTausendsteln('0,3'));
        expect(tausendstelAlsZahl(4100)).toBe(4.1);
    });

    it('sagt, was noch offen ist oder zu viel', () => {
        expect(restText(10, 'm', ['6', ''])).toBe('noch 4 m offen');
        expect(restText(10, 'm', ['6', '5,5'])).toBe('1,5 m zu viel');
        expect(restText(0.3, null, ['0,1', '0,2'])).toBe('alles verteilt');
    });

    it('sperrt mit Begründung, bis die Summe genau stimmt', () => {
        const z = (ziel: string, menge: string) => ({ ziel, menge });
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('p:2', '4')])).toBeNull();
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6')])).toBe('Wähl mindestens zwei Ziele.');
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('', '4')])).toBe('Wähl für jede Zeile ein Projekt oder eine Kostenstelle.');
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('p:1', '4')])).toBe('Jedes Projekt und jede Kostenstelle darf nur einmal vorkommen.');
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('p:2', '')])).toBe('Trag für jede Zeile eine Menge über 0 ein, höchstens drei Stellen nach dem Komma.');
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('p:2', '0')])).toBe('Trag für jede Zeile eine Menge über 0 ein, höchstens drei Stellen nach dem Komma.');
        expect(aufteilungSperrgrund(10, 'm', [z('p:1', '6'), z('p:2', '3')])).toBe('Die Teilmengen müssen zusammen 10 m ergeben: noch 1 m offen.');
    });

    it('erklärt, warum eine Position nicht teilbar ist', () => {
        expect(teilbarGrund(null)).toBe('Ohne Menge lässt sich die Position nicht aufteilen.');
        expect(teilbarGrund(0)).toBe('Ohne Menge lässt sich die Position nicht aufteilen.');
        expect(teilbarGrund(1.2345)).toBe('Die Menge hat mehr als drei Stellen nach dem Komma und lässt sich nicht aufteilen.');
        expect(teilbarGrund(12.5)).toBeNull();
    });

    it('rechnet bei einer Gutschrift ohne Minus, wie der Server', () => {
        const z = (ziel: string, menge: string) => ({ ziel, menge });
        expect(teilbarGrund(-12.5)).toBeNull();
        expect(teilbarGrund(-1.2345)).toBe('Die Menge hat mehr als drei Stellen nach dem Komma und lässt sich nicht aufteilen.');
        expect(restText(-10, 'm', ['6', ''])).toBe('noch 4 m offen');
        expect(aufteilungSperrgrund(-10, 'm', [z('p:1', '6'), z('p:2', '3')])).toBe('Die Teilmengen müssen zusammen 10 m ergeben: noch 1 m offen.');
        expect(aufteilungSperrgrund(-10, 'm', [z('p:1', '6'), z('p:2', '4')])).toBeNull();
    });
});
