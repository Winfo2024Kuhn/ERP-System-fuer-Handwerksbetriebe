/**
 * Verschieben per Tastatur: Welche Stellen eine Karte der Reihe nach erreicht.
 * Ein Pfeil ist genau eine Stelle, unabhängig von Kartenhöhen. DSGVO: nur Dummy-Daten.
 */
import { describe, expect, it } from 'vitest';
import { naechsterIndex, tastaturStellen, type Ablagestelle } from './tastaturStellen';
import { abschnittsAbwurfId, verschiebeBlock } from './blockVerschieben';
import { CLOSURE_BLOCK_ID as Z } from './blockOps';
import type { DocBlock } from './types';

const bloecke = (kinder?: DocBlock[]): DocBlock[] => [
    { id: 'V', type: 'TEXT', content: '<p>Vortext</p>', textbausteinRolle: 'VOR' },
    { id: 'T0', type: 'TEXT', content: '<p>Hinweis</p>' },
    { id: 'S1', type: 'SERVICE', title: 'Mauerwerk', quantity: 1, price: 10 },
    { id: 'A', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: kinder ?? [
        { id: 'C1', type: 'SERVICE', title: 'Beton', quantity: 1, price: 10 },
        { id: 'C2', type: 'TEXT', content: '<p>Statik</p>' },
        { id: 'C3', type: 'TEXT', content: '<p>Anfahrt</p>' },
    ] },
    { id: Z, type: 'CLOSURE' },
];

const alleSichtbar = () => true;
const zugeklappt = (id: string) => !id.startsWith('C');

const kurz = (stellen: readonly (Ablagestelle | null)[]) =>
    stellen.map(s => s === null ? 'PLATZ' : `${s.danach ? 'hinter' : 'vor'} ${s.ueberId}`);

