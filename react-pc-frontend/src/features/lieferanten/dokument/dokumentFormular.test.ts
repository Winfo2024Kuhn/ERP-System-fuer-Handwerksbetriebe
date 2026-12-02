import { describe, expect, it } from 'vitest';
import type { LieferantDokument, LieferantGeschaeftsdaten } from '../../../types';
import {
    berechne,
    formularAusDokument,
    setzeBezahlt,
    skontoHinweis,
    wechsleBetragArt,
    wechsleMwst,
    type DokumentFormular,
} from './dokumentFormular';
import { pruefeUndBaue } from './dokumentPayload';

const ALLES = { betraege: true, zahlung: true };

function dokument(gd: LieferantGeschaeftsdaten | undefined, typ: LieferantDokument['typ'] = 'RECHNUNG'): LieferantDokument {
    return {
        id: 42,
        typ,
        originalDateiname: 'rechnung.pdf',
        uploadDatum: '2026-09-03T10:00:00',
        geschaeftsdaten: gd,
        projektAnteile: [],
        verknuepfteDokumente: [],
    };
}

/** Rechnung wie die ADAC-Vignette: gemischte MwSt, per PayPal bezahlt. */
const VIGNETTE: LieferantGeschaeftsdaten = {
    dokumentNummer: '0008882419',
    dokumentDatum: '2026-09-02',
    betragNetto: 29.51,
    betragBrutto: 35.9,
    mwstSatz: 0.19,
    bezahlt: true,
    bezahltAm: '2026-09-02',
    bereitsGezahlt: true,
    zahlungsart: 'PAYPAL',
    tatsaechlichGezahlt: 35.9,
};

function standard(overrides: Partial<DokumentFormular> = {}): DokumentFormular {
    return { ...formularAusDokument(dokument({ dokumentDatum: '2026-09-02' })), ...overrides };
}

describe('formularAusDokument', () => {
    it('wählt bei gemischter MwSt „gemischt“ und füllt Netto und Brutto', () => {
        const f = formularAusDokument(dokument(VIGNETTE));
        expect(f.mwst).toBe('gemischt');
        expect(f.netto).toBe('29,51');
        expect(f.brutto).toBe('35,9');
        expect(f.zahlungsart).toBe('PAYPAL');
        expect(f.bezahlt).toBe(true);
        expect(f.gezahltAbweichend).toBe(false);
    });

    it('nimmt bei festem Satz den Bruttobetrag als einzige Eingabe', () => {
        const f = formularAusDokument(dokument({ betragNetto: 100, betragBrutto: 119, mwstSatz: 0.19 }));
        expect(f.mwst).toBe('19');
        expect(f.betragArt).toBe('brutto');
        expect(f.betrag).toBe('119');
    });

    it('nimmt Netto, wenn nur Netto bekannt ist', () => {
        const f = formularAusDokument(dokument({ betragNetto: 100, mwstSatz: 0.07 }));
        expect(f.mwst).toBe('7');
        expect(f.betragArt).toBe('netto');
        expect(f.betrag).toBe('100');
    });

    it('übernimmt das Zahlungsziel in Tagen, sonst aus Zahlungsziel minus Rechnungsdatum', () => {
        expect(formularAusDokument(dokument({ nettoTage: 30, dokumentDatum: '2026-09-02' })).zahlbarTage).toBe('30');
        expect(formularAusDokument(dokument({ dokumentDatum: '2026-09-02', zahlungsziel: '2026-09-16' })).zahlbarTage).toBe('14');
        expect(formularAusDokument(dokument({ zahlungsziel: '2026-09-16' })).zahlbarTage).toBe('');
    });

    it('übernimmt Skonto und erkennt einen abweichend gezahlten Betrag', () => {
        const f = formularAusDokument(dokument({
            betragNetto: 100, betragBrutto: 119, skontoProzent: 2, skontoTage: 14,
            bezahlt: true, mitSkonto: true, tatsaechlichGezahlt: 100,
        }));
        expect(f.skontoProzent).toBe('2');
        expect(f.skontoTage).toBe('14');
        expect(f.mitSkonto).toBe(true);
        expect(f.gezahltAbweichend).toBe(true);
        expect(f.gezahltBetrag).toBe('100');
    });

    it('kommt ohne Geschäftsdaten mit leeren Feldern aus', () => {
        const f = formularAusDokument(dokument(undefined));
        expect(f).toMatchObject({ mwst: '19', betragArt: 'brutto', betrag: '', zahlbarTage: '', bezahlt: false, zahlungsart: '' });
    });
});

