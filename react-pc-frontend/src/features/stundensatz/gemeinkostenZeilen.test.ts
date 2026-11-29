import { describe, expect, it } from 'vitest';
import { ABSCHREIBUNG_SCHLUESSEL, betragFeldId, hatPrivatanteil } from './gemeinkostenZeilen';

describe('gemeinkostenZeilen', () => {
    it('baut aus dem Schlüssel eine gültige, feste id', () => {
        expect(betragFeldId(ABSCHREIBUNG_SCHLUESSEL)).toBe('gemeinkosten-betrag-BWA-ABSCHREIBUNG');
        expect(betragFeldId('KS:12')).toBe('gemeinkosten-betrag-KS-12');
    });

    it('kennt die Gruppen mit abgezogenem Privatanteil', () => {
        expect(hatPrivatanteil('BWA:FAHRZEUG')).toBe(true);
        expect(hatPrivatanteil('BWA:BUERO_TELEFON')).toBe(true);
        expect(hatPrivatanteil('BWA:RAUM')).toBe(false);
        expect(hatPrivatanteil('KS:3')).toBe(false);
    });
});
