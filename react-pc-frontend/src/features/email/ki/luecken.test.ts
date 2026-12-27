import { describe, expect, it } from 'vitest';
import { markiereStammtext } from '../stammtext';
import { offeneLuecken, waehleErsteLuecke } from './luecken';

describe('offeneLuecken', () => {
    it('findet die Lücken der KI im eigenen Text, jede einmal', () => {
        expect(offeneLuecken('<p>Wir kommen am [Termin <b>eintragen</b>], Preis [Preis eintragen]. Nochmal [Preis eintragen].</p>'))
            .toEqual(['[Termin eintragen]', '[Preis eintragen]']);
    });
    it('beachtet Vorlage, Signatur und zitierte Mail nicht', () => {
        expect(offeneLuecken(`${markiereStammtext('<p>[A eintragen]</p>')}<p>Text [siehe Plan]</p>`
            + '<div class="email-signature">[B eintragen]</div><div class="email-quote">[C eintragen]</div>')).toEqual([]);
    });
    it('bleibt bei vielen Klammern schnell', () => {
        const start = performance.now();
        expect(offeneLuecken('['.repeat(50_000))).toEqual([]);
        expect(performance.now() - start).toBeLessThan(1000);
    });
});

describe('waehleErsteLuecke', () => {
    it('markiert die erste Lücke im Feld', () => {
        const editor = document.createElement('div');
        editor.tabIndex = 0;
        editor.innerHTML = '<p>Wir kommen am [Termin eintragen].</p><p>[Preis eintragen]</p>';
        document.body.append(editor);
        waehleErsteLuecke(editor);
        expect(document.activeElement).toBe(editor);
        expect(window.getSelection()!.toString()).toBe('[Termin eintragen]');
        editor.remove();
    });
});