describe('wechsleMwst und wechsleBetragArt', () => {
    it('übernimmt beim Wechsel auf „gemischt“ die berechneten Netto- und Bruttobeträge', () => {
        const f = wechsleMwst(standard({ mwst: '19', betragArt: 'brutto', betrag: '119' }), 'gemischt');
        expect(f).toMatchObject({ mwst: 'gemischt', netto: '100', brutto: '119' });
    });

    it('übernimmt beim Wechsel von „gemischt“ auf einen festen Satz den Bruttobetrag', () => {
        const f = wechsleMwst(standard({ mwst: 'gemischt', netto: '29,51', brutto: '35,9' }), '19');
        expect(f).toMatchObject({ mwst: '19', betragArt: 'brutto', betrag: '35,9' });
    });

    it('behält den eingegebenen Betrag beim Wechsel zwischen festen Sätzen', () => {
        expect(wechsleMwst(standard({ mwst: '19', betrag: '50' }), '7')).toMatchObject({ mwst: '7', betrag: '50' });
    });

    it('rechnet beim Umschalten Netto/Brutto den Betrag um, damit dieselbe Rechnung stehen bleibt', () => {
        const f = wechsleBetragArt(standard({ mwst: '19', betragArt: 'brutto', betrag: '119' }), 'netto');
        expect(f).toMatchObject({ betragArt: 'netto', betrag: '100' });
    });
});

describe('setzeBezahlt', () => {
    it('belegt „Bezahlt am“ mit heute vor, wenn noch leer', () => {
        expect(setzeBezahlt(standard(), true, '2026-12-02')).toMatchObject({ bezahlt: true, bezahltAm: '2026-12-02' });
        expect(setzeBezahlt(standard({ bezahltAm: '2026-09-05' }), true, '2026-12-02').bezahltAm).toBe('2026-09-05');
    });

    it('lässt das Datum beim Entfernen des Hakens stehen', () => {
        expect(setzeBezahlt(standard({ bezahlt: true, bezahltAm: '2026-09-05' }), false, '2026-12-02'))
            .toMatchObject({ bezahlt: false, bezahltAm: '2026-09-05' });
    });
});

describe('berechne', () => {
    it('zeigt bei festem Satz Netto, Brutto und MwSt aus dem einen Betrag', () => {
        expect(berechne(standard({ mwst: '19', betragArt: 'brutto', betrag: '35,90' }))).toMatchObject({ netto: 30.17, brutto: 35.9, mwst: 5.73 });
    });

    it('rechnet bei „gemischt“ die MwSt als Differenz', () => {
        expect(berechne(standard({ mwst: 'gemischt', netto: '29,51', brutto: '35,90' }))).toMatchObject({ netto: 29.51, brutto: 35.9, mwst: 6.39 });
    });

    it('rechnet Zahlungsziel, Skonto und gezahlten Betrag', () => {
        const b = berechne(standard({ betrag: '35,90', zahlbarTage: '30', skontoProzent: '2', skontoTage: '14', bezahlt: true, mitSkonto: true }));
        expect(b.zahlungsziel).toBe('2026-10-02');
        expect(b.skonto).toEqual({ betrag: 0.72, bis: '2026-09-16' });
        expect(b.gezahlt).toBe(35.18);
    });

    it('nimmt den abweichend eingetragenen Betrag als gezahlt', () => {
        expect(berechne(standard({ betrag: '35,90', bezahlt: true, gezahltAbweichend: true, gezahltBetrag: '30' })).gezahlt).toBe(30);
    });

    it('bleibt bei halbfertigen Eingaben ruhig', () => {
        expect(berechne(standard({ betrag: '35,', zahlbarTage: 'x' }))).toMatchObject({ netto: null, brutto: null, mwst: null, zahlungsziel: null });
    });
});

