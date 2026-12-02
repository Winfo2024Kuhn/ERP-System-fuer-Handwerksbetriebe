import { describe, expect, it } from 'vitest';
import { BERICHT_DEFINITIONEN } from './berichtDefinitionen';

const [STEUERBERATER, MITARBEITER_BERICHT] = BERICHT_DEFINITIONEN;
const werte = MITARBEITER_BERICHT.standardwerte(new Date(2026, 11, 1));

describe('ersatzDateiname', () => {
    it('endet beim ganzen Jahr mit dem Vormonat', () => {
        expect(MITARBEITER_BERICHT.ersatzDateiname({ ...werte, zeitraumArt: 'jahr', jahr: 2026 }, '2026-12-02'))
            .toBe('Zeitbericht_2026-01-01_bis_2026-11-30.pdf');
        expect(MITARBEITER_BERICHT.ersatzDateiname({ ...werte, zeitraumArt: 'jahr', jahr: 2026 }, '2026-11-05'))
            .toBe('Zeitbericht_2026-01-01_bis_2026-10-31.pdf');
    });
    it('endet beim freien Zeitraum spätestens gestern, wie der Server', () => {
        expect(MITARBEITER_BERICHT.ersatzDateiname({ ...werte, zeitraumArt: 'bereich', von: '2026-11-01', bis: '2026-12-31' }, '2026-12-02'))
            .toBe('Zeitbericht_2026-11-01_bis_2026-12-01.pdf');
    });
    it('lässt ein Ende in der Vergangenheit stehen', () => {
        expect(MITARBEITER_BERICHT.ersatzDateiname(werte, '2026-12-01')).toBe('Zeitbericht_2026-11-01_bis_2026-11-30.pdf');
    });
    it('bleibt beim Steuerberater beim Monat', () => {
        expect(STEUERBERATER.ersatzDateiname(werte, '2026-12-01')).toBe('Stundenaufstellung_2026-11.pdf');
    });
});

describe('pdfUrl', () => {
    it('schickt beim ganzen Jahr das Ende des Vormonats', () => {
        const url = new URL(MITARBEITER_BERICHT.pdfUrl!({ ...werte, zeitraumArt: 'jahr', jahr: 2026 }, [1], '2026-12-02'), 'http://x');
        expect(url.searchParams.get('von')).toBe('2026-01-01');
        expect(url.searchParams.get('bis')).toBe('2026-11-30');
    });
    it('schickt beim freien Zeitraum das gewählte Ende (der Server kappt auf gestern)', () => {
        const url = new URL(MITARBEITER_BERICHT.pdfUrl!({ ...werte, zeitraumArt: 'bereich', von: '2026-11-01', bis: '2026-12-31' }, [1], '2026-12-02'), 'http://x');
        expect(url.searchParams.get('bis')).toBe('2026-12-31');
    });
});
