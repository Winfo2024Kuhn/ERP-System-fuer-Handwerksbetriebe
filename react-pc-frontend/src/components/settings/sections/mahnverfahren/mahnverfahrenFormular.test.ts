import { describe, expect, it } from 'vitest';
import { beispielAblauf, formularAus, mahnverfahrenAus, mahnverfahrenStand, tageGueltig, type MahnFormular } from './mahnverfahrenFormular';

const GESPEICHERT = { aktiv: true, tageBisZahlungserinnerung: 3, fristZahlungserinnerung: 7, fristErsteMahnung: 7, fristZweiteMahnung: 7 };
const formular = (teil: Partial<MahnFormular> = {}): MahnFormular => ({ ...formularAus(GESPEICHERT), ...teil });

describe('mahnverfahrenAus', () => {
    it('macht aus den Eingaben wieder Zahlen', () => {
        expect(mahnverfahrenAus(formular())).toEqual(GESPEICHERT);
        expect(mahnverfahrenAus(formular({ fristErsteMahnung: ' 365 ' }))).toEqual({ ...GESPEICHERT, fristErsteMahnung: 365 });
    });

    it.each(['', ' ', '0', '366', '-3', '8,5', '3.0', '1e2', 'sieben'])('lehnt „%s“ bei jedem Schritt ab, auch ausgeschaltet', (eingabe) => {
        expect(tageGueltig(eingabe)).toBe(false);
        for (const feld of ['tageBisZahlungserinnerung', 'fristZahlungserinnerung', 'fristErsteMahnung', 'fristZweiteMahnung'] as const) {
            expect(mahnverfahrenAus(formular({ aktiv: false, [feld]: eingabe }))).toBeNull();
        }
    });
});

describe('beispielAblauf', () => {
    it('rechnet vom 1. März aus, die nächste Stufe kommt am Tag nach der Frist', () => {
        expect(beispielAblauf(formular(), 2027)).toEqual({
            start: '1.3.',
            zahlungserinnerung: { am: '4.3.', zahlbarBis: '11.3.' },
            ersteMahnung: { am: '12.3.', zahlbarBis: '19.3.' },
            zweiteMahnung: { am: '20.3.', zahlbarBis: '27.3.' },
        });
    });

    it('zeigt ab einer falschen Zahl kein Datum mehr', () => {
        expect(beispielAblauf(formular({ fristZahlungserinnerung: '0' }), 2027)).toMatchObject({
            zahlungserinnerung: { am: '4.3.', zahlbarBis: null },
            ersteMahnung: { am: null, zahlbarBis: null },
            zweiteMahnung: { am: null, zahlbarBis: null },
        });
        expect(beispielAblauf(formular({ tageBisZahlungserinnerung: '' }), 2027).zahlungserinnerung).toEqual({ am: null, zahlbarBis: null });
    });

    it('nennt das Jahr, sobald es wechselt', () => {
        expect(beispielAblauf(formular({ fristErsteMahnung: '365' }), 2027)).toMatchObject({
            ersteMahnung: { am: '12.3.', zahlbarBis: '11.3.2028' }, zweiteMahnung: { am: '12.3.2028', zahlbarBis: '19.3.2028' },
        });
    });
});

it('mahnverfahrenStand nennt an oder aus, ohne geladenen Wert nichts', () => {
    expect(mahnverfahrenStand(null)).toBeUndefined();
    expect(mahnverfahrenStand(formular())).toBe('eingeschaltet');
    expect(mahnverfahrenStand(formular({ aktiv: false }))).toBe('ausgeschaltet');
});
