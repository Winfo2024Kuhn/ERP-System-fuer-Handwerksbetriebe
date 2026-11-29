import { describe, expect, it } from 'vitest';
import { behebenZiel } from './datenLuecken';
import type { DatenLuecke } from './stundensatzTypen';

const luecke = (art: DatenLuecke['art']): DatenLuecke => ({ mitarbeiterId: 3, mitarbeiterName: 'Max Mustermann', problem: 'fehlt', art });

describe('behebenZiel', () => {
    it('schickt fehlende Arbeitszeiten zu den Zeitkonten', () => {
        expect(behebenZiel(luecke('ARBEITSZEITEN_FEHLEN'), 2026)).toEqual({ pfad: '/zeitkonten', text: 'Arbeitszeit hinterlegen' });
    });

    it('schickt fehlende und lückenhafte Lohnabrechnungen zur Firma, Reiter Lohnabrechnungen', () => {
        const ziel = { pfad: '/firma?reiter=steuerberater&unterreiter=lohnabrechnungen', text: 'Lohnabrechnungen ansehen' };
        expect(behebenZiel(luecke('LOHNABRECHNUNGEN_FEHLEN'), 2026)).toEqual(ziel);
        expect(behebenZiel(luecke('LOHNABRECHNUNGEN_UNVOLLSTAENDIG'), 2026)).toEqual(ziel);
    });

    it('schickt fehlende Zeitbuchungen in die Zeiterfassung des Mitarbeiters und Jahres', () => {
        expect(behebenZiel(luecke('ZEITBUCHUNGEN_FEHLEN'), 2025))
            .toEqual({ pfad: '/zeitbuchungen?mitarbeiterId=3&jahr=2025', text: 'Zeiten ansehen' });
    });

    it('öffnet bei fehlenden produktiven Stunden den Geschäftsführer im Mitarbeiter-Editor am Feld', () => {
        expect(behebenZiel(luecke('PRODUKTIVE_STUNDEN_FEHLEN'), 2026)).toEqual({
            pfad: '/mitarbeiter?mitarbeiterId=3&feld=produktive-stunden',
            text: 'Stunden pro Woche angeben',
        });
    });

    it('bietet bei unbekannter Art keinen Knopf an', () => {
        expect(behebenZiel(luecke(null), 2026)).toBeNull();
    });
});
