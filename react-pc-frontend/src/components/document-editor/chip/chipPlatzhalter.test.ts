import { Editor } from '@tiptap/core';
import StarterKit from '@tiptap/starter-kit';
import { afterEach, describe, expect, it } from 'vitest';
import { GESCHUETZTE_CHIPS } from './geschuetzterChip';
import { chipsZuPlatzhaltern, platzhalterZuChips } from './chipPlatzhalter';

const WERTE = {
    ZAHLUNGSZIEL: '17.06.2026', ZAHLUNGSZIEL_TAGE: '8', LEISTUNGSDATUM: '01.12.2026 bis 15.12.2026',
    SKONTO: '2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum', SKONTO_PROZENT: '2', SKONTO_TAGE: '10',
    SKONTO_DATUM: '12.01.2027', SKONTO_BETRAG: '23,80 €', SKONTO_ZAHLBETRAG: 'kein Skonto',
};

/**
 * Zahlungsziel-Chips (Regressions-Bug, 2026-06-11):
 *  Das Zahlungsziel im Textbaustein stand als eingefrorener Klartext
 *  ("8 Tage" / "17.06.2026") im Editor statt als geschuetzter Chip.
 *  Beide Platzhalter ({{ZAHLUNGSZIEL}} = Faelligkeitsdatum,
 *  {{ZAHLUNGSZIEL_TAGE}} = Anzahl Tage) muessen verlustfrei in Chip-Spans
 *  und wieder zurueck wandelbar sein — sonst friert der Wert beim Speichern ein.
 */
describe('platzhalterZuChips', () => {
    it('wandelt {{ZAHLUNGSZIEL}} in einen Datum-Chip', () => {
        const html = '<p>Zahlbar bis: {{ZAHLUNGSZIEL}}</p>';
        expect(platzhalterZuChips(html, WERTE))
            .toBe('<p>Zahlbar bis: <span data-zahlungsziel-chip="datum">17.06.2026</span></p>');
    });

    it('wandelt {{ZAHLUNGSZIEL_TAGE}} in einen Tage-Chip (Bug-Regression)', () => {
        const html = '<p>Zahlbar innerhalb von {{ZAHLUNGSZIEL_TAGE}} Tagen nach Rechnungsdatum.</p>';
        expect(platzhalterZuChips(html, WERTE))
            .toBe('<p>Zahlbar innerhalb von <span data-zahlungsziel-chip="tage">8</span> Tagen nach Rechnungsdatum.</p>');
    });

    it('verwechselt die beiden Platzhalter nicht, wenn beide vorkommen', () => {
        const html = '<p>{{ZAHLUNGSZIEL_TAGE}} Tage, faellig {{ZAHLUNGSZIEL}}</p>';
        const result = platzhalterZuChips(html, WERTE);
        expect(result).toContain('<span data-zahlungsziel-chip="tage">8</span>');
        expect(result).toContain('<span data-zahlungsziel-chip="datum">17.06.2026</span>');
    });

    it('toleriert Leerraum und Kleinschreibung im Platzhalter', () => {
        const result = platzhalterZuChips('<p>{{ zahlungsziel }}</p>', WERTE);
        expect(result).toBe('<p><span data-zahlungsziel-chip="datum">17.06.2026</span></p>');
    });
});

describe('chipsZuPlatzhaltern', () => {
    it('serialisiert den Datum-Chip zurueck zu {{ZAHLUNGSZIEL}}', () => {
        const html = '<p>Zahlbar bis: <span data-zahlungsziel-chip="datum">17.06.2026</span></p>';
        expect(chipsZuPlatzhaltern(html))
            .toBe(`<p>Zahlbar bis: {{ZAHLUNGSZIEL}}</p>`);
    });

    it('serialisiert den Tage-Chip zurueck zu {{ZAHLUNGSZIEL_TAGE}} (Bug-Regression)', () => {
        const html = '<p>von <span data-zahlungsziel-chip="tage">8</span> Tagen</p>';
        expect(chipsZuPlatzhaltern(html))
            .toBe(`<p>von {{ZAHLUNGSZIEL_TAGE}} Tagen</p>`);
    });

    it('interpretiert Legacy-Chips (data-zahlungsziel-chip="true") als Datum', () => {
        const html = '<p><span data-zahlungsziel-chip="true">17.06.2026</span></p>';
        expect(chipsZuPlatzhaltern(html))
            .toBe(`<p>{{ZAHLUNGSZIEL}}</p>`);
    });

    it('ist verlustfrei im Round-Trip Platzhalter -> Chip -> Platzhalter', () => {
        const original = '<p>Zahlbar innerhalb von {{ZAHLUNGSZIEL_TAGE}} Tagen, faellig am {{ZAHLUNGSZIEL}}.</p>';
        const chipped = platzhalterZuChips(original, WERTE);
        expect(chipsZuPlatzhaltern(chipped)).toBe(original);
    });

    it('laesst HTML ohne Chips unveraendert', () => {
        const html = '<p>Mit freundlichen Gruessen, Max Mustermann</p>';
        expect(chipsZuPlatzhaltern(html)).toBe(html);
    });
});

