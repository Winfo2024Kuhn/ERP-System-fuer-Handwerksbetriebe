import { describe, expect, it } from 'vitest';
import type { KalenderTag } from './kalenderTypen';
import { menuePosition } from './menuePosition';
import { saldoText, stundenText } from './stundenText';
import { arbeitstageImZeitraum, liegtImZeitraum, zeitraumAus } from './tageAuswahl';

const tag = (datum: string, sollStunden = 8, istFeiertag = false): KalenderTag => ({
    datum, wochentag: 1, istFeiertag, feiertagName: null, sollStunden, istStunden: 0, buchungen: [],
});

describe('Tage markieren', () => {
    it('ordnet einen rückwärts gezogenen Zeitraum', () => {
        expect(zeitraumAus('2026-08-14', '2026-08-10')).toEqual({ von: '2026-08-10', bis: '2026-08-14' });
        expect(zeitraumAus('2026-08-14', null)).toBeNull();
    });

    it('zählt beide Ränder mit', () => {
        const zeitraum = { von: '2026-08-10', bis: '2026-08-14' };
        expect(liegtImZeitraum('2026-08-10', zeitraum)).toBe(true);
        expect(liegtImZeitraum('2026-08-14', zeitraum)).toBe(true);
        expect(liegtImZeitraum('2026-08-15', zeitraum)).toBe(false);
        expect(liegtImZeitraum('2026-08-10', null)).toBe(false);
    });

    it('nimmt nur Tage mit Soll-Stunden und keine Feiertage', () => {
        const tage = [tag('2026-08-13'), tag('2026-08-14', 8, true), tag('2026-08-15', 6), tag('2026-08-16', 0), tag('2026-08-17')];
        expect(arbeitstageImZeitraum(tage, { von: '2026-08-13', bis: '2026-08-16' })).toEqual(['2026-08-13', '2026-08-15']);
    });
});

describe('Rechtsklick-Menü im Fenster halten', () => {
    it('klappt am rechten und unteren Rand um', () => {
        expect(menuePosition(100, 100, 1440, 900, true)).toEqual({ x: 100, y: 100 });
        expect(menuePosition(1400, 850, 1440, 900, true)).toEqual({ x: 1120, y: 530 });
    });

    it('rückt das kurze Menü ohne Admin-Einträge nicht unnötig weit weg', () => {
        expect(menuePosition(100, 700, 1440, 900, false)).toEqual({ x: 100, y: 700 });
        expect(menuePosition(100, 850, 1440, 900, false)).toEqual({ x: 100, y: 720 });
    });
});

describe('Stunden als Text', () => {
    it('zeigt immer eine Nachkommastelle und beim Saldo das Vorzeichen', () => {
        expect(stundenText(1168)).toBe('1.168,0h');
        expect(saldoText(8)).toBe('+8,0h');
        expect(saldoText(-2.5)).toBe('-2,5h');
    });
});
