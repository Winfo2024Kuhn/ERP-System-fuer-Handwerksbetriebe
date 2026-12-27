import { describe, expect, it } from 'vitest';
import { antwortFunktion, bwaFunktion, funktion, gemini, kiEinstellungen, mistral, spamFunktion, textFunktion } from '../../../../features/ki/kiTestdaten';
import { alleThemen } from '../../../themen/themen';
import { gesamtStand, gestoerteFunktionen, istNichtEingeschaltet, kiThemen, laufendJeAnbieter, neuEinzuschalten } from './kiStand';

const beide = { anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] };
const stand = (...args: Parameters<typeof kiThemen>) => alleThemen(kiThemen(...args)).map((t) => t.stand);

describe('kiStand', () => {
    it('fasst die Funktionen zu einem Gesamtstand zusammen', () => {
        expect(gesamtStand(kiEinstellungen())).toBe('ohneSchluessel');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ...beide }))).toBe('an');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, ...beide }))).toBe('teilweise');
        expect(gesamtStand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }))).toBe('aus');
    });

    describe('unterscheidet „nicht eingeschaltet“ von einer Störung', () => {
        const mit = (...funktionen: ReturnType<typeof funktion>[]) => kiEinstellungen({ ...beide, funktionen });
        const laeuft = funktion();
        const gestoert = funktion({ funktion: 'SPRACHEINGABE', status: 'AUS' });
        const zugestimmtOhneSchluessel = textFunktion({ zugestimmt: true, status: 'AUS', hinweis: 'Für Mistral ist noch kein Schlüssel hinterlegt.' });

        it('zählt nur die fehlende Zustimmung als nicht eingeschaltet', () => {
            expect(istNichtEingeschaltet(textFunktion())).toBe(true);
            expect(istNichtEingeschaltet(textFunktion({ zugestimmt: true }))).toBe(false);
            expect(istNichtEingeschaltet(zugestimmtOhneSchluessel)).toBe(false);
            // Ohne Zustimmungspflicht ist „zugestimmt“ ohne Bedeutung.
            expect(istNichtEingeschaltet(gestoert)).toBe(false);
        });

        it('bleibt „an“, wenn der Rest nur nicht eingeschaltet ist', () => {
            expect(gesamtStand(mit(laeuft, textFunktion(), antwortFunktion(), spamFunktion(), bwaFunktion()))).toBe('an');
            expect(gesamtStand(mit(laeuft, textFunktion({ zugestimmt: true }), antwortFunktion(), spamFunktion(), bwaFunktion()))).toBe('an');
        });

        it('meldet „teilweise“, wenn eine eingeschaltete Funktion nicht läuft, und zählt nur sie', () => {
            const gemischt = mit(laeuft, zugestimmtOhneSchluessel, antwortFunktion(), bwaFunktion());
            expect(gesamtStand(gemischt)).toBe('teilweise');
            expect(gestoerteFunktionen(gemischt)).toEqual([zugestimmtOhneSchluessel]);
        });

        it('meldet „aus“, sobald gar nichts läuft', () => {
            expect(gesamtStand(mit(gestoert, textFunktion(), bwaFunktion()))).toBe('aus');
        });
    });

    describe('neuEinzuschalten', () => {
        const vergleiche = (vorher: ReturnType<typeof funktion>[], jetzt: ReturnType<typeof funktion>[]) =>
            neuEinzuschalten(kiEinstellungen({ funktionen: vorher }), kiEinstellungen({ funktionen: jetzt })).map((f) => f.funktion);

        it('nennt nur Funktionen, deren Zustimmung durch die Änderung weggefallen ist', () => {
            expect(vergleiche(
                [funktion({ zugestimmt: true }), textFunktion({ zugestimmt: true }), antwortFunktion(), bwaFunktion({ zugestimmt: true })],
                [funktion({ zugestimmt: false, status: 'AUS' }), textFunktion(), antwortFunktion(), bwaFunktion({ zugestimmt: true })],
            )).toEqual(['EMAIL_TEXT']);
        });

        it('zählt auch eine Funktion, die vorher eingeschaltet, aber gestört war', () => {
            expect(vergleiche([textFunktion({ zugestimmt: true, status: 'AUS' })], [textFunktion()])).toEqual(['EMAIL_TEXT']);
        });
    });

    it('zählt laufende Funktionen nach dem Anbieter, an den die Daten wirklich gehen, den gewählten zuerst', () => {
        const ueberMistral = { anbieter: 'MISTRAL', anbieterName: 'Mistral' };
        expect(laufendJeAnbieter(kiEinstellungen({
            anbieter: 'MISTRAL',
            funktionen: [funktion(), funktion({ status: 'ERSATZ' }), funktion(ueberMistral), textFunktion(), funktion({ status: 'AUS', anbieter: null, anbieterName: null })],
        }))).toEqual([{ name: 'Mistral', zahl: 1 }, { name: 'Google Gemini', zahl: 2 }]);
        expect(laufendJeAnbieter(kiEinstellungen({ anbieter: 'MISTRAL', funktionen: [funktion()] }))).toEqual([{ name: 'Google Gemini', zahl: 1 }]);
    });

    it('zeigt im Verzeichnis Anbieter, laufende Funktionen und den Filter', () => {
        expect(alleThemen(kiThemen(null, null)).map((t) => t.id)).toEqual(['anbieter', 'funktionen', 'webseite']);
        expect(stand(null, null)).toEqual([undefined, undefined, undefined]);
        expect(stand(kiEinstellungen(), { aktiv: false })).toEqual(['Google Gemini, kein Schlüssel', 'alle aus', 'werden nicht geprüft']);
        expect(stand(kiEinstellungen({ anbieter: 'MISTRAL', ...beide }), { aktiv: true })).toEqual(['Mistral', 'alle laufen', 'werden geprüft']);
        expect(stand(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, ...beide }), { aktiv: true })[1]).toBe('1 von 2 aus');
    });
});
