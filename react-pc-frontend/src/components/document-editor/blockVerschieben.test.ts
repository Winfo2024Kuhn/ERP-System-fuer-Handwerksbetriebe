/**
 * Verschieben per Ziehen und Ablegen: innerhalb eines Bauabschnitts, zwischen
 * Bauabschnitten und zwischen Bauabschnitt und oberster Ebene.
 *
 * DSGVO: nur Dummy-Daten.
 */
import { describe, it, expect } from 'vitest';
import { CLOSURE_BLOCK_ID } from './blockOps';
import { abschnittsAbwurfId, ausBauabschnittHolen, verschiebeBlock, zielBehaelterVon } from './blockVerschieben';
import type { DocBlock } from './types';

const text = (id: string, extra: Partial<DocBlock> = {}): DocBlock => ({ id, type: 'TEXT', content: '<p>Max Mustermann</p>', ...extra });
const leistung = (id: string, extra: Partial<DocBlock> = {}): DocBlock => ({ id, type: 'SERVICE', title: id, price: 1, quantity: 1, ...extra });
const variante = (id: string, gruppe: string): DocBlock => leistung(id, { optional: true, alternativGruppe: gruppe });
const abschnitt = (id: string, children: DocBlock[]): DocBlock => ({ id, type: 'SECTION_HEADER', sectionLabel: id, children });
const abschluss = (): DocBlock => ({ id: CLOSURE_BLOCK_ID, type: 'CLOSURE' });

const ids = (bloecke: DocBlock[]) => bloecke.map(b => b.id);
const kinder = (bloecke: DocBlock[], abschnittId: string) => ids(bloecke.find(b => b.id === abschnittId)?.children ?? []);

function erwarteOk(ergebnis: ReturnType<typeof verschiebeBlock>): DocBlock[] {
    if (!ergebnis.ok) throw new Error(`erwartet ok, war ${ergebnis.grund}`);
    return ergebnis.blocks;
}

describe('verschiebeBlock – innerhalb eines Bauabschnitts', () => {
    const start = [abschnitt('A', [leistung('L1'), text('T1'), leistung('L2')]), abschluss()];

    it('legt einen Textbaustein hinter eine Leistung', () => {
        const neu = erwarteOk(verschiebeBlock(start, 'T1', 'L2', true));
        expect(kinder(neu, 'A')).toEqual(['L1', 'L2', 'T1']);
    });

    it('legt eine Leistung vor einen Textbaustein', () => {
        const neu = erwarteOk(verschiebeBlock(start, 'L2', 'T1', false));
        expect(kinder(neu, 'A')).toEqual(['L1', 'L2', 'T1']);
    });

    it('meldet keine Änderung, wenn der Platz derselbe bleibt', () => {
        expect(verschiebeBlock(start, 'T1', 'L1', true)).toEqual({ ok: false, grund: 'UNVERAENDERT' });
        expect(verschiebeBlock(start, 'T1', 'T1', false)).toEqual({ ok: false, grund: 'UNVERAENDERT' });
    });

    it('lässt das Original unverändert', () => {
        verschiebeBlock(start, 'T1', 'L2', true);
        expect(kinder(start, 'A')).toEqual(['L1', 'T1', 'L2']);
    });
});

