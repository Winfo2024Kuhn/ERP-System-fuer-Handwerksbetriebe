import { describe, expect, it } from 'vitest';
import { leereArbeitszeit, zeitEntwurf } from '../zeitkonto/arbeitszeitInput';
import type { Arbeitszeit, ZeitkontoStatus, ZeitkontoVersion } from '../../types/zeitkonto';
import { arbeitszeitenGleich, baueWechselRequest, beschreibeArbeitszeit, tagAnzeige } from './zeitkontoRegeln';

const VOLLZEIT: Arbeitszeit = { ...leereArbeitszeit(), montagStunden: 8, dienstagStunden: 8, buchungStartZeit: '06:00:00', buchungEndeZeit: '18:00:00' };
const MODELLE = [{ id: 3, version: 2, bezeichnung: 'Vollzeit', arbeitszeit: VOLLZEIT }];
const version = (vorlageId: number | null, arbeitszeit: Arbeitszeit): ZeitkontoVersion =>
    ({ id: 11, version: 4, mitarbeiterId: 1, gueltigVon: '2026-01-01', gueltigBis: null, vorlageId, arbeitszeit });
const STATUS: ZeitkontoStatus = {
    mitarbeiterId: 1, mitarbeiterVersion: 7, mitarbeiterName: 'Max Mustermann', fuehrtZeitkonto: true, eingerichtet: true,
    hinweis: null, aktuell: null, letzteVersion: version(3, VOLLZEIT), historie: [],
};

describe('arbeitszeitenGleich', () => {
    it('vergleicht Stunden und späteste Buchung, nicht den Beginn und keine Sekunden', () => {
        expect(arbeitszeitenGleich(VOLLZEIT, { ...VOLLZEIT, buchungStartZeit: null, buchungEndeZeit: '18:00' })).toBe(true);
        expect(arbeitszeitenGleich(VOLLZEIT, { ...VOLLZEIT, montagStunden: 6 })).toBe(false);
        expect(arbeitszeitenGleich(VOLLZEIT, { ...VOLLZEIT, buchungEndeZeit: null })).toBe(false);
    });
});

describe('beschreibeArbeitszeit', () => {
    it('nennt Vorlage, Abweichung oder eigene Arbeitszeit', () => {
        expect(beschreibeArbeitszeit(null, MODELLE)).toBe('eigene Arbeitszeit');
        expect(beschreibeArbeitszeit(version(null, VOLLZEIT), MODELLE)).toBe('eigene Arbeitszeit');
        expect(beschreibeArbeitszeit(version(3, VOLLZEIT), MODELLE)).toBe('Vorlage „Vollzeit“');
        expect(beschreibeArbeitszeit(version(3, { ...VOLLZEIT, montagStunden: 4 }), MODELLE)).toBe('weicht von „Vollzeit“ ab');
        expect(beschreibeArbeitszeit(version(99, VOLLZEIT), MODELLE)).toBe('Arbeitszeit-Vorlage');
    });
});

describe('tagAnzeige', () => {
    it('zeigt den Tag deutsch an', () => {
        expect(tagAnzeige('2026-09-09')).toBe('9.9.2026');
    });
});

describe('baueWechselRequest', () => {
    const basis = { status: STATUS, modelle: MODELLE, stichtag: '2026-09-09', vorlageId: '3', abweichung: false, arbeitszeit: zeitEntwurf(VOLLZEIT) };

    it('verlangt Stichtag und Vorlage', () => {
        expect(() => baueWechselRequest({ ...basis, stichtag: '' })).toThrow('Bitte ein Gültig-ab-Datum wählen.');
        expect(() => baueWechselRequest({ ...basis, vorlageId: '' })).toThrow('Bitte eine Arbeitszeit-Vorlage wählen oder eigene Zeiten festlegen.');
    });

    it('übernimmt bei einer Vorlage ohne Abweichung keine eigenen Zeiten', () => {
        expect(baueWechselRequest(basis)).toEqual({
            gueltigVon: '2026-09-09', expectedMitarbeiterVersion: 7, expectedLetzteVersionId: 11, expectedLetzteVersion: 4,
            vorlageId: 3, expectedVorlageVersion: 2, arbeitszeit: null,
        });
    });

    it('schickt bei Abweichung die Vorlage und die geprüften eigenen Zeiten', () => {
        const request = baueWechselRequest({ ...basis, abweichung: true, arbeitszeit: { ...zeitEntwurf(VOLLZEIT), montagStunden: '6' } });
        expect(request.vorlageId).toBe(3);
        expect(request.arbeitszeit?.montagStunden).toBe(6);
    });

    it('schickt bei eigener Arbeitszeit keine Vorlage', () => {
        const request = baueWechselRequest({ ...basis, vorlageId: 'individuell', status: { ...STATUS, letzteVersion: null } });
        expect(request).toMatchObject({ vorlageId: null, expectedVorlageVersion: null, expectedLetzteVersionId: null, expectedLetzteVersion: null });
        expect(request.arbeitszeit?.montagStunden).toBe(8);
    });

    it('lehnt unvollständige eigene Stunden ab', () => {
        expect(() => baueWechselRequest({ ...basis, vorlageId: 'individuell', arbeitszeit: { ...zeitEntwurf(VOLLZEIT), montagStunden: '8,' } })).toThrow();
    });
});
