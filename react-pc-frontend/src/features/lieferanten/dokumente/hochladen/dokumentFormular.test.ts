import { describe, expect, it } from 'vitest';
import {
    andereBestellnummer, fehlendeAngaben, formularAus, istGeaendert, pruefeFormular, zuMetadaten, type AnalyzeResponse,
} from './dokumentFormular';
import { gelesen } from './hochladenTestdaten';

const KONTO = { iban: 'DE02120300000000202051', bic: 'BYLADEM1001', kontoinhaber: 'Max Mustermann', quelle: 'KI' as const };

describe('formularAus', () => {
    it('belegt die Felder mit deutschem Komma vor', () => {
        expect(formularAus(gelesen({ betragBrutto: 1234.5, betragNetto: 0, skontoProzent: 2.5, skontoTage: 0, nettoTage: 30 }))).toMatchObject({
            dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01',
            betragBrutto: '1234,50', betragNetto: '0,00', skontoProzent: '2,5', skontoTage: '0', nettoTage: '30',
        });
    });

    it('erfindet kein Datum und nimmt „bezahlt“ nie still an', () => {
        expect(formularAus(null)).toMatchObject({ dokumentDatum: '', dokumentNummer: '', betragBrutto: '', bereitsGezahlt: false });
        expect(formularAus(gelesen({ dokumentDatum: null, bereitsGezahlt: null }))).toMatchObject({ dokumentDatum: '', bereitsGezahlt: false });
        expect(formularAus(gelesen({ bereitsGezahlt: true })).bereitsGezahlt).toBe(true);
    });

    it('bei einer Bestellung hat deren Nummer Vorrang und die Art ist immer Rechnung', () => {
        const analyse = gelesen({ dokumentTyp: 'LIEFERSCHEIN', bestellnummer: 'B-99' });
        expect(formularAus(analyse, { bestellnummer: 'B-12' })).toMatchObject({ dokumentTyp: 'RECHNUNG', bestellnummer: 'B-12' });
        expect(formularAus(analyse, { bestellnummer: null })).toMatchObject({ bestellnummer: 'B-99' });
    });

    it('nennt eine andere Bestellnummer auf der Rechnung, aber nicht bei anderer Schreibweise', () => {
        expect(andereBestellnummer(gelesen({ bestellnummer: 'B-99' }), 'B-12')).toBe('B-99');
        expect(andereBestellnummer(gelesen({ bestellnummer: ' b 12' }), 'B-12')).toBeNull();
        expect(andereBestellnummer(gelesen({ bestellnummer: 'B-99' }), null)).toBeNull();
        expect(andereBestellnummer(null, 'B-12')).toBeNull();
    });
});

describe('fehlendeAngaben', () => {
    it('nennt Nummer, Datum und Brutto, beim Lieferschein keinen Betrag', () => {
        const leer = formularAus(null);
        expect(fehlendeAngaben(leer)).toEqual(['dokumentNummer', 'dokumentDatum', 'betragBrutto']);
        expect(fehlendeAngaben({ ...leer, dokumentTyp: 'LIEFERSCHEIN' })).toEqual(['dokumentNummer', 'dokumentDatum']);
        expect(fehlendeAngaben(formularAus(gelesen()))).toEqual([]);
    });
});

describe('pruefeFormular und zuMetadaten', () => {
    it('versteht Tausenderpunkte, Komma und 0 und schickt das Bankkonto unverändert mit', () => {
        const f = { ...formularAus(gelesen()), betragBrutto: '1.234,56', betragNetto: '0', skontoTage: '0', skontoProzent: '2,5', bestellnummer: '  ' };
        expect(pruefeFormular(f)).toEqual({});
        expect(zuMetadaten(f, KONTO)).toEqual({
            dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01', betragBrutto: 1234.56, betragNetto: 0,
            zahlungsziel: null, bestellnummer: null, referenzNummer: null, skontoTage: 0, skontoProzent: 2.5, nettoTage: null,
            bereitsGezahlt: false, zahlungsart: null, bankkonto: KONTO, mwstSatz: 0.19, liefertermin: null,
        });
        expect(zuMetadaten(f, undefined).bankkonto).toBeNull();
    });

    it('zeigt den MwSt-Satz in Prozent und schickt ihn als Anteil; leer bleibt leer, 0 bleibt 0', () => {
        const satz = (mwstSatz: number | null) => formularAus(gelesen({ mwstSatz }));
        expect([0.19, 0.07, 0, 0.055, null].map((s) => satz(s).mwstSatz)).toEqual(['19', '7', '0', '5,5', '']);
        expect([0.19, 0.07, 0, 0.055, null].map((s) => zuMetadaten(satz(s), null).mwstSatz)).toEqual([0.19, 0.07, 0, 0.055, null]);
        expect(pruefeFormular({ ...satz(null), mwstSatz: '190' }).mwstSatz).toMatch(/MwSt-Satz/);
    });

    it('schickt Liefertermin und MwSt-Satz nur, wenn das Feld bei dieser Art zu sehen ist', () => {
        const ab = formularAus(gelesen({ dokumentTyp: 'AUFTRAGSBESTAETIGUNG', liefertermin: '2026-11-20' }));
        expect(zuMetadaten(ab, null)).toMatchObject({ liefertermin: '2026-11-20', mwstSatz: null });
        expect(zuMetadaten({ ...ab, dokumentTyp: 'LIEFERSCHEIN' }, null)).toMatchObject({ liefertermin: '2026-11-20', mwstSatz: null });
        expect(zuMetadaten({ ...ab, dokumentTyp: 'GUTSCHRIFT' }, null)).toMatchObject({ liefertermin: null, mwstSatz: 0.19 });
        // Ein unsichtbarer Fehler darf das Speichern nicht sperren.
        expect(pruefeFormular({ ...ab, mwstSatz: 'x' })).toEqual({});
    });

    it('meldet unlesbare Zahlen am Feld', () => {
        const f = { ...formularAus(gelesen()), betragBrutto: '12x', betragNetto: '1,234', skontoTage: '2,5', skontoProzent: '120' };
        expect(Object.keys(pruefeFormular(f)).sort()).toEqual(['betragBrutto', 'betragNetto', 'skontoProzent', 'skontoTage']);
        expect(pruefeFormular(f).betragBrutto).toMatch(/Betrag brutto/);
    });

    it('meldet ein unveränderter Tausenderpunkt an falscher Stelle als Fehler', () => {
        expect(pruefeFormular({ ...formularAus(gelesen()), betragBrutto: '12.34' }).betragBrutto).toBeTruthy();
    });
});

it('erkennt eigene Eingaben', () => {
    const start = formularAus(gelesen() as AnalyzeResponse);
    expect(istGeaendert(start, { ...start })).toBe(false);
    expect(istGeaendert(start, { ...start, bereitsGezahlt: true })).toBe(true);
});
