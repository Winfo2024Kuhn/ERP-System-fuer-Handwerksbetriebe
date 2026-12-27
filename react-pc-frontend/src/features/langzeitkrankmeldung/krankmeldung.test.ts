import { describe, expect, it } from 'vitest';
import {
    ersterArbeitstagVorgabe, fehlerErsterArbeitstag, hinweisOhneKrankengeld, kannUmstellen, letzterKrankheitstag, lohnfortzahlungsText, spaetesterArbeitstag,
} from './krankmeldung';
import { NACH_TAG_42, krankmeldung } from './testdaten';

const krankengeldAb12 = {
    id: 101, typ: 'KRANKENGELD' as const, label: 'Krankengeld der Krankenkasse', vonDatum: '2026-11-12', bisDatum: null, stundenProTag: null,
};

describe('kannUmstellen', () => {
    it('Tag 41: noch nicht', () => {
        expect(kannUmstellen(krankmeldung({ restTageLohnfortzahlung: 1 }))).toBe(false);
    });

    it('Tag 42: am letzten Tag der Lohnfortzahlung schon möglich', () => {
        expect(kannUmstellen(krankmeldung({ restTageLohnfortzahlung: 0 }))).toBe(true);
    });

    it('Tag 43 und später: solange der Server die Umstellung als fällig meldet', () => {
        expect(kannUmstellen(krankmeldung({ ...NACH_TAG_42, restTageLohnfortzahlung: -1 }))).toBe(true);
        expect(kannUmstellen(krankmeldung(NACH_TAG_42))).toBe(true);
    });

    it('nicht mehr, wenn an Tag 42 schon umgestellt wurde', () => {
        const meldung = krankmeldung({ restTageLohnfortzahlung: 0 });
        expect(kannUmstellen({ ...meldung, phasen: [...meldung.phasen, krankengeldAb12] })).toBe(false);
    });

    it('nicht bei laufendem Krankengeld und nicht bei abgeschlossenen Krankmeldungen', () => {
        expect(kannUmstellen(krankmeldung({ aktuellePhaseTyp: 'KRANKENGELD', restTageLohnfortzahlung: -3 }))).toBe(false);
        expect(kannUmstellen(krankmeldung({ status: 'BEENDET', restTageLohnfortzahlung: 0 }))).toBe(false);
    });
});

