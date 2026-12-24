import { describe, expect, it } from 'vitest';
import { gemini, kiEinstellungen, mistral } from '../../../../features/ki/kiTestdaten';
import { alleThemen } from '../../../themen/themen';
import { gesamtStand, kiThemen } from './kiStand';

const beide = { anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] };
const stand = (...args: Parameters<typeof kiThemen>) => alleThemen(kiThemen(...args)).map((t) => t.stand);

describe('kiStand', () => {
    it('fasst die Funktionen zu einem Gesamtstand zusammen', () => {
        expect(gesamtStand(kiEinstellungen())).toBe('ohneSchluessel');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ...beide }))).toBe('an');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, ...beide }))).toBe('teilweise');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }))).toBe('aus');
    });

    it('zeigt im Verzeichnis Anbieter, laufende Funktionen und den Filter', () => {
        expect(alleThemen(kiThemen(null, null)).map((t) => t.id)).toEqual(['anbieter', 'funktionen', 'webseite']);
        expect(stand(null, null)).toEqual([undefined, undefined, undefined]);
        expect(stand(kiEinstellungen(), { aktiv: false })).toEqual(['Google Gemini, kein Schlüssel', 'alle aus', 'werden nicht geprüft']);
        expect(stand(kiEinstellungen({ anbieter: 'MISTRAL', ...beide }), { aktiv: true })).toEqual(['Mistral', 'alle laufen', 'werden geprüft']);
        expect(stand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, ...beide }), { aktiv: true })[1]).toBe('1 von 2 aus');
    });
});
