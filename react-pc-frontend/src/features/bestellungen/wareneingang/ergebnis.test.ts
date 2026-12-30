import { describe, expect, it } from 'vitest';
import { ergebnisSatz, gutschriftHinweis, passtText, rechnungsFolge, teilePositionen, warteGruende } from './ergebnis';
import { dokument, geklaert, gemischt, inOrdnung, nachweis, position, ROHR, wartend, zeile } from './wareneingang.testdaten';
import type { KlaerungErgebnis, NachweisDokument, NachweisPosition, ZurueckgestelltGrund } from './wareneingangTypen';

const mit = (...positionen: NachweisPosition[]) => ergebnisSatz(nachweis({ positionen }));

describe('ergebnisSatz', () => {
    it('sagt, wie viel fehlt und dass die Reklamation offen ist', () => {
        expect(ergebnisSatz(nachweis())).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlen. Reklamation offen.');
        expect(mit({ ...ROHR, angekommen: 9 })).toBe('1 von 10 Stk Rohr 60,3 x 2,9 fehlt. Reklamation offen.');
        expect(mit({ ...ROHR, angekommen: 0 })).toBe('Rohr 60,3 x 2,9 fehlt ganz (10 Stk). Reklamation offen.');
        expect(mit({ ...ROHR, lautLieferschein: 12.5, angekommen: 10, einheit: 'm' })).toBe('2,5 von 12,5 m Rohr 60,3 x 2,9 fehlen. Reklamation offen.');
    });

    it('nennt zu viel gelieferte Ware', () => {
        expect(mit({ ...ROHR, angekommen: 12 })).toBe('2 Stk Rohr 60,3 x 2,9 zu viel. Reklamation offen.');
    });

    it('vergleicht mit der Bestellung, wenn der Lieferschein stimmt, und zählt frühere Lieferungen mit', () => {
        expect(mit({ ...ROHR, lautLieferschein: 8, schonGeliefert: 0 })).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlen. Reklamation offen.');
        expect(mit({ ...ROHR, lautLieferschein: 4, angekommen: 4, schonGeliefert: 5 })).toBe('1 von 10 Stk Rohr 60,3 x 2,9 fehlt. Reklamation offen.');
    });

    it('rät nicht bei anderer Einheit, unbekannter Menge oder unbekannten früheren Lieferungen', () => {
        const unklar = 'Bei Rohr 60,3 x 2,9 stimmt die Menge nicht. Reklamation offen.';
        expect(mit({ ...ROHR, lautLieferschein: 8, bestelltEinheit: 'm', schonGeliefert: 0 })).toBe(unklar);
        expect(mit({ ...ROHR, lautLieferschein: null, bestellt: null })).toBe(unklar);
        expect(mit({ ...ROHR, angekommen: null })).toBe(unklar);
        expect(mit({ ...ROHR, lautLieferschein: 8, schonGeliefert: null })).toBe(unklar);
    });

    it('nennt beschädigte und falsche Ware', () => {
        expect(mit({ ...ROHR, mangel: 'BESCHAEDIGT' })).toBe('Rohr 60,3 x 2,9 ist beschädigt. Reklamation offen.');
        expect(mit({ ...ROHR, mangel: 'FALSCHE_WARE' })).toBe('Falsche Ware bei Rohr 60,3 x 2,9. Reklamation offen.');
    });

    it('zählt mehrere Mängel, statt sie aufzuzählen', () => {
        expect(mit(ROHR, position(2, { mangel: 'BESCHAEDIGT' }), position(3))).toBe('Bei 2 von 3 Positionen stimmt etwas nicht. Reklamation offen.');
        expect(mit(ROHR, position(2, { mangel: 'BESCHAEDIGT' }))).toBe('Bei allen 2 Positionen stimmt etwas nicht. Reklamation offen.');
    });

    it('steht nach dem Klären in der Vergangenheit und sagt, wie es ausging', () => {
        const nach = (ergebnis: KlaerungErgebnis) => ergebnisSatz(geklaert({ kontrolle: { ...geklaert().kontrolle!, klaerung: { ...geklaert().kontrolle!.klaerung!, ergebnis } } }));
        expect(nach('NACHGELIEFERT')).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlten. Geklärt: nachgeliefert.');
        expect(nach('GUTSCHRIFT')).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlten. Geklärt: Gutschrift.');
        expect(nach('SO_BEHALTEN')).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlten. Geklärt: so behalten.');
        expect(ergebnisSatz(geklaert({ kontrolle: { ...geklaert().kontrolle!, klaerung: null } }))).toBe('2 von 10 Stk Rohr 60,3 x 2,9 fehlten. Die Reklamation ist abgeschlossen.');
    });

    it('sagt bei passender Ware, womit verglichen wurde', () => {
        expect(ergebnisSatz(inOrdnung())).toBe('Alles passt laut Bestellung.');
        expect(ergebnisSatz(inOrdnung({ bestellung: null }))).toBe('Alles passt laut Lieferschein.');
        expect(ergebnisSatz(inOrdnung({ positionen: [position(1, { hinweis: 'MEHR_ALS_BESTELLT' })] }))).toBe('Kein Mangel gemeldet. Bei 1 Position gibt es einen Hinweis.');
        expect(ergebnisSatz(inOrdnung({ lieferung: zeile({ stand: 'TEILLIEFERUNG' }), positionen: [position(1, { hinweis: 'NOCH_OFFEN' })] }))).toBe('Kein Mangel gemeldet. Ein Teil der Bestellung kommt noch.');
        // Die Rechnung wartet noch: „Alles passt“ klänge, als wäre alles erledigt
        expect(ergebnisSatz(wartend())).toBe('Bei dieser Lieferung ist kein Mangel gemeldet.');
    });

    it('bleibt im Projekt ehrlich, wenn der Mangel andere Positionen betrifft', () => {
        expect(ergebnisSatz(nachweis({ nurTeil: true, positionen: [position(2)] }))).toBe('Die Positionen dieses Projekts passen, der Mangel betrifft andere. Reklamation offen.');
        expect(ergebnisSatz(nachweis({ positionen: [] }))).toBe('Die Werkstatt hat einen Mangel gemeldet. Reklamation offen.');
    });

    it('behauptet nach einer Berichtigung keinen Mangel mehr, solange die Reklamation offen ist', () => {
        const passt = { ...nachweis().kontrolle!, ergebnis: 'PASST' as const };
        const ohne = 'Nach der Berichtigung ist kein Mangel mehr eingetragen. Reklamation offen.';
        expect(ergebnisSatz(nachweis({ kontrolle: passt, positionen: [position(1)] }))).toBe(ohne);
        expect(ergebnisSatz(nachweis({ kontrolle: passt, positionen: [position(1)], nurTeil: true }))).toBe(ohne);
    });

    it('nennt bei offener Reklamation nur, was noch offen ist', () => {
        expect(ergebnisSatz(gemischt())).toBe('Flachstahl 60 x 8 ist beschädigt. Reklamation offen.');
        const [rohr, , passt] = gemischt().positionen;
        expect(ergebnisSatz(gemischt({ positionen: [rohr, passt] }))).toBe('Nach der Berichtigung ist kein offener Mangel mehr eingetragen. Reklamation offen.');
        expect(ergebnisSatz(gemischt({ positionen: [rohr, passt], nurTeil: true }))).toBe('Der offene Mangel betrifft andere Positionen. Reklamation offen.');
    });

    it('behauptet nach mehreren Klärungen nicht, alle seien gleich ausgegangen', () => {
        const eintrag = (id: number) => ({ id, am: '2026-12-05T08:00:00', von: 'Erika Musterfrau', art: 'GEKLAERT' as const, text: 'Geklärt' });
        const positionen = gemischt().positionen.map(p => ({ ...p, mangelOffen: false }));
        expect(ergebnisSatz(geklaert({ positionen, verlauf: [eintrag(2), eintrag(1)] }))).toBe('Bei 2 von 3 Positionen stimmte etwas nicht. Zuletzt geklärt: nachgeliefert.');
        expect(ergebnisSatz(geklaert({ positionen, verlauf: [eintrag(1)] }))).toBe('Bei 2 von 3 Positionen stimmte etwas nicht. Geklärt: nachgeliefert.');
    });

    it('unterscheidet abgeschlossen, storniert und gelöscht', () => {
        const mitStatus = (status: string | null) => ergebnisSatz(geklaert({ kontrolle: { ...geklaert().kontrolle!, klaerung: null, reklamation: status ? { id: 4, status, beschreibung: null } : null } }));
        expect(mitStatus('ABGESCHLOSSEN')).toMatch(/fehlten\. Die Reklamation ist abgeschlossen\.$/);
        // Storniert wurde dann eine andere Reklamation, dieser Mangel war schon vorher geklärt
        expect(mitStatus('STORNIERT')).toMatch(/fehlten\. Der Mangel ist geklärt, mehr steht im Verlauf\.$/);
        expect(mitStatus(null)).toMatch(/fehlten\. Die Reklamation wurde gelöscht\.$/);
    });

    it('verspricht keine Kontrolle, wenn sie ausgeschaltet ist', () => {
        expect(ergebnisSatz(nachweis({ kontrolle: null, lieferung: { ...zeile(), stand: null } }))).toBe('Nicht kontrolliert.');
    });

    it('sagt, wenn noch niemand geprüft hat', () => {
        expect(ergebnisSatz(nachweis({ kontrolle: null, lieferung: zeile({ stand: 'NICHT_KONTROLLIERT' }) }))).toBe('Noch nicht kontrolliert.');
    });
});

