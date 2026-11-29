import { afterEach, describe, expect, it, vi } from 'vitest';
import { gueltigeGrenze, grenzeLoeschenText, KeinZugriffFehler, ladeMinijobGrenzen, minijobFrageHinweis, pruefeGrenzeEntwurf } from './minijobGrenzen';

const GRENZEN = [
    { id: 3, gueltigAb: '2027-01-01', betragMonat: 633 },
    { id: 2, gueltigAb: '2026-01-01', betragMonat: 603 },
    { id: 1, gueltigAb: '2025-01-01', betragMonat: 556 },
];

describe('gueltigeGrenze', () => {
    it('nimmt die neueste Grenze, die am Stichtag schon gilt', () => {
        expect(gueltigeGrenze(GRENZEN, '2026-11-28')?.betragMonat).toBe(603);
        expect(gueltigeGrenze(GRENZEN, '2026-01-01')?.betragMonat).toBe(603);
        expect(gueltigeGrenze(GRENZEN, '2027-03-01')?.betragMonat).toBe(633);
    });

    it('hängt nicht an der Reihenfolge der Liste', () => {
        expect(gueltigeGrenze([...GRENZEN].reverse(), '2026-06-30')?.id).toBe(2);
    });

    it('liefert null, wenn noch keine Grenze gilt', () => {
        expect(gueltigeGrenze(GRENZEN, '2024-12-31')).toBeNull();
        expect(gueltigeGrenze([], '2026-01-01')).toBeNull();
    });
});

describe('pruefeGrenzeEntwurf', () => {
    it('baut die Anfrage aus Datum und Betrag mit Dezimalkomma', () => {
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2026-01-01', betrag: '0,29' })).toEqual({ ok: true, anfrage: { gueltigAb: '2026-01-01', betragMonat: 0.29 } });
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2027-01-01', betrag: '633,5' })).toEqual({ ok: true, anfrage: { gueltigAb: '2027-01-01', betragMonat: 633.5 } });
    });

    it('verlangt ein Datum', () => {
        expect(pruefeGrenzeEntwurf({ gueltigAb: '', betrag: '603' })).toEqual({ ok: false, meldung: 'Bitte ein Datum angeben.' });
    });

    it('verlangt einen Betrag über 0 €', () => {
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2026-01-01', betrag: '' })).toEqual({ ok: false, meldung: 'Der Betrag muss über 0 € liegen.' });
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2026-01-01', betrag: '0' })).toEqual({ ok: false, meldung: 'Der Betrag muss über 0 € liegen.' });
    });

    it('lehnt halbe Zahlen und mehr als zwei Nachkommastellen ab', () => {
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2026-01-01', betrag: '603,' }).ok).toBe(false);
        expect(pruefeGrenzeEntwurf({ gueltigAb: '2026-01-01', betrag: '603,001' })).toEqual({ ok: false, meldung: 'Bitte den Betrag mit höchstens zwei Nachkommastellen eingeben.' });
    });
});

describe('grenzeLoeschenText', () => {
    it('nennt Datum und Betrag', () => {
        expect(grenzeLoeschenText({ id: 2, gueltigAb: '2026-01-01', betragMonat: 603 }))
            .toMatch(/^Die Minijob-Grenze ab 01\.01\.2026 \(603,00\s€ im Monat\) wird gelöscht\./);
    });
});

describe('minijobFrageHinweis', () => {
    it('nennt die aktuelle Grenze, wenn sie bekannt ist', () => {
        expect(minijobFrageHinweis(603)).toMatch(/^Minijobs zahlen pauschal Sozialversicherung, der Mitarbeiter zahlt selbst nichts ein\. Zurzeit 603,00\s€ im Monat\.$/);
        expect(minijobFrageHinweis(null)).toBe('Minijobs zahlen pauschal Sozialversicherung, der Mitarbeiter zahlt selbst nichts ein.');
    });
});

describe('ladeMinijobGrenzen', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('meldet fehlende Rechte als eigenen Fehler', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('{}', { status: 403 })));
        await expect(ladeMinijobGrenzen()).rejects.toBeInstanceOf(KeinZugriffFehler);
    });

    it('nimmt bei anderen Fehlern die Meldung des Servers', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ message: 'Kaputt.' }), { status: 500 })));
        await expect(ladeMinijobGrenzen()).rejects.toThrow('Kaputt.');
    });
});
