import { describe, expect, it } from 'vitest';
import { berichtigungsFolge, geaenderte, konflikte, pruefe, setzeFeld, wirksam, type Beruehrt } from './berichtigung';
import { gemischt, position, ROHR } from './wareneingang.testdaten';
import type { NachweisPosition } from './wareneingangTypen';

const menge = (p: NachweisPosition, text: string, bisher: Beruehrt = {}) => setzeFeld(p, bisher, 'angekommen', text);
const start = wirksam(ROHR);

describe('Kontrolle berichtigen', () => {
    it('beginnt mit dem gespeicherten Stand', () => {
        expect(start).toEqual({ angekommen: '8', mangel: 'MENGE_FALSCH', bemerkung: 'Zwei fehlen im Bund' });
        expect(wirksam(position(2, { angekommen: null }))).toEqual({ angekommen: '', mangel: null, bemerkung: '' });
    });

    it('zieht „Menge falsch“ mit der Menge mit, einen anderen Mangel nicht', () => {
        expect(wirksam(ROHR, menge(ROHR, '10')).mangel).toBeNull();
        expect(wirksam(position(2), menge(position(2), '9')).mangel).toBe('MENGE_FALSCH');
        expect(wirksam(ROHR, menge(ROHR, '10', setzeFeld(ROHR, {}, 'mangel', 'BESCHAEDIGT'))).mangel).toBe('BESCHAEDIGT');
        // Eine unfertige Zahl ändert nichts
        expect(wirksam(ROHR, menge(ROHR, '1,')).mangel).toBe('MENGE_FALSCH');
        // Mehr als auf dem Lieferschein, aber genau wie bestellt: passt
        const mehr = { ...ROHR, lautLieferschein: 8, schonGeliefert: 0 };
        expect(wirksam(mehr, menge(mehr, '10')).mangel).toBeNull();
        // Ohne Menge auf dem Lieferschein gibt es keinen Vergleich
        const ohne = { ...ROHR, lautLieferschein: null };
        expect(wirksam(ohne, menge(ohne, '10')).mangel).toBe('MENGE_FALSCH');
    });

    it('stolpert nicht über Rechenreste: 0,1 + 0,2 ist 0,3', () => {
        const p = position(2, { bestellt: 0.3, schonGeliefert: 0.1, lautLieferschein: 0.25, angekommen: 0.25 });
        expect(wirksam(p, menge(p, '0,2')).mangel).toBeNull();
    });

    it('schickt nur Geändertes, dann mit allen drei Feldern', () => {
        const positionen = [ROHR, position(2)];
        expect(geaenderte(positionen, {})).toEqual([]);
        expect(geaenderte(positionen, { 1: setzeFeld(ROHR, menge(ROHR, '8,0'), 'bemerkung', ' Zwei fehlen im Bund ') })).toEqual([]);
        expect(geaenderte(positionen, { 1: setzeFeld(ROHR, menge(ROHR, '10'), 'bemerkung', '') })).toEqual([{ id: 1, angekommen: 10, mangel: null, bemerkung: null }]);
    });

    it('prüft Menge und Bemerkung', () => {
        expect(pruefe(start)).toEqual({});
        expect(pruefe({ ...start, angekommen: '-1' }).angekommen).toBe('Menge muss mindestens 0 sein.');
        expect(pruefe({ ...start, angekommen: 'acht' }).angekommen).toMatch(/Dezimalkomma/);
        expect(pruefe({ ...start, angekommen: '1000001' }).angekommen).toMatch(/höchstens/);
        expect(pruefe({ ...start, angekommen: '' }).angekommen).toBe('Trag ein, wie viel angekommen ist.');
        expect(pruefe({ angekommen: '', mangel: 'BESCHAEDIGT', bemerkung: '' })).toEqual({});
        expect(pruefe({ ...start, bemerkung: 'x'.repeat(501) }).bemerkung).toBe('Höchstens 500 Zeichen.');
    });
});