describe('teilePositionen', () => {
    it('stellt Mängel vor Hinweise und fasst Passendes zusammen', () => {
        const rest = position(4, { hinweis: 'NOCH_OFFEN' });
        const hinweis = position(3, { hinweis: 'UNSICHER' });
        const { auffaellig, passend } = teilePositionen([position(2), rest, hinweis, ROHR]);
        expect(teilePositionen([ROHR, position(5, { mangel: 'BESCHAEDIGT' })].map((p, i) => ({ ...p, mangelOffen: i === 1 }))).auffaellig.map(p => p.id)).toEqual([5, 1]);
        expect(auffaellig.map(p => p.id)).toEqual([1, 3, 4]);
        expect(passend.map(p => p.id)).toEqual([2]);
    });

    it('benennt den zusammengefassten Teil', () => {
        expect(passtText(8, true, true)).toBe('8 weitere Positionen passen');
        expect(passtText(1, true, true)).toBe('1 weitere Position passt');
        expect(passtText(2, false, true)).toBe('2 Positionen passen');
        expect(passtText(1, false, true)).toBe('1 Position passt');
        expect(passtText(8, true, false)).toBe('8 weitere Positionen');
        expect(passtText(1, false, false)).toBe('1 Position');
    });
});

describe('warteGruende', () => {
    const grund = (text: string, lieferungId = 71): ZurueckgestelltGrund => ({ text, lieferungId, grund: 'WARE_FEHLT' });
    const rechnung = (id: number, g: ZurueckgestelltGrund | null) => dokument(id, 'RECHNUNG', `RE-${id}`, { zurueckgestellt: true, zurueckgestelltGrund: g });

    it('nennt denselben Grund nur einmal und sagt bei verschiedenen, welche Rechnung gemeint ist', () => {
        expect(warteGruende(inOrdnung({ dokumente: [rechnung(1, grund('Es fehlt Ware.')), rechnung(2, grund('Es fehlt Ware.'))] })).map(g => g.text)).toEqual(['Es fehlt Ware.']);
        expect(warteGruende(inOrdnung({ dokumente: [rechnung(1, grund('Es fehlt Ware.')), rechnung(2, grund('Reklamation offen.', 80))] })).map(g => g.text))
            .toEqual(['RE-1: Es fehlt Ware.', 'RE-2: Reklamation offen.']);
    });

    it('verlinkt nur eine andere Lieferung', () => {
        expect(warteGruende(wartend())[0].andereLieferung).toBeNull();
        expect(warteGruende(wartend({ lieferungId: 80 }))[0].andereLieferung).toBe(80);
    });

    it('zeigt den Ausweg nur, wenn hier Ware fehlt', () => {
        expect(warteGruende(wartend())[0].ausweg).toBe('Kommt der Rest noch, wird die Rechnung danach von selbst frei. Kommt nichts mehr, trag über „Kontrolle berichtigen“ den Mangel ein und klär ihn.');
        expect(warteGruende(wartend({}, { darfBearbeiten: false }))[0].ausweg).toBe('Kommt der Rest noch, wird die Rechnung danach von selbst frei.');
        expect(warteGruende(wartend({ lieferungId: 80 }))[0].ausweg).toBeNull();
        expect(warteGruende(wartend({ grund: 'REKLAMATION_OFFEN' }))[0].ausweg).toBeNull();
    });

    it('wiederholt die eigene offene Reklamation nicht, nennt daneben aber eine andere Lieferung', () => {
        expect(warteGruende(nachweis())).toEqual([]);
        expect(warteGruende(nachweis({ dokumente: [rechnung(1, grund('2 Stk Rohr fehlen (Lieferschein LS-900).', 80))] })).map(g => g.andereLieferung)).toEqual([80]);
    });

    it('kommt ohne Grund aus', () => {
        expect(warteGruende(inOrdnung({ dokumente: [rechnung(1, null), { ...rechnung(2, null), zurueckgestelltGrund: undefined as never }] }))).toEqual([]);
    });
});