describe('tastaturStellen', () => {
    it('Karte im Bauabschnitt: erst die Nachbarn im Abschnitt, dann hinaus', () => {
        const { stellen, start } = tastaturStellen(bloecke(), 'C1', alleSichtbar);
        expect(kurz(stellen)).toEqual([
            'vor V', 'vor T0', 'vor S1', 'vor A', 'PLATZ', 'hinter C2', 'hinter C3', 'hinter A', `hinter ${Z}`,
        ]);
        expect(start).toBe(4);
    });

    it('ein Pfeil runter ist genau ein Platz weiter, zwei Pfeile sind zwei', () => {
        const { stellen, start } = tastaturStellen(bloecke(), 'C1', alleSichtbar);
        const kinderNach = (index: number) => {
            const stelle = stellen[index]!;
            const ergebnis = verschiebeBlock(bloecke(), 'C1', stelle.ueberId, stelle.danach);
            return ergebnis.ok ? ergebnis.blocks.find(b => b.id === 'A')!.children!.map(c => c.id) : null;
        };
        const eins = naechsterIndex(stellen, start, 'runter');
        expect(kinderNach(eins)).toEqual(['C2', 'C1', 'C3']);
        expect(kinderNach(naechsterIndex(stellen, eins, 'runter'))).toEqual(['C2', 'C3', 'C1']);
    });

    it('Pfeil hoch aus der Mitte: ein Platz nach oben, dann vor den Bauabschnitt', () => {
        const { stellen, start } = tastaturStellen(bloecke(), 'C2', alleSichtbar);
        expect(kurz(stellen).slice(start - 2, start + 2)).toEqual(['vor A', 'vor C1', 'PLATZ', 'hinter C3']);
    });

    it('Karte von oben: in den aufgeklappten Bauabschnitt hinein und unten wieder hinaus', () => {
        const { stellen } = tastaturStellen(bloecke(), 'T0', alleSichtbar);
        expect(kurz(stellen)).toEqual([
            'vor V', 'PLATZ', 'hinter S1', 'vor C1', 'hinter C1', 'hinter C2', 'hinter C3', 'hinter A', `hinter ${Z}`,
        ]);
    });

    it('zugeklappter oder leerer Bauabschnitt: eine Stelle „am Ende“', () => {
        const abwurf = `hinter ${abschnittsAbwurfId('A')}`;
        expect(kurz(tastaturStellen(bloecke(), 'T0', zugeklappt).stellen))
            .toEqual(['vor V', 'PLATZ', 'hinter S1', abwurf, 'hinter A', `hinter ${Z}`]);
        expect(kurz(tastaturStellen(bloecke([]), 'T0', alleSichtbar).stellen))
            .toEqual(['vor V', 'PLATZ', 'hinter S1', abwurf, 'hinter A', `hinter ${Z}`]);
    });

    it('Standardtext und Bauabschnitt bleiben auf der obersten Ebene', () => {
        expect(kurz(tastaturStellen(bloecke(), 'V', alleSichtbar).stellen))
            .toEqual(['PLATZ', 'hinter T0', 'hinter S1', 'hinter A', `hinter ${Z}`]);
        expect(kurz(tastaturStellen(bloecke(), 'A', alleSichtbar).stellen))
            .toEqual(['vor V', 'vor T0', 'vor S1', 'PLATZ', `hinter ${Z}`]);
    });

    it('einzige Karte im Bauabschnitt: der Platz liegt im Abschnitt', () => {
        const allein: DocBlock[] = [{ id: 'C1', type: 'SERVICE', title: 'Beton' }];
        expect(kurz(tastaturStellen(bloecke(allein), 'C1', alleSichtbar).stellen))
            .toEqual(['vor V', 'vor T0', 'vor S1', 'vor A', 'PLATZ', 'hinter A', `hinter ${Z}`]);
    });

    it('jede Stelle ergibt eine andere Reihenfolge als die davor (auch bei Entweder-Oder-Gruppen)', () => {
        const variante = (id: string): DocBlock => ({ id, type: 'SERVICE', title: id, optional: true, alternativGruppe: 'Dach' });
        const mitGruppe: DocBlock[] = [
            variante('G1'), variante('G2'),
            { id: 'S', type: 'SERVICE', title: 'Mauerwerk' },
            { id: 'A', type: 'SECTION_HEADER', sectionLabel: 'Rohbau', children: [{ id: 'C1', type: 'SERVICE', title: 'Beton' }] },
        ];
        const schluessel = (blocks: readonly DocBlock[]) => JSON.stringify(blocks.map(b => [b.id, b.children?.map(c => c.id)]));
        for (const aktiv of ['G1', 'G2', 'S', 'C1']) {
            const { stellen, start } = tastaturStellen(mitGruppe, aktiv, alleSichtbar);
            expect(stellen[start]).toBeNull();
            let davor = schluessel(mitGruppe);
            for (const stelle of stellen) {
                if (stelle === null) { davor = schluessel(mitGruppe); continue; }
                const ergebnis = verschiebeBlock(mitGruppe, aktiv, stelle.ueberId, stelle.danach);
                if (!ergebnis.ok) { expect(ergebnis.grund).not.toBe('UNVERAENDERT'); continue; }
                expect(schluessel(ergebnis.blocks)).not.toBe(davor);
                davor = schluessel(ergebnis.blocks);
            }
        }
    });

    it('Altdaten: Standardtext oder Trennlinie im Bauabschnitt behalten ihren Platz als Ausgangspunkt', () => {
        const alt: DocBlock[] = [
            { id: 'C1', type: 'SERVICE', title: 'Beton' },
            { id: 'N', type: 'TEXT', content: '<p>Nachtext</p>', textbausteinRolle: 'NACH' },
            { id: 'L', type: 'SEPARATOR' },
        ];
        for (const aktiv of ['N', 'L']) {
            const { stellen, start } = tastaturStellen(bloecke(alt), aktiv, alleSichtbar);
            expect(start).toBeGreaterThan(0);
            expect(stellen[start]).toBeNull();
            // Ein Pfeil hoch bleibt im eigenen Abschnitt, springt nicht an den Dokumentanfang.
            expect(stellen[naechsterIndex(stellen, start, 'hoch')]?.ueberId).toBe(aktiv === 'N' ? 'C1' : 'N');
            // Hinaus geht es, in einen anderen Abschnitt hinein nicht.
            expect(kurz(stellen)).toContain('hinter A');
        }
        const zwei: DocBlock[] = [...bloecke(alt).slice(0, 4),
            { id: 'B', type: 'SECTION_HEADER', sectionLabel: 'Dach', children: [{ id: 'D1', type: 'SERVICE', title: 'Ziegel' }] }];
        expect(kurz(tastaturStellen(zwei, 'N', alleSichtbar).stellen).join()).not.toMatch(/D1|section-drop-B/);
    });

    it('verbotene Stellen tragen ihren Grund, erlaubte nicht', () => {
        const { stellen } = tastaturStellen(bloecke(), 'S1', alleSichtbar);
        expect(stellen.at(-1)).toEqual({ ueberId: Z, danach: true, verboten: 'SERVICE_AFTER_CLOSURE' });
        expect(stellen.filter(s => s?.verboten)).toHaveLength(1);
        expect(stellen[0]).toEqual({ ueberId: 'V', danach: false });
    });

    it('unbekannte Karte: nur der eigene Platz', () => {
        expect(tastaturStellen(bloecke(), 'gibt-es-nicht', alleSichtbar)).toEqual({ stellen: [null], start: 0 });
    });
});

describe('naechsterIndex', () => {
    const stellen = [{ ueberId: 'a', danach: false }, null, { ueberId: 'b', danach: true }];

    it('geht einen Schritt und bleibt an den Enden stehen', () => {
        expect(naechsterIndex(stellen, 1, 'runter')).toBe(2);
        expect(naechsterIndex(stellen, 2, 'runter')).toBe(2);
        expect(naechsterIndex(stellen, 1, 'hoch')).toBe(0);
        expect(naechsterIndex(stellen, 0, 'hoch')).toBe(0);
    });
});
