import { describe, expect, it } from 'vitest';
import {
    KEINE_LEISTUNGSZEIT,
    entwurfAus,
    leistungszeitAus,
    leistungszeitFelder,
    leistungszeitText,
    pruefeEntwurf,
    type LeistungEntwurf,
} from './leistungszeit';

const entwurf = (teil: Partial<LeistungEntwurf>): LeistungEntwurf => ({ art: 'tag', von: '', bis: '', ...teil });

describe('leistungszeitText', () => {
    it('schreibt einen Tag und einen Zeitraum immer als TT.MM.JJJJ', () => {
        expect(leistungszeitText({ von: '2026-12-05', bis: null })).toBe('05.12.2026');
        expect(leistungszeitText({ von: '2026-12-01', bis: '2026-12-15' })).toBe('01.12.2026 bis 15.12.2026');
    });

    it('bleibt ohne Eintrag leer', () => {
        expect(leistungszeitText(KEINE_LEISTUNGSZEIT)).toBe('');
    });
});

describe('leistungszeitAus / leistungszeitFelder', () => {
    it('liest die Felder der API und behandelt fehlende wie null', () => {
        expect(leistungszeitAus({})).toEqual({ von: null, bis: null });
        expect(leistungszeitAus({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15' }))
            .toEqual({ von: '2026-12-01', bis: '2026-12-15' });
    });

    it('macht aus gleichem Beginn und Ende einen einzelnen Tag', () => {
        expect(leistungszeitAus({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-01' }))
            .toEqual({ von: '2026-12-01', bis: null });
    });

    it('schickt immer beide Felder, leer als null', () => {
        expect(leistungszeitFelder(KEINE_LEISTUNGSZEIT)).toEqual({ leistungsdatum: null, leistungsdatumBis: null });
        expect(leistungszeitFelder({ von: '2026-12-01', bis: '2026-12-15' }))
            .toEqual({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15' });
    });
});

describe('entwurfAus', () => {
    it('erkennt am Ende, ob es ein Tag oder ein Zeitraum ist', () => {
        expect(entwurfAus(KEINE_LEISTUNGSZEIT)).toEqual({ art: 'tag', von: '', bis: '' });
        expect(entwurfAus({ von: '2026-12-01', bis: null })).toEqual({ art: 'tag', von: '2026-12-01', bis: '' });
        expect(entwurfAus({ von: '2026-12-01', bis: '2026-12-15' })).toEqual({ art: 'zeitraum', von: '2026-12-01', bis: '2026-12-15' });
    });
});

describe('pruefeEntwurf', () => {
    it('nimmt einen Tag, auch in der Zukunft', () => {
        expect(pruefeEntwurf(entwurf({ von: '2099-01-01' }))).toEqual({ wert: { von: '2099-01-01', bis: null }, problem: null });
    });

    it('nimmt einen Zeitraum und macht aus demselben Tag einen einzelnen', () => {
        expect(pruefeEntwurf(entwurf({ art: 'zeitraum', von: '2026-12-01', bis: '2026-12-15' })).wert)
            .toEqual({ von: '2026-12-01', bis: '2026-12-15' });
        expect(pruefeEntwurf(entwurf({ art: 'zeitraum', von: '2026-12-01', bis: '2026-12-01' })).wert)
            .toEqual({ von: '2026-12-01', bis: null });
    });

    it('lässt bei „Ein Tag“ ein altes Ende außer Acht', () => {
        expect(pruefeEntwurf(entwurf({ von: '2026-12-20', bis: '2026-12-15' })).wert).toEqual({ von: '2026-12-20', bis: null });
    });

    it('meldet Ende vor Beginn am Feld „Bis“ und liefert keinen Wert', () => {
        expect(pruefeEntwurf(entwurf({ art: 'zeitraum', von: '2026-12-15', bis: '2026-12-01' }))).toEqual({
            wert: null,
            problem: { feld: 'bis', text: 'Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.', unvollstaendig: false },
        });
    });

    it('meldet den fehlenden Beginn am Feld „Von“', () => {
        expect(pruefeEntwurf(entwurf({ art: 'zeitraum', bis: '2026-12-15' }))).toEqual({
            wert: null,
            problem: { feld: 'von', text: 'Bitte auch den Beginn der Arbeiten eintragen.', unvollstaendig: false },
        });
    });

    it('wartet bei angefangenem Zeitraum auf das Ende, ohne es als Fehler zu melden', () => {
        expect(pruefeEntwurf(entwurf({ art: 'zeitraum', von: '2026-12-01' }))).toEqual({
            wert: null,
            problem: { feld: 'bis', text: 'Bitte auch das Ende der Arbeiten eintragen.', unvollstaendig: true },
        });
    });

    it('ist leer unvollständig: noch nichts eingetragen', () => {
        expect(pruefeEntwurf(entwurf({}))).toEqual({
            wert: null, problem: { feld: 'von', text: 'Bitte ein Datum auswählen.', unvollstaendig: true },
        });
    });
});
