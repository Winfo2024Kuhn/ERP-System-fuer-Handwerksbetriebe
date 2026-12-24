import { describe, expect, it } from 'vitest';
import { formularAus, fuerServer, gleichesFormular, LEERES_FORMULAR, pruefeFormular } from './idsFormular';

const zugang = {
    lieferantId: 7, lieferantName: 'Muster Großhandel', aktiv: true, protokoll: 'IDS_CONNECT_2_5' as const,
    shopUrl: 'https://ids.muster.example/einstieg', kundennummer: null, benutzername: 'max.mustermann', passwortGesetzt: true, geaendertAm: null,
};

describe('idsFormular', () => {
    it('nennt der Reihe nach, was noch fehlt', () => {
        expect(pruefeFormular(LEERES_FORMULAR, true)).toBe('Wähl zuerst den Lieferanten.');
        const mitLieferant = { ...LEERES_FORMULAR, lieferantId: 9, lieferantName: 'Beispiel AG' };
        expect(pruefeFormular(mitLieferant, true)).toBe('Trag die Shop-Adresse ein.');
        expect(pruefeFormular({ ...mitLieferant, shopUrl: 'http://unsicher.example' }, true)).toMatch(/muss mit https:\/\/ beginnen/);
        expect(pruefeFormular({ ...mitLieferant, shopUrl: 'http://localhost:9000/ids' }, true)).toBeNull();
        expect(pruefeFormular({ ...mitLieferant, shopUrl: 'https://ids.example', passwort: 'abc' }, false)).toMatch(/Verschlüsselungsschlüssel/);
    });

    it('schickt leere Felder als null und das Passwort unverändert', () => {
        expect(fuerServer({ ...formularAus(zugang), passwort: 'abc. ' })).toEqual({
            aktiv: true, protokoll: 'IDS_CONNECT_2_5', shopUrl: 'https://ids.muster.example/einstieg', kundennummer: null, benutzername: 'max.mustermann', passwort: 'abc. ',
        });
        expect(fuerServer(formularAus(zugang)).passwort).toBeNull();
    });

    it('erkennt Änderungen gegenüber dem Anfang, auch den gewählten Lieferanten', () => {
        const start = formularAus(zugang);
        expect(gleichesFormular(start, { ...start })).toBe(true);
        expect(gleichesFormular(start, { ...start, aktiv: false })).toBe(false);
        expect(gleichesFormular(LEERES_FORMULAR, { ...LEERES_FORMULAR, lieferantId: 9 })).toBe(false);
    });
});