describe('Jemand anders hat inzwischen geändert', () => {
    const NEU = { ...ROHR, angekommen: 9 };

    it('legt nur berührte Felder auf den frischen Stand', () => {
        const nurBemerkung = { 1: setzeFeld(ROHR, {}, 'bemerkung', 'Kommt Montag') };
        expect(geaenderte([NEU], nurBemerkung)).toEqual([{ id: 1, angekommen: 9, mangel: 'MENGE_FALSCH', bemerkung: 'Kommt Montag' }]);
        expect(konflikte([NEU], nurBemerkung)).toEqual([]);
        // Zurückgetippt zählt nicht als berührt
        expect(geaenderte([NEU], { 1: menge(ROHR, '8', menge(ROHR, '80')) })).toEqual([]);
    });

    it('nennt dasselbe Feld mit beiden Werten', () => {
        expect(konflikte([NEU], { 1: menge(ROHR, '10') })).toEqual([{ id: 1, feld: 'angekommen', text: 'Rohr 60,3 x 2,9, Angekommen: jetzt 9\u00a0Stk, deine Eingabe 10\u00a0Stk.' }]);
        expect(konflikte([{ ...ROHR, mangel: null, bemerkung: null }], { 1: setzeFeld(ROHR, setzeFeld(ROHR, {}, 'mangel', 'BESCHAEDIGT'), 'bemerkung', 'Rost') }).map(k => k.text)).toEqual([
            'Rohr 60,3 x 2,9, Mangel: jetzt „Kein Mangel“, deine Eingabe „Beschädigt“.', 'Rohr 60,3 x 2,9, Bemerkung: jetzt leer, deine Eingabe „Rost“.',
        ]);
    });

    it('ist keiner mehr, wenn beide dasselbe eingetragen haben', () => {
        expect(konflikte([NEU], { 1: menge(ROHR, '9') })).toEqual([]);
        expect(geaenderte([NEU], { 1: menge(ROHR, '9') })).toEqual([]);
    });
});

describe('berichtigungsFolge', () => {
    const NEU = 'Es entsteht eine neue Reklamation. An den Lieferanten geht dabei nichts raus.';
    const ohne = { 1: menge(ROHR, '10') };
    const GEKLAERT = { ...ROHR, mangelOffen: false };
    const dazu = { 2: menge(position(2), '9') };

    it('sagt bei offener Reklamation, was mit ihr passiert', () => {
        expect(berichtigungsFolge([ROHR, position(2)], ohne, true, false)).toBe('Damit ist kein offener Mangel mehr übrig. Die Reklamation wird storniert.');
        expect(berichtigungsFolge([position(2)], dazu, true, false)).toBe('Der neue Mangel kommt in die offene Reklamation.');
        expect(berichtigungsFolge([ROHR], {}, true, false)).toBeNull();
        // Es war schon vorher keiner mehr eingetragen: Die Reklamation bleibt offen
        expect(berichtigungsFolge([position(2)], { 2: setzeFeld(position(2), {}, 'bemerkung', 'x') }, true, false)).toBeNull();
    });

    it('unterscheidet bei offener Reklamation geklärte und offene Mängel', () => {
        const { positionen } = gemischt();
        const [rohr, flach] = positionen;
        const folge = (eingaben: Parameters<typeof berichtigungsFolge>[1]) => berichtigungsFolge(positionen, eingaben, true, false);
        // Der letzte offene fällt weg, der geklärte daneben zählt nicht mehr
        const flachWeg = setzeFeld(flach, {}, 'mangel', null);
        expect(folge({ 2: flachWeg })).toBe('Damit ist kein offener Mangel mehr übrig. Die Reklamation wird storniert.');
        // Ein geänderter geklärter Mangel ist wieder offen
        const geaendert = 'Der geänderte Mangel kommt in die offene Reklamation.';
        expect(folge({ 1: menge(rohr, '7') })).toBe(geaendert);
        expect(folge({ 1: menge(rohr, '7'), 2: flachWeg })).toBe(geaendert);
        expect(folge({ 1: setzeFeld(rohr, {}, 'bemerkung', 'x') })).toBeNull();
        expect(folge({ 1: menge(rohr, '10') })).toBeNull();
    });

    it('kündigt nach dem Klären eine neue an, wenn sich Menge oder Mangel ändert', () => {
        expect(berichtigungsFolge([position(2)], dazu, false, false)).toBe('Es entsteht eine Reklamation. An den Lieferanten geht dabei nichts raus.');
        expect(berichtigungsFolge([GEKLAERT, position(2)], dazu, false, false)).toBe(NEU);
        expect(berichtigungsFolge([GEKLAERT], { 1: menge(GEKLAERT, '7') }, false, false)).toBe(NEU);
        expect(berichtigungsFolge([GEKLAERT], { 1: setzeFeld(GEKLAERT, {}, 'mangel', 'BESCHAEDIGT') }, false, false)).toBe(NEU);
    });

    it('nach dem Klären ändert eine Bemerkung oder ein weggenommener Mangel nichts', () => {
        expect(berichtigungsFolge([GEKLAERT], { 1: setzeFeld(GEKLAERT, {}, 'bemerkung', 'Lag im Regal') }, false, false)).toBeNull();
        expect(berichtigungsFolge([GEKLAERT], { 1: menge(GEKLAERT, '10') }, false, false)).toBeNull();
    });

    it('sagt im Projekt nichts, dort fehlen die anderen Positionen', () => {
        expect(berichtigungsFolge([ROHR], ohne, true, true)).toBeNull();
    });
});