describe('lohnfortzahlungsText', () => {
    it('zählt die Tage herunter, mit richtiger Einzahl', () => {
        expect(lohnfortzahlungsText(krankmeldung())).toBe('Noch 12 Tage Lohnfortzahlung');
        expect(lohnfortzahlungsText(krankmeldung({ restTageLohnfortzahlung: 1 }))).toBe('Noch 1 Tag Lohnfortzahlung');
    });

    it('sagt am letzten Tag „endet heute“ und danach das Datum', () => {
        expect(lohnfortzahlungsText(krankmeldung({ restTageLohnfortzahlung: 0 }))).toBe('Lohnfortzahlung endet heute');
        expect(lohnfortzahlungsText(krankmeldung(NACH_TAG_42))).toBe('Lohnfortzahlung endete am 11.11.2026');
    });

    it('nennt nach früherer Umstellung das wirkliche Ende, nicht den Stichtag', () => {
        const [lohn] = krankmeldung().phasen;
        expect(lohnfortzahlungsText(krankmeldung({
            aktuellePhaseTyp: 'KRANKENGELD', restTageLohnfortzahlung: -3,
            phasen: [{ ...lohn, bisDatum: '2026-10-31' }, { ...krankengeldAb12, vonDatum: '2026-11-01' }],
        }))).toBe('Lohnfortzahlung endete am 31.10.2026');
    });

    it('verspricht keine Resttage, wenn schon ein anderer Abschnitt läuft', () => {
        expect(lohnfortzahlungsText(krankmeldung({ aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG' }))).toBeNull();
        expect(lohnfortzahlungsText(krankmeldung({ aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG', restTageLohnfortzahlung: 0 }))).toBeNull();
        expect(lohnfortzahlungsText(krankmeldung({ restTageLohnfortzahlung: null }))).toBeNull();
    });

    it('steht nur bei laufenden Krankmeldungen', () => {
        expect(lohnfortzahlungsText(krankmeldung({ status: 'BEENDET' }))).toBeNull();
    });
});

describe('erster Arbeitstag', () => {
    const HEUTE = '2026-10-15';

    it('der letzte Krankheitstag ist der Tag davor', () => {
        expect(letzterKrankheitstag('2026-10-15')).toBe('2026-10-14');
        expect(letzterKrankheitstag('')).toBeNull();
    });

    it('schlägt heute vor, frühestens aber den Tag nach dem Krankheitsbeginn', () => {
        expect(ersterArbeitstagVorgabe('2026-10-01', '2026-10-15')).toBe('2026-10-15');
        expect(ersterArbeitstagVorgabe('2026-10-15', '2026-10-15')).toBe('2026-10-16');
    });

    it('verlangt ein Datum nach dem Krankheitsbeginn', () => {
        expect(fehlerErsterArbeitstag('', '2026-10-01', HEUTE)).toBe('Bitte wähl den ersten Arbeitstag.');
        expect(fehlerErsterArbeitstag('2026-10-01', '2026-10-01', HEUTE)).toBe('Der erste Arbeitstag muss nach dem 01.10.2026 liegen, dem Beginn der Krankheit.');
        expect(fehlerErsterArbeitstag('2026-10-02', '2026-10-01', HEUTE)).toBeNull();
    });

    it('erlaubt höchstens ein Jahr ab heute, wie der Server', () => {
        expect(spaetesterArbeitstag(HEUTE)).toBe('2027-10-15');
        expect(spaetesterArbeitstag('2028-02-29')).toBe('2029-02-28');
        expect(fehlerErsterArbeitstag('2027-10-15', '2026-10-01', HEUTE)).toBeNull();
        expect(fehlerErsterArbeitstag('2027-10-16', '2026-10-01', HEUTE)).toBe('Der erste Arbeitstag darf höchstens ein Jahr in der Zukunft liegen, spätestens am 15.10.2027.');
    });
});

describe('hinweisOhneKrankengeld', () => {
    it('sagt „stell zuerst um“, wenn das schon geht', () => {
        expect(hinweisOhneKrankengeld(krankmeldung(NACH_TAG_42), '2026-11-13'))
            .toBe('Die Tage nach dem 11.11.2026 sind noch nicht auf Krankengeld umgestellt. Stell zuerst um, sonst stehen sie beim Steuerbüro als normale Krankheit.');
    });

    it('Tag 40, Arbeitstag Tag 50: sagt, ab wann umgestellt werden kann', () => {
        expect(hinweisOhneKrankengeld(krankmeldung({ restTageLohnfortzahlung: 2 }), '2026-11-18'))
            .toBe('Die Lohnfortzahlung endet am 11.11.2026. Danach zahlt die Krankenkasse. Stell ab diesem Tag zuerst auf Krankengeld um und schließ erst dann ab, sonst stehen die Tage danach beim Steuerbüro als normale Krankheit.');
    });

    it('schweigt, wenn der letzte Krankheitstag noch in die Lohnfortzahlung fällt', () => {
        expect(hinweisOhneKrankengeld(krankmeldung(NACH_TAG_42), '2026-11-11')).toBeNull();
        expect(hinweisOhneKrankengeld(krankmeldung(NACH_TAG_42), null)).toBeNull();
    });

    it('schweigt, wenn schon ein Abschnitt auf die Lohnfortzahlung folgt, auch ein geplanter', () => {
        const meldung = krankmeldung({ restTageLohnfortzahlung: 2 });
        expect(hinweisOhneKrankengeld({ ...meldung, phasen: [krankengeldAb12, ...meldung.phasen] }, '2026-11-18')).toBeNull();
    });
});