describe('pruefeUndBaue', () => {
    it('baut die Daten für den Server: Netto, Brutto und Satz als Bruchteil', () => {
        const ergebnis = pruefeUndBaue(standard({ dokumentNummer: 'RE-1', betrag: '119', zahlbarTage: '30' }), ALLES);
        expect(ergebnis.ok).toBe(true);
        if (!ergebnis.ok) return;
        expect(ergebnis.payload).toMatchObject({
            typ: 'RECHNUNG',
            geschaeftsdaten: {
                dokumentNummer: 'RE-1',
                betragNetto: 100,
                betragBrutto: 119,
                mwstSatz: 0.19,
                nettoTage: 30,
                zahlungsziel: '2026-10-02',
                skontoProzent: null,
                skontoTage: null,
                bezahlt: false,
                mitSkonto: false,
            },
        });
    });

    it('schickt bei „gemischt“ keinen Satz mit', () => {
        const ergebnis = pruefeUndBaue(formularAusDokument(dokument(VIGNETTE)), ALLES);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({
            betragNetto: 29.51, betragBrutto: 35.9, mwstSatz: null,
            bezahlt: true, bezahltAm: '2026-09-02', zahlungsart: 'PAYPAL', tatsaechlichGezahlt: 35.9,
        });
    });

    it('rechnet den gezahlten Betrag mit Skonto selbst aus', () => {
        const ergebnis = pruefeUndBaue(standard({ betrag: '119', zahlbarTage: '30', skontoProzent: '2', skontoTage: '14', bezahlt: true, bezahltAm: '2026-09-10', mitSkonto: true }), ALLES);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ skontoProzent: 2, skontoTage: 14, mitSkonto: true, tatsaechlichGezahlt: 116.62 });
    });

    it('schickt „mit Skonto“ nicht ohne Skonto und nicht ohne Haken „bezahlt“', () => {
        const ohneSkonto = pruefeUndBaue(standard({ betrag: '119', bezahlt: true, mitSkonto: true }), ALLES);
        expect(ohneSkonto.ok && ohneSkonto.payload.geschaeftsdaten.mitSkonto).toBe(false);
        const offen = pruefeUndBaue(standard({ betrag: '119', skontoProzent: '2', skontoTage: '14', mitSkonto: true }), ALLES);
        expect(offen.ok && offen.payload.geschaeftsdaten).toMatchObject({ mitSkonto: false, tatsaechlichGezahlt: null });
    });

    it('lässt Zahlungsdaten bei Belegen ohne Zahlung weg', () => {
        const ergebnis = pruefeUndBaue(standard({ typ: 'LIEFERSCHEIN', zahlbarTage: '30', bezahlt: true }), { betraege: false, zahlung: false });
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({
            betragNetto: null, betragBrutto: null, mwstSatz: null, nettoTage: null, zahlungsziel: null, bezahlt: null,
        });
    });

    it('meldet halbfertige Beträge am Feld', () => {
        expect(pruefeUndBaue(standard({ betrag: '35,' }), ALLES)).toMatchObject({ ok: false, feld: 'betrag' });
        expect(pruefeUndBaue(standard({ mwst: 'gemischt', netto: '29,51', brutto: '' }), ALLES))
            .toMatchObject({ ok: false, feld: 'brutto', meldung: 'Bei gemischter MwSt bitte Netto und Brutto eintragen.' });
    });

    it('prüft Zahlungsziel und Skonto', () => {
        expect(pruefeUndBaue(standard({ zahlbarTage: '400' }), ALLES)).toMatchObject({ ok: false, feld: 'zahlbarTage' });
        expect(pruefeUndBaue(standard({ skontoProzent: '2' }), ALLES))
            .toMatchObject({ ok: false, feld: 'skontoTage', meldung: 'Bitte Skonto in Prozent und Tagen eintragen.' });
        expect(pruefeUndBaue(standard({ zahlbarTage: '10', skontoProzent: '2', skontoTage: '14' }), ALLES))
            .toMatchObject({ ok: false, feld: 'skontoTage', meldung: 'Die Skonto-Frist darf nicht länger sein als das Zahlungsziel.' });
        expect(pruefeUndBaue(standard({ skontoProzent: '100', skontoTage: '14' }), ALLES)).toMatchObject({ ok: false, feld: 'skontoProzent' });
    });

    it('verlangt einen gezahlten Betrag, wenn „Betrag weicht ab“ gewählt ist', () => {
        expect(pruefeUndBaue(standard({ betrag: '119', bezahlt: true, gezahltAbweichend: true, gezahltBetrag: '' }), ALLES))
            .toMatchObject({ ok: false, feld: 'gezahltBetrag' });
    });

    it('prüft Felder ausgeblendeter Abschnitte nicht', () => {
        expect(pruefeUndBaue(standard({ betrag: '35,', zahlbarTage: '400' }), { betraege: false, zahlung: false }).ok).toBe(true);
    });

    it('schickt bei Rechnungen das Flag „Zahlungsangaben vollständig“ und geleerte Felder als null', () => {
        const ergebnis = pruefeUndBaue(formularAusDokument(dokument({
            dokumentDatum: '2026-09-02', betragNetto: 100, betragBrutto: 119, skontoProzent: 2, skontoTage: 14, nettoTage: 30,
        })), ALLES);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten.zahlungsangabenVollstaendig).toBe(true);

        const geleert = pruefeUndBaue({ ...formularAusDokument(dokument({ dokumentDatum: '2026-09-02', skontoProzent: 2, skontoTage: 14, nettoTage: 30 })), skontoProzent: '', skontoTage: '', zahlbarTage: '' }, ALLES);
        expect(geleert.ok && geleert.payload.geschaeftsdaten).toMatchObject({
            zahlungsangabenVollstaendig: true, skontoProzent: null, skontoTage: null, nettoTage: null, zahlungsziel: null,
        });
    });

    it('lässt das Flag bei Belegen ohne Zahlungsabschnitt weg, damit dort nichts gelöscht wird', () => {
        const ergebnis = pruefeUndBaue(standard({ typ: 'ANGEBOT' }), { betraege: true, zahlung: false });
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten.zahlungsangabenVollstaendig).toBe(false);
    });
});

