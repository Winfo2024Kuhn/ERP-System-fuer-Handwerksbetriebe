import { describe, expect, it } from 'vitest';
import { bearbeitenGeaendert } from './lohnBearbeiten';

const pdf = new File(['%PDF'], 'neu.pdf', { type: 'application/pdf' });

describe('bearbeitenGeaendert', () => {
    it('erkennt keinen Unterschied, solange Betrag und PDF gleich sind', () => {
        expect(bearbeitenGeaendert(2879.8, '2.879,80', null)).toBe(false);
        expect(bearbeitenGeaendert(2879.8, '2879,8', null)).toBe(false);
    });

    it('erkennt einen neuen Betrag', () => {
        expect(bearbeitenGeaendert(2879.8, '2.880,00', null)).toBe(true);
        expect(bearbeitenGeaendert(null, '100', null)).toBe(true);
    });

    it('zählt eine neue PDF immer als Änderung', () => {
        expect(bearbeitenGeaendert(2879.8, '2.879,80', pdf)).toBe(true);
    });

    it('wertet einen unlesbaren Betrag als Änderung, damit die Prüfung beim Speichern greift', () => {
        expect(bearbeitenGeaendert(2879.8, '12,345', null)).toBe(true);
        expect(bearbeitenGeaendert(2879.8, '', null)).toBe(true);
    });
});
