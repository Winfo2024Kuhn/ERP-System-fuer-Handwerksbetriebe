import { describe, expect, it } from 'vitest';
import type { OffenerPosten } from '../../../types';
import { beurteileZahlung, erwarteZahlung, hatZahlung, istDurchGutschriftErledigt, pruefeZahltag, startEntwurf } from './kundenzahlung';

const rechnung: OffenerPosten = {
    id: 7, rechnungsnummer: 'RE-2026-001', rechnungsdatum: '2027-01-02', rechnungsbetrag: 1190, offenerBetrag: 1190,
    bezahlt: false, mahnung: false,
    skontoProzent: 2, skontoTage: 10, skontoFrist: '2027-01-12', betragMitSkonto: 1166.2,
};
const ohneSkonto: OffenerPosten = { ...rechnung, skontoProzent: null, skontoTage: null, skontoFrist: null, betragMitSkonto: null };

describe('erwarteZahlung', () => {
    it('zieht das Skonto bis einschließlich letztem Tag ab', () => {
        expect(erwarteZahlung(rechnung, '2027-01-12')).toMatchObject({ betrag: 1166.2, offen: 1190, skontoGilt: true, skonto: { prozent: 2, betrag: 23.8, frist: '2027-01-12' } });
    });

    it('verlangt am Tag danach den vollen Betrag', () => {
        expect(erwarteZahlung(rechnung, '2027-01-13')).toMatchObject({ betrag: 1190, skontoGilt: false });
    });

    it('nimmt ohne Skonto den offenen Betrag nach Gutschrift', () => {
        expect(erwarteZahlung({ ...ohneSkonto, offenerBetrag: 1071, gutgeschrieben: 119 }, '2027-01-12')).toMatchObject({ betrag: 1071, skonto: null });
    });

    it('kennt ohne Betrag und ohne Datum keinen Skonto-Betrag', () => {
        expect(erwarteZahlung({ ...rechnung, offenerBetrag: null, rechnungsbetrag: undefined }, '2027-01-12').betrag).toBeNull();
        expect(erwarteZahlung(rechnung, '').skontoGilt).toBe(false);
    });
});

describe('beurteileZahlung', () => {
    const inFrist = erwarteZahlung(rechnung, '2027-01-11');
    const danach = erwarteZahlung(rechnung, '2027-01-13');

    it('deckt den Abzug durch Skonto, auch mit einem Cent Unterschied', () => {
        expect(beurteileZahlung(inFrist, 1166.2)).toMatchObject({ fehlt: 0, mehrAlsOffen: false });
        expect(beurteileZahlung(inFrist, 1166.19)).toMatchObject({ fehlt: 0, mehrAlsOffen: false });
    });

    it('nennt den fehlenden Betrag, wenn das Skonto ihn nicht deckt', () => {
        expect(beurteileZahlung(inFrist, 1166.18)).toMatchObject({ fehlt: 23.82, mehrAlsOffen: false });
        expect(beurteileZahlung(danach, 1166.2)).toMatchObject({ fehlt: 23.8, mehrAlsOffen: false });
    });

    it('erkennt mehr Geld als offen', () => {
        expect(beurteileZahlung(danach, 1195)).toMatchObject({ fehlt: 0, mehrAlsOffen: true });
    });

    it('nennt, was in der Frist mehr kam, als mit Skonto nötig war', () => {
        expect(beurteileZahlung(inFrist, 1190).mehrAlsMitSkonto).toBe(23.8);
        expect(beurteileZahlung(inFrist, 1166.2).mehrAlsMitSkonto).toBe(0);
        expect(beurteileZahlung(danach, 1190).mehrAlsMitSkonto).toBe(0);
        // Mehr als der offene Betrag hat seinen eigenen Hinweis.
        expect(beurteileZahlung(inFrist, 1195).mehrAlsMitSkonto).toBe(0);
    });
});

it('prüft den Tag des Geldeingangs wie der Server', () => {
    expect(pruefeZahltag('', '2027-01-02', '2027-01-20')).toBe('Trag ein, wann das Geld gekommen ist.');
    expect(pruefeZahltag('2027-01-21', '2027-01-02', '2027-01-20')).toBe('Das Datum liegt in der Zukunft.');
    expect(pruefeZahltag('2027-01-01', '2027-01-02', '2027-01-20')).toBe('Das Datum liegt vor dem Rechnungsdatum.');
    expect(pruefeZahltag('2027-01-02', '2027-01-02', '2027-01-20')).toBeNull();
    expect(pruefeZahltag('2026-01-02', undefined, '2027-01-20')).toBeNull();
    // Aus der Kasse gespeichert: unverändert darf es bleiben, ein anderes frühes Datum nicht.
    expect(pruefeZahltag('2026-12-30', '2027-01-02', '2027-01-20', '2026-12-30')).toBeNull();
    expect(pruefeZahltag('2026-12-31', '2027-01-02', '2027-01-20', '2026-12-30')).toBe('Das Datum liegt vor dem Rechnungsdatum.');
});

describe('startEntwurf', () => {
    it('beginnt beim Haken mit heute und dem erwarteten Betrag', () => {
        expect(startEntwurf(rechnung, '2027-01-11')).toEqual({ bezahltAm: '2027-01-11', eigenerBetrag: null, restErlassen: false });
    });

    it('lässt das Betragsfeld zu, wenn der gespeicherte Betrag dem berechneten entspricht', () => {
        const bezahlt = { ...rechnung, bezahlt: true, bezahltAm: '2027-01-10', gezahltBrutto: 1166.2 };
        expect(startEntwurf(bezahlt, '2027-01-20')).toEqual({ bezahltAm: '2027-01-10', eigenerBetrag: null, restErlassen: false });
    });

    it('öffnet es bei Abweichung und merkt sich den erlassenen Rest', () => {
        const bezahlt = { ...rechnung, bezahlt: true, bezahltAm: '2027-01-15', gezahltBrutto: 1166.2, abzugArt: 'NACHLASS' as const };
        expect(startEntwurf(bezahlt, '2027-01-20')).toEqual({ bezahltAm: '2027-01-15', eigenerBetrag: '1166,20', restErlassen: true });
    });

    it('rät bei unbekanntem Datum nicht', () => {
        expect(startEntwurf({ ...rechnung, bezahlt: true, bezahltAm: null }, '2027-01-20').bezahltAm).toBe('');
    });
});

it('unterscheidet Zahlung und volle Gutschrift', () => {
    expect(hatZahlung({ ...rechnung, bezahlt: true, bezahltAm: null, gezahltBrutto: null })).toBe(false);
    expect(hatZahlung({ ...rechnung, bezahlt: true, bezahltAm: '2027-01-10' })).toBe(true);
    expect(istDurchGutschriftErledigt({ ...rechnung, offenerBetrag: 0, gutgeschrieben: 1190 })).toBe(true);
    expect(istDurchGutschriftErledigt(rechnung)).toBe(false);
});