describe('gutschriftHinweis', () => {
    const hinweis = (...rechnungen: Partial<NachweisDokument>[]) => gutschriftHinweis(rechnungen.map((r, i) => dokument(i, 'RECHNUNG', `RE-${i + 1}`, r)));

    it('erinnert ans Abziehen, aber nur, wenn eine Rechnung frei wird', () => {
        expect(hinweis({ zurueckgestellt: true, freiNachKlaerung: true })).toBe('Die Rechnung wird in voller Höhe frei. Zieh die Gutschrift beim Bezahlen selbst ab.');
        expect(hinweis({ zurueckgestellt: true, freiNachKlaerung: true }, { zurueckgestellt: true, freiNachKlaerung: true })).toBe('Die Rechnungen werden in voller Höhe frei. Zieh die Gutschrift beim Bezahlen selbst ab.');
        expect(hinweis({ zurueckgestellt: true, freiNachKlaerung: false })).toBeNull();
        expect(hinweis({ zurueckgestellt: false, freiNachKlaerung: false })).toBeNull();
        expect(hinweis()).toBeNull();
    });
});

describe('rechnungsFolge', () => {
    const folge = (...rechnungen: Partial<NachweisDokument>[]) => rechnungsFolge(rechnungen.map((r, i) => dokument(i, 'RECHNUNG', `RE-${i + 1}`, r)));

    it('sagt vor dem Speichern, was mit der Rechnung passiert', () => {
        expect(folge({ zurueckgestellt: true, freiNachKlaerung: true })).toEqual({ jetzt: 'Die Rechnung RE-1 ist zurückgestellt.', danach: ['Die Rechnung RE-1 wird wieder freigegeben.'] });
        expect(folge({ zurueckgestellt: true, freiNachKlaerung: false }).danach).toEqual(['Die Rechnung RE-1 bleibt zurückgestellt, weil noch etwas anderes offen ist.']);
        expect(folge({ zurueckgestellt: true, freiNachKlaerung: true }, { zurueckgestellt: true, freiNachKlaerung: true })).toEqual({
            jetzt: 'Die Rechnungen RE-1 und RE-2 sind zurückgestellt.', danach: ['Die Rechnungen RE-1 und RE-2 werden wieder freigegeben.'],
        });
        expect(folge({ nummer: null, zurueckgestellt: true, freiNachKlaerung: true }).jetzt).toBe('Die Rechnung ohne Nummer ist zurückgestellt.');
    });

    it('behauptet nichts über Rechnungen, die frei oder nicht zu sehen sind', () => {
        const nichts = { jetzt: null, danach: [] };
        expect(folge({ zurueckgestellt: false, freiNachKlaerung: false })).toEqual(nichts);
        expect(folge({ zurueckgestellt: null })).toEqual(nichts);
        expect(folge()).toEqual(nichts);
        expect(folge({ typ: 'LIEFERSCHEIN' })).toEqual(nichts);
    });
});
