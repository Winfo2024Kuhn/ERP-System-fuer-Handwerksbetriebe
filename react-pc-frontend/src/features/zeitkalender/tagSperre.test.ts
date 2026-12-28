import { describe, expect, it } from 'vitest';
import { kalenderHinweis, tagSperre } from './tagSperre';

const heute = '2026-08-11';
const nurHeute = { heute, nurHeute: true };
const bereit = { istAdmin: false, regel: nurHeute, laedt: false, fehler: false };

describe('tagSperre', () => {
    it('lässt ohne Admin-Recht nur den heutigen Tag des Servers offen', () => {
        expect(tagSperre({ ...bereit, datum: heute })).toBeNull();
        expect(tagSperre({ ...bereit, datum: '2026-08-10' })).toBe('NICHT_HEUTE');
        expect(tagSperre({ ...bereit, datum: '2026-08-12' })).toBe('NICHT_HEUTE');
    });

    it('lässt alle Tage offen, wenn nachträgliches Ändern erlaubt ist', () => {
        expect(tagSperre({ ...bereit, regel: { heute, nurHeute: false }, datum: '2026-08-01' })).toBeNull();
    });

    it('sperrt Admins nie, auch nicht ohne geladene Regel', () => {
        expect(tagSperre({ istAdmin: true, regel: null, laedt: true, fehler: true, datum: '2026-08-01' })).toBeNull();
    });

    it('sperrt, solange die Regel lädt oder fehlt', () => {
        expect(tagSperre({ ...bereit, regel: null, laedt: true, datum: heute })).toBe('REGEL_LAEDT');
        expect(tagSperre({ ...bereit, regel: null, datum: heute })).toBe('REGEL_LAEDT');
        expect(tagSperre({ ...bereit, laedt: true, datum: heute })).toBe('REGEL_LAEDT');
        expect(tagSperre({ ...bereit, laedt: true, datum: '2026-08-10' })).toBe('NICHT_HEUTE');
    });

    it('sperrt bei einem Ladefehler, auch wenn noch ein alter Stand da ist', () => {
        expect(tagSperre({ ...bereit, regel: null, fehler: true, datum: heute })).toBe('REGEL_FEHLER');
        expect(tagSperre({ ...bereit, fehler: true, datum: heute })).toBe('REGEL_FEHLER');
    });
});

describe('kalenderHinweis', () => {
    it('sagt oben im Kalender, was der Benutzer ändern darf', () => {
        expect(kalenderHinweis({ ...bereit, istAdmin: true })).toBe('Doppelklick auf einen Tag, um Zeiten zu bearbeiten');
        expect(kalenderHinweis({ ...bereit, regel: { heute, nurHeute: false } })).toBe('Doppelklick auf einen Tag, um Zeiten zu bearbeiten');
        expect(kalenderHinweis(bereit)).toBe('Doppelklick auf einen Tag öffnet seine Zeiten. Ändern kannst du nur Zeiten von heute.');
        expect(kalenderHinweis({ ...bereit, laedt: true })).toMatch(/nur Zeiten von heute/);
        expect(kalenderHinweis({ ...bereit, regel: null, laedt: true })).toBe('Doppelklick auf einen Tag öffnet seine Zeiten.');
        expect(kalenderHinweis({ ...bereit, regel: null, fehler: true })).toMatch(/konnte nicht geprüft werden.*„Neu laden“/);
    });
});
