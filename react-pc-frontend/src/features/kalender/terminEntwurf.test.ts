import { describe, expect, it } from 'vitest';
import { anfangsEntwurf, endeFehler, speichernGesperrtGrund, terminAnfrage } from './terminEntwurf';
import type { Termin } from './kalenderTypen';

/** Dummy-Termin (DSGVO: nur Mustermann-Daten). */
const termin = (teil: Partial<Termin> = {}): Termin => ({
    id: 11, titel: 'Montage Treppe', beschreibung: null, datum: '2026-09-30', startZeit: '09:00:00', endeZeit: '11:00:00',
    ganztaegig: false, farbe: '#2563eb', projektId: 4, projektName: 'Treppe', kundeId: null, kundeName: null,
    lieferantId: null, lieferantName: null, anfrageId: null, anfrageBetreff: null, erstellerId: 1, erstellerName: 'Max Mustermann',
    teilnehmer: [{ id: 2, name: 'Erika Musterfrau' }], darfBearbeiten: true, ...teil,
});

describe('Anfangswerte', () => {
    it('neuer Termin: Tag, 08:00–17:00, Violett, eigener Benutzer als Teilnehmer', () => {
        expect(anfangsEntwurf(null, '2026-12-14', 1)).toEqual({
            titel: '', beschreibung: '', datum: '2026-12-14', startZeit: '08:00', endeZeit: '17:00', ganztaegig: false,
            farbe: '#7c3aed', projektId: '', kundeId: '', lieferantId: '', anfrageId: '', teilnehmerIds: [1],
        });
        expect(anfangsEntwurf(null, '2026-12-14', null).teilnehmerIds).toEqual([]);
    });

    it('bestehender Termin behält genau seine Teilnehmer; alte rote Farbe wird Violett', () => {
        const e = anfangsEntwurf(termin({ farbe: '#dc2626' }), '2026-12-14', 1);
        expect(e).toMatchObject({ titel: 'Montage Treppe', datum: '2026-09-30', startZeit: '09:00', endeZeit: '11:00', projektId: '4', teilnehmerIds: [2], farbe: '#7c3aed' });
    });
});

describe('Prüfen und Anfrage bauen', () => {
    const basis = { ...anfangsEntwurf(null, '2026-12-14', 1), titel: '  Aufmaß  ' };

    it('sperrt ohne Titel und bei Ende vor Beginn, mit Grund', () => {
        expect(speichernGesperrtGrund({ ...basis, titel: ' ' })).toBe('Bitte zuerst einen Titel eingeben.');
        const verdreht = { ...basis, startZeit: '10:00', endeZeit: '09:00' };
        expect(endeFehler(verdreht)).toBe('Das Ende liegt vor dem Beginn.');
        expect(speichernGesperrtGrund(verdreht)).toBe('Das Ende liegt vor dem Beginn. Bitte die Uhrzeiten prüfen.');
        expect(endeFehler({ ...verdreht, ganztaegig: true })).toBe('');
        expect(speichernGesperrtGrund(basis)).toBeUndefined();
    });

    it('meldet ungültige Uhrzeiten statt zu senden', () => {
        const ergebnis = terminAnfrage({ ...basis, startZeit: '25:99' });
        expect(ergebnis.ok).toBe(false);
        expect(terminAnfrage({ ...basis, endeZeit: '' }).ok).toBe(false);
    });

    it('baut den Body wie bisher: Sekunden, Zahlen-IDs, volle Teilnehmerliste', () => {
        const ergebnis = terminAnfrage({ ...basis, startZeit: '9:05', endeZeit: '10:15', projektId: '4', teilnehmerIds: [] });
        expect(ergebnis).toEqual({
            ok: true,
            body: {
                titel: 'Aufmaß', beschreibung: null, datum: '2026-12-14', startZeit: '09:05:00', endeZeit: '10:15:00', ganztaegig: false,
                farbe: '#7c3aed', projektId: 4, kundeId: null, lieferantId: null, anfrageId: null, teilnehmerIds: [],
            },
        });
    });

    it('ganztägig ohne Uhrzeiten', () => {
        const ergebnis = terminAnfrage({ ...basis, ganztaegig: true, startZeit: 'egal' });
        expect(ergebnis.ok && ergebnis.body).toMatchObject({ ganztaegig: true, startZeit: null, endeZeit: null });
    });
});
