import { describe, expect, it } from 'vitest';
import type { Phase } from '../../components/langzeitkrankmeldung/phasen';
import { linkZiel, naechsterSchritt, schritteFuer, vornameAus, vornameNachname } from './ablauf';
import { NACH_TAG_42, krankmeldung } from './testdaten';

const HEUTE = '2026-10-30';
const lohn = krankmeldung().phasen[0];
const krankengeld: Phase = { id: 101, typ: 'KRANKENGELD', label: 'Krankengeld der Krankenkasse', vonDatum: '2026-11-12', bisDatum: null, stundenProTag: null };
const stufe: Phase = { id: 102, typ: 'WIEDEREINGLIEDERUNG', label: 'Wiedereingliederung', vonDatum: '2026-11-20', bisDatum: null, stundenProTag: 4 };
const imKrankengeld = krankmeldung({ aktuellePhaseTyp: 'KRANKENGELD', restTageLohnfortzahlung: -5, phasen: [lohn, krankengeld] });
const inDerStufe = krankmeldung({ aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG', restTageLohnfortzahlung: -9, phasen: [lohn, krankengeld, stufe] });

describe('naechsterSchritt', () => {
    it('Lohnfortzahlung: nichts zu tun, mit Enddatum', () => {
        expect(naechsterSchritt(krankmeldung(), HEUTE)).toEqual({ satz: 'Nichts zu tun. Der Betrieb zahlt noch bis 11.11.2026 Lohn.', knopf: null, dringend: false });
        expect(naechsterSchritt(krankmeldung({ restTageLohnfortzahlung: 8 }), HEUTE)?.satz).toMatch(/^Nichts zu tun/);
    });

    it('letzte 7 Tage: kündigt das Umstellen an', () => {
        for (const rest of [7, 1]) {
            expect(naechsterSchritt(krankmeldung({ restTageLohnfortzahlung: rest }), HEUTE)).toEqual({
                satz: 'Bald umstellen: Der Betrieb zahlt nur noch bis 11.11.2026 Lohn. Ab diesem Tag kannst du hier auf Krankengeld umstellen.', knopf: null, dringend: true,
            });
        }
    });

    it('kündigt nichts an, wenn schon ein Abschnitt folgt', () => {
        expect(naechsterSchritt(krankmeldung({ restTageLohnfortzahlung: 3, phasen: [lohn, krankengeld] }), HEUTE)?.satz).toMatch(/^Nichts zu tun/);
    });

    it('nennt bei verkürzter Lohnfortzahlung das wirkliche Ende', () => {
        const meldung = krankmeldung({ phasen: [{ ...lohn, bisDatum: '2026-11-02' }, { ...stufe, vonDatum: '2026-11-03' }] });
        expect(naechsterSchritt(meldung, HEUTE)?.satz).toBe('Nichts zu tun. Der Betrieb zahlt noch bis 02.11.2026 Lohn.');
    });

    it('Tag 42 und danach: umstellen', () => {
        expect(naechsterSchritt(krankmeldung({ restTageLohnfortzahlung: 0 }), '2026-11-11')).toEqual({
            satz: 'Heute zahlt der Betrieb zum letzten Mal Lohn. Ab morgen zahlt die Krankenkasse.', knopf: 'umstellen', dringend: true,
        });
        expect(naechsterSchritt(krankmeldung(NACH_TAG_42), '2026-11-14')).toEqual({
            satz: 'Der Betrieb hat bis 11.11.2026 Lohn gezahlt. Jetzt zahlt die Krankenkasse.', knopf: 'umstellen', dringend: true,
        });
    });

    it('Krankengeld: warten, bis die Person zurückkommt', () => {
        expect(naechsterSchritt(imKrankengeld, '2026-11-16')).toEqual({ satz: 'Nichts zu tun, bis Max zurückkommt.', knopf: null, dringend: false });
    });

    it('Wiedereingliederung: als Nächstes wieder voll im Einsatz', () => {
        expect(naechsterSchritt(inDerStufe, '2026-11-20')).toEqual({
            satz: 'Max kommt langsam zurück. Sobald Max wieder voll arbeitet, schließ hier ab.', knopf: 'zurueck', dringend: false,
        });
    });

    it('Krankheit beginnt erst noch', () => {
        const meldung = krankmeldung({ aktuellePhaseTyp: null, restTageLohnfortzahlung: 50 });
        expect(naechsterSchritt(meldung, '2026-09-20')?.satz).toBe('Die Krankheit beginnt am 01.10.2026. Bis dahin ist nichts zu tun.');
    });

    it('abgeschlossen oder zurückgenommen: kein nächster Schritt', () => {
        expect(naechsterSchritt(krankmeldung({ status: 'BEENDET' }), HEUTE)).toBeNull();
        expect(naechsterSchritt(krankmeldung({ status: 'ABGEBROCHEN' }), HEUTE)).toBeNull();
    });
});

describe('schritteFuer', () => {
    const zustaende = (...args: Parameters<typeof schritteFuer>) => schritteFuer(...args).map((s) => s.zustand);

    it('zeigt fünf Schritte und den aktuellen', () => {
        expect(schritteFuer(krankmeldung(), HEUTE).map((s) => s.titel)).toEqual(['Krank gemeldet', 'Betrieb zahlt Lohn', 'Krankenkasse zahlt', 'Langsam zurück', 'Wieder da']);
        expect(zustaende(krankmeldung(), HEUTE)).toEqual(['erledigt', 'aktiv', 'offen', 'offen', 'offen']);
        expect(schritteFuer(krankmeldung(), HEUTE)[3].hinweis).toBe('nur falls nötig');
    });

    it('wandert mit dem Stand weiter', () => {
        expect(zustaende(krankmeldung({ aktuellePhaseTyp: null }), '2026-09-20')).toEqual(['aktiv', 'offen', 'offen', 'offen', 'offen']);
        expect(zustaende(krankmeldung(NACH_TAG_42), '2026-11-14')).toEqual(['erledigt', 'erledigt', 'aktiv', 'offen', 'offen']);
        expect(zustaende(imKrankengeld, '2026-11-16')).toEqual(['erledigt', 'erledigt', 'aktiv', 'offen', 'offen']);
        expect(zustaende(inDerStufe, '2026-11-20')).toEqual(['erledigt', 'erledigt', 'erledigt', 'aktiv', 'offen']);
    });

    it('überspringt, was es nicht gab', () => {
        const fertig = krankmeldung({ status: 'BEENDET', ende: '2026-10-20', aktuellePhaseTyp: null });
        expect(zustaende(fertig, HEUTE)).toEqual(['erledigt', 'erledigt', 'uebersprungen', 'uebersprungen', 'erledigt']);
        expect(zustaende(krankmeldung({ aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG', phasen: [lohn, stufe] }), HEUTE)[2]).toBe('uebersprungen');
    });

    it('„Wieder da“ gilt erst nach dem letzten Krankheitstag als erledigt', () => {
        expect(zustaende(krankmeldung({ status: 'BEENDET', ende: HEUTE }), HEUTE)[4]).toBe('aktiv');
    });

    it('zurückgenommen: keine Schritte', () => {
        expect(schritteFuer(krankmeldung({ status: 'ABGEBROCHEN' }), HEUTE)).toEqual([]);
    });
});

describe('Namen', () => {
    it('versteht „Nachname, Vorname“ und „Vorname Nachname“', () => {
        expect(vornameAus('Mustermann, Max')).toBe('Max');
        expect(vornameAus('Max Mustermann')).toBe('Max');
        expect(vornameNachname('Mustermann, Max')).toBe('Max Mustermann');
        expect(vornameNachname('Max Mustermann')).toBe('Max Mustermann');
        expect(vornameNachname('Mustermann, ')).toBe('Mustermann');
    });
});

describe('linkZiel', () => {
    const ziel = (query: string) => linkZiel(new URLSearchParams(query), HEUTE);

    it('liest beide Links aus der Glocke', () => {
        expect(ziel('neu=1&mitarbeiterId=7&beginn=2026-10-02')).toEqual({ art: 'neu', mitarbeiterId: '7', beginn: '2026-10-02' });
        expect(ziel('meldungId=12')).toEqual({ art: 'meldung', id: 12 });
    });

    it('verwirft unsinnige Werte, öffnet das leere Formular aber trotzdem', () => {
        expect(ziel('neu=1&mitarbeiterId=-3&beginn=2026-02-31')).toEqual({ art: 'neu', mitarbeiterId: '', beginn: '' });
        expect(ziel('neu=1&mitarbeiterId=7&beginn=1990-01-01')).toEqual({ art: 'neu', mitarbeiterId: '7', beginn: '' });
        expect(ziel('neu=1&mitarbeiterId=7&beginn=2030-01-01')).toEqual({ art: 'neu', mitarbeiterId: '7', beginn: '' });
        for (const query of ['', 'meldungId=abc', 'meldungId=0', 'meldungId=1.5', 'meldungId=1/../2', 'neu=2']) expect(ziel(query)).toBeNull();
    });
});
