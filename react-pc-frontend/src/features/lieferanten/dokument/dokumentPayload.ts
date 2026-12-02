/**
 * Prüfen und Bauen der Daten für `PUT /api/lieferant-dokumente/{id}` aus dem Formular
 * „Dokument bearbeiten“. Reine Funktionen ohne React.
 */
import type { LieferantDokumentTyp } from '../../../types';
import { validateDecimalInput, type DecimalRules } from '../../../lib/numberInput';
import { gezahlterBetrag } from './zahlungRechnung';
import { angefasst, berechne, ganzeTage, zahl, type DokumentFormular, type FormularFeld, type FormularSicht } from './dokumentFormular';

export interface DokumentPayload {
    typ: LieferantDokumentTyp;
    geschaeftsdaten: {
        dokumentNummer: string | null;
        dokumentDatum: string | null;
        liefertermin: string | null;
        referenzNummer: string | null;
        bestellnummer: string | null;
        betragNetto: number | null;
        betragBrutto: number | null;
        mwstSatz: number | null;
        nettoTage: number | null;
        zahlungsziel: string | null;
        skontoProzent: number | null;
        skontoTage: number | null;
        bezahlt: boolean | null;
        bezahltAm: string | null;
        zahlungsart: string | null;
        mitSkonto: boolean | null;
        tatsaechlichGezahlt: number | null;
        /**
         * `true`: Das Backend übernimmt Zahlungsziel, Tage, Skonto, Zahlungsart, Bezahlt am,
         * gezahlten Betrag, „mit Skonto“ und MwSt-Satz 1:1, `null` löscht. Nur bei Belegen mit
         * Zahlungsabschnitt, sonst würden dort nie gezeigte Angaben gelöscht.
         */
        zahlungsangabenVollstaendig: boolean;
    };
}

type Pruefung = { ok: true; payload: DokumentPayload } | { ok: false; feld: FormularFeld; meldung: string };

/** Prüft die sichtbaren Felder und baut die Daten für `PUT /api/lieferant-dokumente/{id}`. */
export function pruefeUndBaue(f: DokumentFormular, sicht: FormularSicht): Pruefung {
    const fehler = (feld: FormularFeld, meldung: string): Pruefung => ({ ok: false, feld, meldung });
    const pruefe = (feld: FormularFeld, regeln: DecimalRules) => {
        const ergebnis = validateDecimalInput(String(f[feld]), regeln);
        return ergebnis.valid ? null : fehler(feld, ergebnis.message);
    };

    if (sicht.betraege) {
        if (f.mwst === 'gemischt') {
            const fehlerNetto = pruefe('netto', { label: 'Netto' });
            if (fehlerNetto) return fehlerNetto;
            const fehlerBrutto = pruefe('brutto', { label: 'Brutto' });
            if (fehlerBrutto) return fehlerBrutto;
            if (!f.netto.trim() !== !f.brutto.trim()) {
                return fehler(f.netto.trim() ? 'brutto' : 'netto', 'Bei gemischter MwSt bitte Netto und Brutto eintragen.');
            }
        } else {
            const fehlerBetrag = pruefe('betrag', { label: 'Betrag' });
            if (fehlerBetrag) return fehlerBetrag;
        }
    }

    if (sicht.zahlung) {
        // Geprüft wird nur, was der Nutzer angefasst hat; Altdaten gehen unverändert zurück.
        const skontoAngefasst = angefasst(f, 'skontoProzent', 'skontoTage');
        const pruefungen: [FormularFeld, DecimalRules, boolean][] = [
            ['zahlbarTage', { label: 'Zahlungsziel in Tagen', integer: true, min: 0, max: 365 }, angefasst(f, 'zahlbarTage')],
            ['skontoProzent', { label: 'Skonto in Prozent', min: 0, max: 99.99 }, skontoAngefasst],
            ['skontoTage', { label: 'Skonto-Frist in Tagen', integer: true, min: 0, max: 365 }, skontoAngefasst],
        ];
        for (const [feld, regeln, pruefen] of pruefungen) {
            const fehlerFeld = pruefen ? pruefe(feld, regeln) : null;
            if (fehlerFeld) return fehlerFeld;
        }
        if (skontoAngefasst && !f.skontoProzent.trim() !== !f.skontoTage.trim()) {
            return fehler(f.skontoProzent.trim() ? 'skontoTage' : 'skontoProzent', 'Bitte Skonto in Prozent und Tagen eintragen.');
        }
        const tage = ganzeTage(f.zahlbarTage);
        const skontoTage = ganzeTage(f.skontoTage);
        if ((skontoAngefasst || angefasst(f, 'zahlbarTage')) && tage != null && skontoTage != null && skontoTage > tage) {
            return fehler('skontoTage', 'Die Skonto-Frist darf nicht länger sein als das Zahlungsziel.');
        }
        if (f.bezahlt && f.gezahltAbweichend) {
            const fehlerGezahlt = pruefe('gezahltBetrag', { label: 'den gezahlten Betrag', required: true });
            if (fehlerGezahlt) return fehlerGezahlt;
        }
    }

    const b = berechne(f);
    const mitSkonto = sicht.zahlung && f.bezahlt && f.mitSkonto && zahl(f.skontoProzent) != null;
    return {
        ok: true,
        payload: {
            typ: f.typ,
            geschaeftsdaten: {
                dokumentNummer: f.dokumentNummer.trim() || null,
                dokumentDatum: f.dokumentDatum || null,
                liefertermin: f.liefertermin || null,
                referenzNummer: f.referenzNummer.trim() || null,
                bestellnummer: f.bestellnummer.trim() || null,
                betragNetto: sicht.betraege ? b.netto : null,
                betragBrutto: sicht.betraege ? b.brutto : null,
                mwstSatz: sicht.betraege && f.mwst !== 'gemischt' ? Number(f.mwst) / 100 : null,
                nettoTage: sicht.zahlung ? (angefasst(f, 'zahlbarTage') ? ganzeTage(f.zahlbarTage) : f.ausgang.nettoTage) : null,
                zahlungsziel: sicht.zahlung ? b.zahlungsziel : null,
                skontoProzent: sicht.zahlung ? zahl(f.skontoProzent) : null,
                skontoTage: sicht.zahlung ? ganzeTage(f.skontoTage) : null,
                bezahlt: sicht.zahlung ? f.bezahlt : null,
                bezahltAm: sicht.zahlung && f.bezahlt ? f.bezahltAm || null : null,
                zahlungsart: sicht.zahlung ? f.zahlungsart || null : null,
                mitSkonto: sicht.zahlung ? mitSkonto : null,
                tatsaechlichGezahlt: sicht.zahlung && f.bezahlt
                    ? (f.gezahltAbweichend ? b.gezahlt : gezahlterBetrag(b.brutto, zahl(f.skontoProzent), mitSkonto))
                    : null,
                zahlungsangabenVollstaendig: sicht.zahlung && sicht.betraege,
            },
        },
    };
}
