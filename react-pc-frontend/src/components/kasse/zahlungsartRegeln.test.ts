import { describe, expect, it } from 'vitest';
import { giltAlsBezahlt, istBezahlbar, kategorieAusZahlungsart } from './zahlungsartRegeln';

describe('zahlungsartRegeln', () => {
    it.each([
        ['Bar', 'KASSE_AUSGABE'], ['EC-Karte', 'BANK'], ['Überweisung', 'BANK'], ['Lastschrift', 'BANK'],
        ['Kreditkarte', 'KREDITKARTE'], ['PayPal', 'BANK'], ['Online-Zahlung', 'BANK'], ['Scheck', 'BANK'],
        ['Rechnung', 'SONSTIGER_BELEG'], ['Privat bezahlt', 'SONSTIGER_BELEG'],
    ] as const)('ordnet %s der Kategorie %s zu', (zahlungsart, kategorie) => {
        expect(kategorieAusZahlungsart(zahlungsart)).toBe(kategorie);
    });

    it('kennt für unbekannte Zahlungsarten keine Kategorie', () => {
        expect(kategorieAusZahlungsart('Gutschein')).toBeNull();
        expect(kategorieAusZahlungsart(null)).toBeNull();
    });

    it.each(['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN', 'WERKSTOFFZEUGNIS'])('kennt bei %s kein „bezahlt“', (typ) => {
        expect(istBezahlbar(typ)).toBe(false);
    });

    it.each(['RECHNUNG', 'GUTSCHRIFT', 'BELEG', null])('hält %s für bezahlbar', (typ) => {
        expect(istBezahlbar(typ)).toBe(true);
    });

    it('erkennt die sofort bezahlten Zahlungsarten', () => {
        for (const art of ['Bar', 'EC-Karte', 'Kreditkarte', 'PayPal', 'Online-Zahlung', 'Privat bezahlt']) expect(giltAlsBezahlt(art)).toBe(true);
        for (const art of ['Überweisung', 'Lastschrift', 'Rechnung', 'Scheck']) expect(giltAlsBezahlt(art)).toBe(false);
    });
});
