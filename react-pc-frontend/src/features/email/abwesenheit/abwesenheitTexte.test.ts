import { describe, expect, it } from 'vitest';
import { dauerText, statusSatz, tageAnzahl, zeitraumText } from './abwesenheitTexte';

const eintrag = (status: 'AUS' | 'GEPLANT' | 'AKTIV' | 'ABGELAUFEN') => ({ von: '2026-12-23', bis: '2027-01-10', status });

describe('statusSatz', () => {
    it.each([
        ['GEPLANT', 'Antwortet automatisch vom 23.12.2026 bis 10.01.2027'],
        ['AKTIV', 'Antwortet gerade automatisch, bis 10.01.2027'],
        ['AUS', 'Ausgeschaltet: 23.12.2026 bis 10.01.2027'],
        ['ABGELAUFEN', 'Vorbei: 23.12.2026 bis 10.01.2027'],
    ] as const)('%s', (status, satz) => expect(statusSatz(eintrag(status))).toBe(satz));

    it('nennt einen einzelnen Tag nur einmal', () => {
        expect(statusSatz({ von: '2026-12-24', bis: '2026-12-24', status: 'GEPLANT' })).toBe('Antwortet automatisch am 24.12.2026');
        expect(zeitraumText('2026-12-24', '2026-12-24')).toBe('24.12.2026');
    });

    it('nimmt den Status vom Server: Am letzten Tag läuft die Antwort noch (früher „Abgelaufen“ durch UTC)', () => {
        expect(statusSatz({ von: '2020-01-01', bis: '2020-01-02', status: 'AKTIV' })).toBe('Antwortet gerade automatisch, bis 02.01.2020');
    });
});

describe('dauerText', () => {
    it('zählt den letzten Tag mit und nennt den ersten Tag danach', () => {
        expect(dauerText('2026-12-23', '2027-01-10', { art: 'du' })).toBe('19 Tage, ab 11.01.2027 bist du wieder da');
        expect(dauerText('2026-12-31', '2026-12-31', { art: 'person', name: 'Max Mustermann' })).toBe('1 Tag, ab 01.01.2027 ist Max Mustermann wieder da');
        expect(dauerText('2026-12-23', '2027-01-06', { art: 'betrieb' })).toBe('15 Tage, ab 07.01.2027 seid ihr wieder da');
    });

    it('verzählt sich nicht über die Zeitumstellung und schweigt bei verdrehten Daten', () => {
        expect(tageAnzahl('2027-03-27', '2027-03-29')).toBe(3);
        expect(dauerText('2027-01-10', '2027-01-01', { art: 'du' })).toBeNull();
        expect(dauerText('', '2027-01-01', { art: 'du' })).toBeNull();
    });
});