describe('Leistungsdatum-Chip', () => {
    const TEXT = '<p>Leistungsdatum: {{LEISTUNGSDATUM}}</p>';
    const CHIP = '<p>Leistungsdatum: <span data-leistungsdatum-chip="datum">01.12.2026 bis 15.12.2026</span></p>';

    it('zeigt den Wert und speichert wieder den Platzhalter, nie den Text', () => {
        expect(platzhalterZuChips(TEXT, WERTE)).toBe(CHIP);
        expect(chipsZuPlatzhaltern(CHIP)).toBe(TEXT);
    });

    it('trennt mehrere Chips verschiedener Art im selben Absatz', () => {
        const text = '<p>{{LEISTUNGSDATUM}}, zahlbar bis {{ZAHLUNGSZIEL}} ({{ZAHLUNGSZIEL_TAGE}} Tage)</p>';
        expect(chipsZuPlatzhaltern(platzhalterZuChips(text, WERTE))).toBe(text);
    });
});

describe('Skonto-Chips', () => {
    it.each([['SKONTO', 'satz'], ['SKONTO_PROZENT', 'prozent'], ['SKONTO_TAGE', 'tage'], ['SKONTO_DATUM', 'datum'], ['SKONTO_BETRAG', 'betrag'], ['SKONTO_ZAHLBETRAG', 'zahlbetrag']] as const)(
        '%s wird zum Chip und gespeichert wieder zum Platzhalter', (schluessel, variante) => {
            const text = `<p>Abzug {{${schluessel}}}.</p>`;
            const chips = platzhalterZuChips(text, WERTE);
            expect(chips).toBe(`<p>Abzug <span data-skonto-chip="${variante}">${WERTE[schluessel]}</span>.</p>`);
            expect(chipsZuPlatzhaltern(chips)).toBe(text);
        });
});

describe('geschuetzter Chip im Editor', () => {
    let editor: Editor | null = null;
    const oeffne = (content: string) => {
        editor = new Editor({ extensions: [StarterKit, ...GESCHUETZTE_CHIPS], content });
        return editor;
    };
    afterEach(() => { editor?.destroy(); editor = null; });

    it('liefert genau das HTML, aus dem er entstand (sonst springt der Abgleich hin und her)', () => {
        const html = platzhalterZuChips('<p>Am {{LEISTUNGSDATUM}}, {{ZAHLUNGSZIEL_TAGE}} Tage bis {{ZAHLUNGSZIEL}}. {{SKONTO}} ({{SKONTO_BETRAG}})</p>', WERTE);
        expect(oeffne(html).getHTML()).toBe(html);
    });

    it.each([['LEISTUNGSDATUM'], ['ZAHLUNGSZIEL']])('%s lässt sich nicht löschen, der Text drumherum schon', schluessel => {
        const ed = oeffne(platzhalterZuChips(`<p>Am {{${schluessel}}} fertig</p>`, WERTE));
        ed.commands.selectAll();
        ed.commands.deleteSelection();
        expect(chipsZuPlatzhaltern(ed.getHTML())).toBe(`<p>Am {{${schluessel}}} fertig</p>`);
        ed.commands.deleteRange({ from: 1, to: 4 });
        expect(chipsZuPlatzhaltern(ed.getHTML())).toBe(`<p>{{${schluessel}}} fertig</p>`);
    });
});
