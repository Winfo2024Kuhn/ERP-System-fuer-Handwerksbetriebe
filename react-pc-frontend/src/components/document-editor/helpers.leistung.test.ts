/**
 * Vitest-Suite fuer „Als neue Leistung speichern“: Abweichung einer Position
 * von ihrer Ursprungs-Leistung und Einheit der Leistung als freier Text.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, it, expect } from 'vitest';
import { anzeigeEinheitDerLeistung, weichtVonLeistungAb } from './helpers';
import type { DocBlock, LeistungApiDto } from './types';

const leistung: LeistungApiDto = {
    id: 7,
    name: 'Geländer montieren',
    description: '<p>Montage inkl. <b>Befestigung</b> &amp; Abdichtung</p>',
    price: 120,
    unit: 'm',
    folderId: 12,
};

/** So legt der Editor die Position beim Einfuegen an (LeistungPickerModal onSelect). */
const eingefuegt: Pick<DocBlock, 'title' | 'description' | 'price' | 'unit'> = {
    title: 'Geländer montieren',
    description: '<p>Montage inkl. <strong>Befestigung</strong> &amp; Abdichtung</p><p></p>',
    price: 120,
    unit: 'm',
};

describe('weichtVonLeistungAb', () => {
    it('meldet keine Abweichung direkt nach dem Einfuegen (auch wenn Tiptap das HTML umschreibt)', () => {
        expect(weichtVonLeistungAb(eingefuegt, leistung)).toBe(false);
    });

    it('ignoriert Leerraum am Rand des Namens', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, title: '  Geländer montieren ' }, leistung)).toBe(false);
    });

    it('erkennt einen geaenderten Namen', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, title: 'Geländer montieren, verzinkt' }, leistung)).toBe(true);
    });

    it('erkennt einen geaenderten Text', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, description: '<p>Montage ohne Befestigung</p>' }, leistung)).toBe(true);
    });

    it('erkennt einen geaenderten Preis, aber keine Rundungsreste unter einem Cent', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, price: 135.5 }, leistung)).toBe(true);
        expect(weichtVonLeistungAb({ ...eingefuegt, price: 120.001 }, leistung)).toBe(false);
    });

    it('zaehlt fehlenden Preis wie 0', () => {
        const ohnePreis = { ...leistung, price: null as unknown as number };
        expect(weichtVonLeistungAb({ ...eingefuegt, price: 0 }, ohnePreis)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, price: undefined }, ohnePreis)).toBe(false);
    });

    it('erkennt eine geaenderte Einheit', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'm²' }, leistung)).toBe(true);
    });

    it('vergleicht frei getippte Einheiten als Text – sie lassen sich jetzt speichern', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'Psch' }, leistung)).toBe(true);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: ' m ' }, leistung)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'h' }, { ...leistung, unit: 'h' })).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'Std.' }, { ...leistung, unit: 'Std' })).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'Tag' }, { ...leistung, unit: 'Std' })).toBe(true);
    });

    it('alte Positionen mit „lfm“ weichen von einer Leistung mit „m“ nicht ab, „km“ schon', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'lfm' }, leistung)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'km' }, leistung)).toBe(true);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'Stück' }, { ...leistung, unit: 'Stk' })).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'S\u200Back' }, { ...leistung, unit: 'Sack' })).toBe(false);
    });

    it('nimmt bei fehlender Einheit Stk an – auf beiden Seiten', () => {
        const ohneEinheit = { ...leistung, unit: '' };
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: undefined }, ohneEinheit)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, unit: 'Stk' }, ohneEinheit)).toBe(false);
    });

    it('meldet nichts, wenn die Ursprungs-Leistung fehlt', () => {
        expect(weichtVonLeistungAb({ ...eingefuegt, title: 'Anders' }, undefined)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, title: 'Anders' }, null)).toBe(false);
    });

    it('behandelt leere Texte auf beiden Seiten als gleich', () => {
        const ohneText = { ...leistung, description: '' };
        expect(weichtVonLeistungAb({ ...eingefuegt, description: '<p></p>' }, ohneText)).toBe(false);
        expect(weichtVonLeistungAb({ ...eingefuegt, description: undefined }, ohneText)).toBe(false);
    });
});

describe('anzeigeEinheitDerLeistung', () => {
    it('übernimmt die Einheit der Leistung unverändert und fällt nur ohne Einheit auf Stk zurück', () => {
        expect(anzeigeEinheitDerLeistung(leistung)).toBe('m');
        expect(anzeigeEinheitDerLeistung({ unit: 'km' })).toBe('km');
        expect(anzeigeEinheitDerLeistung({ unit: ' Sack ' })).toBe('Sack');
        expect(anzeigeEinheitDerLeistung({ unit: '' })).toBe('Stk');
        expect(anzeigeEinheitDerLeistung({ unit: 'lfd.\t\u200Bm' })).toBe('lfd. m');
    });
});
