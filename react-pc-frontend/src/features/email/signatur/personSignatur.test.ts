import { describe, expect, it } from 'vitest';
import { anzeigeWert, gleichePerson, herkunft, mitWert, type Person } from './personSignatur';
import { ohneEigene } from './signaturTestdaten';

const VORGABE: Person = { name: 'Max Mustermann', position: '', abteilung: 'Werkstatt', telefon: '0931 123456', mobil: '', email: 'max@example.com', fotoUrl: '' };
const EIGENE = ohneEigene();

describe('Persönliche Angaben', () => {
    it('zeigt den automatischen Wert, solange nichts Eigenes da ist', () => {
        expect(anzeigeWert(EIGENE, VORGABE, 'name')).toBe('Max Mustermann');
        expect(anzeigeWert({ ...EIGENE, name: 'Max M.' }, VORGABE, 'name')).toBe('Max M.');
    });

    it('unterscheidet bewusst leer ("") von automatisch (null)', () => {
        const geleert = mitWert(EIGENE, VORGABE, 'telefon', '');
        expect(geleert.telefon).toBe('');
        expect(anzeigeWert(geleert, VORGABE, 'telefon')).toBe('');
        expect(mitWert(geleert, VORGABE, 'telefon', null).telefon).toBeNull();
    });

    it('steht wieder der automatische Wert da, gilt er auch wieder als automatisch', () => {
        const geaendert = mitWert(EIGENE, VORGABE, 'abteilung', 'Büro');
        expect(mitWert(geaendert, VORGABE, 'abteilung', 'Werkstatt').abteilung).toBeNull();
        expect(mitWert({ ...EIGENE, position: 'Meister' }, VORGABE, 'position', '').position).toBeNull();
    });

    it('sagt zu jedem Feld, woher der Wert kommt', () => {
        expect(herkunft(EIGENE, VORGABE, 'name', true)).toEqual({ art: 'automatisch', text: 'Aus den Mitarbeiterdaten' });
        expect(herkunft(EIGENE, VORGABE, 'name', false)).toEqual({ art: 'automatisch', text: 'Anzeigename des Benutzers' });
        expect(herkunft(EIGENE, VORGABE, 'telefon', true).text).toBe('Automatisch: Firma oder Mitarbeiterdaten');
        expect(herkunft(EIGENE, VORGABE, 'email', true).text).toBe('Automatisch: Postfach oder Firma');
        expect(herkunft({ ...EIGENE, telefon: '0171' }, VORGABE, 'telefon', true)).toEqual({ art: 'eigen', text: 'Selbst eingetragen' });
        expect(herkunft({ ...EIGENE, telefon: '' }, VORGABE, 'telefon', true)).toEqual({ art: 'eigen', text: 'Bewusst leer gelassen' });
        // Kein automatischer Wert vorhanden: nichts zu kennzeichnen und nichts zurückzusetzen.
        expect(herkunft(EIGENE, VORGABE, 'position', true)).toBeNull();
        expect(herkunft({ ...EIGENE, position: 'Meister' }, VORGABE, 'position', true)).toBeNull();
    });

    it('vergleicht zwei Stände', () => {
        expect(gleichePerson(EIGENE, ohneEigene())).toBe(true);
        expect(gleichePerson(EIGENE, { ...EIGENE, mobil: '' })).toBe(false);
    });
});
