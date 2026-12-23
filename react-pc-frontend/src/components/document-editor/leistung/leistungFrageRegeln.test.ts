import { describe, expect, it } from 'vitest';
import type { DocBlock } from '../types';
import {
    LEISTUNG_WAHL_START,
    fehlerDerLeistungWahl,
    gewaehlteLeistungszeit,
    hatLeistungPlatzhalter,
    vorauswahlDerFrage,
    nurInERechnung,
    zeigtLeistungsdatum,
    type LeistungFrageLage,
} from './leistungFrageRegeln';

const text = (content: string): DocBlock => ({ id: 't1', type: 'TEXT', content });
const MIT = [text('<p>Leistungsdatum: {{LEISTUNGSDATUM}}</p>')];
const OHNE = [text('<p>Vielen Dank für den Auftrag.</p>')];
const LEER = { von: null, bis: null };
const TAG = { von: '2026-12-15', bis: null };

/** Nichts beantwortet, Dokumentdatum bleibt. */
const NEU = { antwort: null, bewusst: false, bisherigesDatum: null };

const lage = (teil: Partial<LeistungFrageLage>): LeistungFrageLage => ({
    dokumentTyp: 'RECHNUNG', leistung: LEER, blocks: OHNE, vorlage: false, gesperrt: false, entwurf: false, ...teil,
});

describe('hatLeistungPlatzhalter', () => {
    it('findet den Platzhalter in Text, Beschreibung und im Bauabschnitt, Schreibweise egal', () => {
        expect(hatLeistungPlatzhalter(MIT)).toBe(true);
        expect(hatLeistungPlatzhalter([{ id: 's', type: 'SERVICE', description: '{{ leistungsdatum }}' }])).toBe(true);
        expect(hatLeistungPlatzhalter([{ id: 'a', type: 'SECTION_HEADER', children: MIT }])).toBe(true);
        expect(hatLeistungPlatzhalter([text('Leistungsdatum: Fertigstellung am 15.12.2026')])).toBe(false);
    });
});

describe('zeigtLeistungsdatum (Summenzeile)', () => {
    it.each(['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'GUTSCHRIFT', 'STORNO'] as const)('%s: ja', typ => {
        expect(zeigtLeistungsdatum(typ)).toBe(true);
    });
    it.each(['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG'] as const)('%s: nein', typ => {
        expect(zeigtLeistungsdatum(typ)).toBe(false);
    });
});

