import { describe, expect, it } from 'vitest';
import { ZAHLUNGSARTEN, zahlungsartLabel } from './zahlungsart';

describe('zahlungsartLabel', () => {
    it('übersetzt die von der KI erkannten Werte in Handwerker-Wörter', () => {
        expect(zahlungsartLabel('VORAUSKASSE')).toBe('Vorauskasse');
        expect(zahlungsartLabel('SEPA_LASTSCHRIFT')).toBe('SEPA-Lastschrift');
        expect(zahlungsartLabel('KREDITKARTE')).toBe('Kreditkarte');
        expect(zahlungsartLabel('PAYPAL')).toBe('PayPal');
        expect(zahlungsartLabel('AMAZON_PAY')).toBe('Amazon Pay');
        expect(zahlungsartLabel('UEBERWEISUNG')).toBe('Überweisung');
        expect(zahlungsartLabel('BAR')).toBe('Bar');
        expect(zahlungsartLabel('SONSTIGE')).toBe('Sonstige Zahlungsart');
    });

    it('zeigt von Hand eingetragenen Text unverändert', () => {
        expect(zahlungsartLabel('  Lastschrift Hausbank ')).toBe('Lastschrift Hausbank');
    });

    it('liefert null, wenn keine Zahlungsart bekannt ist', () => {
        expect(zahlungsartLabel(null)).toBeNull();
        expect(zahlungsartLabel(undefined)).toBeNull();
        expect(zahlungsartLabel('   ')).toBeNull();
    });

    it('hat für jeden Wert der Auswahlliste eine Beschriftung', () => {
        for (const art of ZAHLUNGSARTEN) {
            expect(zahlungsartLabel(art.value)).toBe(art.label);
        }
    });
});