describe('gespeicherte Angaben bleiben, solange nichts angefasst wird', () => {
    const daten = (gd: LieferantGeschaeftsdaten) => pruefeUndBaue(formularAusDokument(dokument(gd)), ALLES);

    it('(a) behält ein Zahlungsziel ohne Rechnungsdatum und ohne Tage und zeigt es an', () => {
        const f = formularAusDokument(dokument({ zahlungsziel: '2026-09-16' }));
        expect(berechne(f).zahlungsziel).toBe('2026-09-16');
        const ergebnis = daten({ zahlungsziel: '2026-09-16' });
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-09-16', nettoTage: null });
    });

    it('(b) behält ein Zahlungsziel vor dem Rechnungsdatum', () => {
        const ergebnis = daten({ dokumentDatum: '2026-09-02', zahlungsziel: '2026-08-01' });
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten.zahlungsziel).toBe('2026-08-01');
    });

    it('(c) behält Zahlungsziel und Tage, auch wenn sie nicht zusammenpassen, bis eins davon geändert wird', () => {
        const gd = { dokumentDatum: '2026-09-02', nettoTage: 30, zahlungsziel: '2026-09-20' };
        const unveraendert = daten(gd);
        expect(unveraendert.ok && unveraendert.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-09-20', nettoTage: 30 });

        const neueTage = pruefeUndBaue({ ...formularAusDokument(dokument(gd)), zahlbarTage: '14' }, ALLES);
        expect(neueTage.ok && neueTage.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-09-16', nettoTage: 14 });

        const neuesDatum = pruefeUndBaue({ ...formularAusDokument(dokument(gd)), dokumentDatum: '2026-09-10' }, ALLES);
        expect(neuesDatum.ok && neuesDatum.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-10-10', nettoTage: 30 });
    });

    it('(d) blockiert nicht, wenn das gespeicherte Zahlungsziel über 365 Tage hinausgeht', () => {
        const gd = { dokumentDatum: '2025-01-01', zahlungsziel: '2026-09-01' };
        expect(formularAusDokument(dokument(gd)).zahlbarTage).toBe('');
        const ergebnis = daten(gd);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten.zahlungsziel).toBe('2026-09-01');
        expect(daten({ dokumentDatum: '2026-09-02', nettoTage: 400 }).ok).toBe(true);
    });

    it('sendet Netto und Brutto unverändert, solange Betrag und Satz unberührt sind', () => {
        const gd = { betragNetto: 100, betragBrutto: 119.01, mwstSatz: 0.19 };
        const ergebnis = daten(gd);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ betragNetto: 100, betragBrutto: 119.01, mwstSatz: 0.19 });

        const geaendert = pruefeUndBaue({ ...formularAusDokument(dokument(gd)), betrag: '119' }, ALLES);
        expect(geaendert.ok && geaendert.payload.geschaeftsdaten).toMatchObject({ betragNetto: 100, betragBrutto: 119 });
    });

    it('reicht Skonto-Prozent ohne Tage aus Altdaten durch und meldet es schon beim Öffnen', () => {
        const gd = { dokumentDatum: '2026-09-02', skontoProzent: 2 };
        const f = formularAusDokument(dokument(gd));
        expect(skontoHinweis(f)).toBe('Skonto-Tage fehlen. Bitte ergänzen oder das Skonto leeren.');
        const ergebnis = daten(gd);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ skontoProzent: 2, skontoTage: null });

        expect(pruefeUndBaue({ ...f, skontoProzent: '3' }, ALLES)).toMatchObject({ ok: false, feld: 'skontoTage' });
        expect(skontoHinweis(formularAusDokument(dokument({ skontoProzent: 2, skontoTage: 14 })))).toBeNull();
    });

    it('behält das Zahlungsziel, wenn nur das Rechnungsdatum nachgetragen wird', () => {
        const f = { ...formularAusDokument(dokument({ zahlungsziel: '2026-09-16' })), dokumentDatum: '2026-09-02' };
        expect(berechne(f).zahlungsziel).toBe('2026-09-16');
        const ergebnis = pruefeUndBaue(f, ALLES);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-09-16', nettoTage: null });
    });

    it('behält ein weit entferntes Zahlungsziel, wenn nur das Rechnungsdatum geändert wird', () => {
        const f = { ...formularAusDokument(dokument({ dokumentDatum: '2025-01-01', zahlungsziel: '2026-09-01' })), dokumentDatum: '2025-02-01' };
        const ergebnis = pruefeUndBaue(f, ALLES);
        expect(ergebnis.ok && ergebnis.payload.geschaeftsdaten).toMatchObject({ zahlungsziel: '2026-09-01', nettoTage: null });
    });
});