describe('vorauswahlDerFrage', () => {
    it.each(['RECHNUNG', 'TEILRECHNUNG', 'SCHLUSSRECHNUNG'] as const)('%s ohne Leistungsdatum: fragt, auch ohne Platzhalter', dokumentTyp => {
        expect(vorauswahlDerFrage(lage({ dokumentTyp }), NEU)).toEqual(LEISTUNG_WAHL_START);
    });

    it('Abschlagsrechnung: fragt nur mit Platzhalter im Text oder in der Vorlage', () => {
        expect(vorauswahlDerFrage(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG' }), NEU)).toBeNull();
        expect(vorauswahlDerFrage(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG', blocks: MIT }), NEU)).toEqual(LEISTUNG_WAHL_START);
        expect(vorauswahlDerFrage(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG', vorlage: true }), NEU)).toEqual(LEISTUNG_WAHL_START);
        expect(vorauswahlDerFrage(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG', vorlage: null }), NEU)).toBeNull();
    });

    it.each(['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'GUTSCHRIFT', 'STORNO'] as const)('%s: fragt nie', dokumentTyp => {
        expect(vorauswahlDerFrage(lage({ dokumentTyp, blocks: MIT }), NEU)).toBeNull();
    });

    it('fragt nicht mit Eintrag, bei Entwurf oder gesperrtem Dokument', () => {
        expect(vorauswahlDerFrage(lage({ leistung: TAG }), NEU)).toBeNull();
        expect(vorauswahlDerFrage(lage({ entwurf: true }), NEU)).toBeNull();
        expect(vorauswahlDerFrage(lage({ gesperrt: true }), NEU)).toBeNull();
    });
});

describe('vorauswahlDerFrage bei eingetragenem Leistungsdatum', () => {
    const eintrag = { von: '2026-12-15', bis: null };
    const eintragen = { art: 'eintragen', entwurf: { art: 'tag', von: '2026-12-15', bis: '' } } as const;

    it('Wert aus der Rückfrage: fragt wieder mit derselben Wahl, bis ihn jemand ändert', () => {
        const antwort = { wahl: LEISTUNG_WAHL_START, wert: eintrag };
        expect(vorauswahlDerFrage(lage({ leistung: eintrag }), { ...NEU, antwort })).toBe(LEISTUNG_WAHL_START);
        expect(vorauswahlDerFrage(lage({ leistung: { ...eintrag } }), { ...NEU, antwort })).toBeNull();
        expect(vorauswahlDerFrage(lage({ leistung: eintrag, gesperrt: true }), { ...NEU, antwort })).toBeNull();
    });

    it('geladener Tag gleich dem alten Dokumentdatum: fragt, vorbelegt mit diesem Tag', () => {
        const herkunft = { ...NEU, bisherigesDatum: '2026-12-15' };
        expect(vorauswahlDerFrage(lage({ leistung: eintrag }), herkunft)).toEqual(eintragen);
        expect(vorauswahlDerFrage(lage({ leistung: eintrag }), { ...herkunft, bewusst: true })).toBeNull();
        expect(vorauswahlDerFrage(lage({ leistung: { von: '2026-12-15', bis: '2026-12-16' } }), herkunft)).toBeNull();
        expect(vorauswahlDerFrage(lage({ leistung: eintrag, dokumentTyp: 'GUTSCHRIFT' }), herkunft)).toBeNull();
    });
});

describe('nurInERechnung (Hinweis)', () => {
    it('kennt die Vorlage: Hinweis nur, wenn weder Text noch Vorlage den Platzhalter haben', () => {
        expect(nurInERechnung(lage({ vorlage: false }))).toBe(true);
        expect(nurInERechnung(lage({ vorlage: true }))).toBe(false);
        expect(nurInERechnung(lage({ blocks: MIT, vorlage: false }))).toBe(false);
    });

    it('kennt die Vorlage nicht: Hinweis nur, wenn auch das Wort nirgends steht', () => {
        expect(nurInERechnung(lage({ vorlage: null }))).toBe(true);
        expect(nurInERechnung(lage({ blocks: [text('Leistungsdatum: Fertigstellung am 15.12.2026')], vorlage: null }))).toBe(false);
    });

    it('Abschlagsrechnung: nur mit Eintrag, sonst gibt es nichts zu zeigen', () => {
        expect(nurInERechnung(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG', vorlage: false }))).toBe(false);
        expect(nurInERechnung(lage({ dokumentTyp: 'ABSCHLAGSRECHNUNG', leistung: TAG, vorlage: false }))).toBe(true);
    });

    it('nie bei Angebot, Entwurf und gesperrtem Dokument', () => {
        expect(nurInERechnung(lage({ dokumentTyp: 'ANGEBOT', vorlage: false }))).toBe(false);
        expect(nurInERechnung(lage({ entwurf: true, vorlage: false }))).toBe(false);
        expect(nurInERechnung(lage({ gesperrt: true, vorlage: false }))).toBe(false);
    });
});

describe('Wahl in der Rückfrage', () => {
    it('nimmt das Rechnungsdatum, das beim Übernehmen gilt', () => {
        expect(gewaehlteLeistungszeit(LEISTUNG_WAHL_START, '2026-12-23')).toEqual({ von: '2026-12-23', bis: null });
        expect(fehlerDerLeistungWahl(LEISTUNG_WAHL_START)).toBeNull();
    });

    it('verlangt bei „Datum eintragen“ einen vollständigen Eintrag', () => {
        const leer = { art: 'eintragen', entwurf: { art: 'tag', von: '', bis: '' } } as const;
        expect(fehlerDerLeistungWahl(leer)).toBe('Bitte ein Datum auswählen.');
        expect(gewaehlteLeistungszeit(leer, '2026-12-23')).toBeNull();
        expect(gewaehlteLeistungszeit({ art: 'eintragen', entwurf: { art: 'zeitraum', von: '2026-12-01', bis: '2026-12-15' } }, '2026-12-23'))
            .toEqual({ von: '2026-12-01', bis: '2026-12-15' });
    });
});
