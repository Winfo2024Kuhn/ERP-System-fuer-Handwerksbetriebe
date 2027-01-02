import { describe, it, expect, afterEach, vi } from 'vitest';
import { MONATSNAMEN, aktuellesJahr, formatDatum, formatDatumUhrzeit, formatUhrzeit, heuteIso, isoDatum, monatsName, parseDeutschesDatum, plusTage, tageBis } from './datum';

describe('Datumsumwandlung', () => {
    afterEach(() => { vi.useRealTimers(); });

    it('formatiert ein Datum in lokaler Zeit, nicht nach UTC', () => {
        // 1. Januar 00:30 Ortszeit: toISOString() haette in Deutschland
        // den 31.12. des Vorjahres geliefert.
        expect(isoDatum(new Date(2026, 0, 1, 0, 30))).toBe('2026-01-01');
        expect(isoDatum(new Date(2026, 8, 9, 23, 45))).toBe('2026-09-09');
    });

    it('liefert bei jedem Aufruf das aktuelle Datum statt eines eingefrorenen Werts', () => {
        vi.useFakeTimers();
        vi.setSystemTime(new Date(2026, 8, 9, 12, 0));
        expect(heuteIso()).toBe('2026-09-09');
        vi.setSystemTime(new Date(2026, 8, 10, 0, 5));
        expect(heuteIso()).toBe('2026-09-10');
    });

    it('nennt das laufende Jahr in lokaler Zeit, auch in der Silvesternacht', () => {
        vi.useFakeTimers();
        vi.setSystemTime(new Date(2026, 11, 31, 23, 59));
        expect(aktuellesJahr()).toBe(2026);
        vi.setSystemTime(new Date(2027, 0, 1, 0, 1));
        expect(aktuellesJahr()).toBe(2027);
    });
});

describe('Deutsche Datumseingabe', () => {
    it('akzeptiert die üblichen Schreibweisen', () => {
        expect(parseDeutschesDatum('9.9.1967')).toBe('1967-09-09');
        expect(parseDeutschesDatum('09.09.1967')).toBe('1967-09-09');
        expect(parseDeutschesDatum(' 09091967 ')).toBe('1967-09-09');
        expect(parseDeutschesDatum('1.12.2026')).toBe('2026-12-01');
    });
    it('lehnt unvollständige, erfundene und zweistellige Jahre ab', () => {
        expect(parseDeutschesDatum('31.02.2026')).toBeNull();
        expect(parseDeutschesDatum('9.9.67')).toBeNull();
        expect(parseDeutschesDatum('9.1967')).toBeNull();
        expect(parseDeutschesDatum('')).toBeNull();
    });
});

describe('formatDatum', () => {
    it('zeigt Datum und Zeitpunkt deutsch, leer bei fehlendem oder kaputtem Wert', () => {
        expect(formatDatum('2026-03-02')).toBe('02.03.2026');
        expect(formatDatum('2026-03-02T10:00:00')).toBe('02.03.2026');
        expect(formatDatum(null)).toBe('');
        expect(formatDatum(undefined)).toBe('');
        expect(formatDatum('gestern')).toBe('');
    });
});

describe('formatDatumUhrzeit', () => {
    it('zeigt einen Zeitpunkt mit Uhrzeit, ohne Zeit nur das Datum, leer bei kaputtem Wert', () => {
        expect(formatDatumUhrzeit('2026-12-01T10:15:42')).toBe('01.12.2026, 10:15 Uhr');
        expect(formatDatumUhrzeit('2026-12-01')).toBe('01.12.2026');
        expect(formatDatumUhrzeit(null)).toBe('');
    });
});

describe('formatUhrzeit', () => {
    it('zeigt einen Zeitpunkt mit Zeitzone in Ortszeit, leer bei fehlendem oder kaputtem Wert', () => {
        expect(formatUhrzeit(new Date(2026, 11, 28, 9, 5).toISOString())).toBe('09:05');
        expect(formatUhrzeit(null)).toBe('');
        expect(formatUhrzeit('gleich')).toBe('');
    });
});

describe('monatsName', () => {
    it('liefert den deutschen Monatsnamen zu 1–12', () => {
        expect(MONATSNAMEN).toHaveLength(12);
        expect(monatsName(3)).toBe('März');
        expect(monatsName(12)).toBe('Dezember');
        expect(monatsName(13)).toBe('Monat 13');
    });
});

describe('plusTage', () => {
    it('zählt Tage zum Datum', () => {
        expect(plusTage('2026-09-02', 30)).toBe('2026-10-02');
        expect(plusTage('2026-12-20', 14)).toBe('2027-01-03');
        expect(plusTage('2026-09-02', 0)).toBe('2026-09-02');
    });

    it('rechnet mit negativen Tagen zurück, auch über Monats- und Jahreswechsel', () => {
        expect(plusTage('2026-10-15', -1)).toBe('2026-10-14');
        expect(plusTage('2028-03-01', -1)).toBe('2028-02-29');
        expect(plusTage('2027-01-01', -1)).toBe('2026-12-31');
    });

    it('liefert null ohne gültiges Datum', () => {
        expect(plusTage('', 30)).toBeNull();
        expect(plusTage('2026-02-31', 30)).toBeNull();
    });

    it('rechnet über die Zeitumstellung ohne Versatz', () => {
        expect(plusTage('2026-10-20', 14)).toBe('2026-11-03');
        expect(plusTage('2026-03-20', 14)).toBe('2026-04-03');
    });
});

describe('tageBis', () => {
    afterEach(() => { vi.useRealTimers(); });

    it('zählt Kalendertage, auch über die Zeitumstellung', () => {
        vi.useFakeTimers({ now: new Date(2027, 2, 26, 23, 30) });
        expect(tageBis('2027-03-26')).toBe(0);
        expect(tageBis('2027-03-29')).toBe(3);
        expect(tageBis('2027-03-25')).toBe(-1);
        expect(tageBis(null)).toBeNull();
    });
});
