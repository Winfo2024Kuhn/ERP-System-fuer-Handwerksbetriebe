import { describe, expect, it } from 'vitest';
import { entwurfAus, istGeaendert, regelFuerServer } from './nummernEntwurf';
import { testRegel } from './nummernTestdaten';

describe('regelFuerServer', () => {
    it('schickt die nächste Nummer nur, wenn sie eingetippt wurde (null = nicht ändern)', () => {
        const entwurf = entwurfAus(testRegel('DOKUMENT'));
        expect(regelFuerServer(entwurf).naechsteNummer).toBeNull();
        expect(regelFuerServer({ ...entwurf, naechste: '120' }).naechsteNummer).toBe(120);
        expect(regelFuerServer({ ...entwurf, naechste: '' }).naechsteNummer).toBeNull();
    });

    it('schickt keine nächste Nummer, wenn je Kunde gezählt wird oder „wie bisher“ gilt', () => {
        const jeKunde = { ...entwurfAus(testRegel('DOKUMENT', { zaehltJe: 'KUNDE' })), naechste: '120' };
        expect(regelFuerServer(jeKunde).naechsteNummer).toBeNull();
        expect(regelFuerServer({ ...entwurfAus(testRegel('AUFTRAG')), naechste: '120' }).naechsteNummer).toBeNull();
    });
});

describe('istGeaendert', () => {
    const gespeichert = testRegel('DOKUMENT');
    it('erkennt geänderte Felder, Präfixe und eine neue nächste Nummer', () => {
        const entwurf = entwurfAus(gespeichert);
        expect(istGeaendert(entwurf)).toBe(false);
        expect(istGeaendert({ ...entwurf, regel: { ...entwurf.regel, suffix: '-BS' } })).toBe(true);
        expect(istGeaendert({ ...entwurf, regel: { ...entwurf.regel, dokumentPraefixe: [] } })).toBe(true);
        expect(istGeaendert({ ...entwurf, naechste: '43' })).toBe(false);
        expect(istGeaendert({ ...entwurf, naechste: '44' })).toBe(true);
    });

    it('nur „Eigenes Muster“ zu wählen ist keine Änderung', () => {
        expect(istGeaendert({ ...entwurfAus(gespeichert), eigenesMuster: true })).toBe(false);
    });
});