describe('verschiebeBlock – zwischen den Ebenen', () => {
    it('holt einen Textbaustein aus dem Bauabschnitt auf die oberste Ebene', () => {
        const start = [text('R1'), abschnitt('A', [leistung('L1'), text('T1')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'T1', 'R1', false));
        expect(ids(neu)).toEqual(['T1', 'R1', 'A', CLOSURE_BLOCK_ID]);
        expect(kinder(neu, 'A')).toEqual(['L1']);
    });

    it('legt einen Textbaustein der obersten Ebene in einen Bauabschnitt', () => {
        const start = [text('R1'), abschnitt('A', [leistung('L1')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'R1', 'L1', false));
        expect(ids(neu)).toEqual(['A', CLOSURE_BLOCK_ID]);
        expect(kinder(neu, 'A')).toEqual(['R1', 'L1']);
    });

    it('verschiebt in einen anderen Bauabschnitt', () => {
        const start = [abschnitt('A', [leistung('L1'), text('T1')]), abschnitt('B', [leistung('L2')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'T1', 'L2', true));
        expect(kinder(neu, 'A')).toEqual(['L1']);
        expect(kinder(neu, 'B')).toEqual(['L2', 'T1']);
    });

    it('hängt beim Ablegen auf die freie Fläche des Abschnitts ans Ende', () => {
        const start = [leistung('R1'), abschnitt('A', [text('T1')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'R1', abschnittsAbwurfId('A'), false));
        expect(kinder(neu, 'A')).toEqual(['T1', 'R1']);
        expect(ids(neu)).toEqual(['A', CLOSURE_BLOCK_ID]);
    });

    it('nimmt keine Bauabschnitte, Trennlinien oder den Abschluss in einen Bauabschnitt', () => {
        const start = [{ id: 'S', type: 'SEPARATOR' } as DocBlock, abschnitt('A', [leistung('L1')]), abschnitt('B', []), abschluss()];
        expect(verschiebeBlock(start, 'S', 'L1', false)).toEqual({ ok: false, grund: 'NICHT_IM_BAUABSCHNITT' });
        expect(verschiebeBlock(start, 'B', 'L1', false)).toEqual({ ok: false, grund: 'NICHT_IM_BAUABSCHNITT' });
        expect(verschiebeBlock(start, CLOSURE_BLOCK_ID, abschnittsAbwurfId('A'), false)).toEqual({ ok: false, grund: 'NICHT_IM_BAUABSCHNITT' });
    });

    it('nimmt Standardtexte (Vor-/Nachtext) nicht in einen Bauabschnitt', () => {
        const start = [text('V', { textbausteinRolle: 'VOR' }), abschnitt('A', [leistung('L1')]), abschluss()];
        expect(verschiebeBlock(start, 'V', 'L1', false)).toEqual({ ok: false, grund: 'NICHT_IM_BAUABSCHNITT' });
    });

    it('lässt keine Leistung aus dem Bauabschnitt hinter den Abschluss', () => {
        const start = [abschnitt('A', [leistung('L1')]), abschluss(), text('N')];
        expect(verschiebeBlock(start, 'L1', 'N', true)).toEqual({ ok: false, grund: 'SERVICE_AFTER_CLOSURE' });
    });

    it('meldet unbekannte Ziele als unverändert', () => {
        const start = [abschnitt('A', [leistung('L1')])];
        expect(verschiebeBlock(start, 'L1', 'gibt-es-nicht', false)).toEqual({ ok: false, grund: 'UNVERAENDERT' });
        expect(verschiebeBlock(start, 'gibt-es-nicht', 'L1', false)).toEqual({ ok: false, grund: 'UNVERAENDERT' });
    });
});

describe('verschiebeBlock – Entweder-Oder-Gruppen bleiben ganz', () => {
    it('nimmt beim Wechsel des Bereichs die ganze Gruppe mit', () => {
        const start = [abschnitt('A', [leistung('L1'), variante('V1', 'Belag'), variante('V2', 'Belag')]), abschnitt('B', [text('T1')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'V2', 'T1', true));
        expect(kinder(neu, 'A')).toEqual(['L1']);
        expect(kinder(neu, 'B')).toEqual(['T1', 'V1', 'V2']);
        expect(neu.find(b => b.id === 'B')?.children?.every(c => c.type !== 'SERVICE' || c.alternativGruppe === 'Belag')).toBe(true);
    });

    it('lässt Varianten im selben Bereich zusammen, wenn etwas dazwischen gezogen wird', () => {
        const start = [abschnitt('A', [text('T1'), variante('V1', 'Belag'), variante('V2', 'Belag')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'T1', 'V1', true));
        // T1 darf nicht zwischen die Varianten – sie rücken wieder zusammen.
        expect(kinder(neu, 'A')).toEqual(['V1', 'V2', 'T1']);
    });

    it('verschiebt eine Variante innerhalb der Gruppe', () => {
        const start = [abschnitt('A', [variante('V1', 'Belag'), variante('V2', 'Belag')]), abschluss()];
        const neu = erwarteOk(verschiebeBlock(start, 'V2', 'V1', false));
        expect(kinder(neu, 'A')).toEqual(['V2', 'V1']);
    });
});

describe('ausBauabschnittHolen', () => {
    it('stellt die Karte direkt hinter den Bauabschnitt', () => {
        const neu = erwarteOk(ausBauabschnittHolen([abschnitt('A', [leistung('L1'), text('T1')]), abschluss()], 'T1'));
        expect(ids(neu)).toEqual(['A', 'T1', CLOSURE_BLOCK_ID]);
        expect(kinder(neu, 'A')).toEqual(['L1']);
    });

    it('holt eine Entweder-Oder-Variante mit ihrer ganzen Gruppe heraus', () => {
        const neu = erwarteOk(ausBauabschnittHolen([abschnitt('A', [leistung('L1'), variante('V1', 'Belag'), variante('V2', 'Belag')]), abschluss()], 'V2'));
        expect(ids(neu)).toEqual(['A', 'V1', 'V2', CLOSURE_BLOCK_ID]);
        expect(kinder(neu, 'A')).toEqual(['L1']);
    });

    it('auf oberster Ebene: nichts zu tun', () => {
        expect(ausBauabschnittHolen([text('T1')], 'T1')).toEqual({ ok: false, grund: 'UNVERAENDERT' });
    });
});

describe('zielBehaelterVon', () => {
    const bloecke = [text('R1'), abschnitt('A', [leistung('L1')])];
    it('kennt oberste Ebene, Abschnitt und freie Fläche', () => {
        expect(zielBehaelterVon(bloecke, 'R1')).toBe('root');
        expect(zielBehaelterVon(bloecke, 'L1')).toBe('A');
        expect(zielBehaelterVon(bloecke, abschnittsAbwurfId('A'))).toBe('A');
        expect(zielBehaelterVon(bloecke, 'x')).toBeNull();
    });
});

describe('blockName', () => {
    it('benennt jede Blockart für den Verlauf', async () => {
        const { blockName } = await import('./blockVerschieben');
        expect(blockName(text('t'))).toBe('Textbaustein');
        expect(blockName(abschnitt('a', []))).toBe('Bauabschnitt');
        expect(blockName({ id: 's', type: 'SEPARATOR' })).toBe('Trennlinie');
        expect(blockName(abschluss())).toBe('Abschluss');
        expect(blockName(leistung('l'))).toBe('Position');
        expect(blockName(undefined)).toBe('Position');
    });
});
