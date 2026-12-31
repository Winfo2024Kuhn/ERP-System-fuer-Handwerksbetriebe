import { describe, expect, it } from 'vitest';
import { bildTyp, istBeleg, zeilenSchluessel } from './eingangsrechnung';
import type { Eingangsrechnung } from './eingangsrechnung';

const zeile = (extra: Partial<Eingangsrechnung>): Eingangsrechnung => ({ id: 5, prozent: 100, berechneterBetrag: 10, ...extra });

describe('eingangsrechnung am Projekt', () => {
    it('hält Beleg und Dokument mit gleicher Anteil-Nummer auseinander', () => {
        expect(zeilenSchluessel(zeile({ dokumentId: 9 }))).not.toBe(zeilenSchluessel(zeile({ belegId: 9 })));
    });

    it('erkennt den Beleg nur, wenn kein Lieferanten-Dokument da ist', () => {
        expect(istBeleg(zeile({ belegId: 9, dokumentId: null }))).toBe(true);
        expect(istBeleg(zeile({ dokumentId: 9, belegId: null }))).toBe(false);
    });

    it('liest die Bildart aus dem Dateinamen, PDF und Fehlendes sind kein Bild', () => {
        expect(bildTyp('Bon.JPG')).toBe('image/jpeg');
        expect(bildTyp('bon.png')).toBe('image/png');
        expect(bildTyp('rechnung.pdf')).toBeNull();
        expect(bildTyp(null)).toBeNull();
    });
});
