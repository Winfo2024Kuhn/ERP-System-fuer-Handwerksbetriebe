import { formatDecimalInput, ohneTausenderpunkte, validateDecimalInput, type DecimalRules } from '../../../../lib/numberInput';
import type { RechnungsBankkonto } from '../rechnungsBankkonto';

/** Was der Server auf einer Datei gelesen hat (`/dokumente/analyze`). */
export interface AnalyzeResponse {
    dokumentTyp: string;
    dokumentNummer: string | null;
    dokumentDatum: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    /** Als Anteil: 0.19 für 19 %. */
    mwstSatz: number | null;
    liefertermin: string | null;
    zahlungsziel: string | null;
    bestellnummer: string | null;
    referenzNummer: string | null;
    skontoTage: number | null;
    skontoProzent: number | null;
    nettoTage: number | null;
    /** `null` = nicht erkannt. */
    bereitsGezahlt: boolean | null;
    zahlungsart: string | null;
    aiConfidence: number | null;
    /** „KI“, „ZUGFeRD“, „XML“ oder „KEINE“ (nichts gelesen). */
    analyseQuelle: string | null;
    bankkonto?: RechnungsBankkonto | null;
}

/** Ein gelesenes Dokument; eine Sammel-PDF liefert mehrere, je mit ihren eigenen Seiten. */
export interface GelesenerEintrag {
    pageRange: string;
    analyzeResponse: AnalyzeResponse;
    splitPdfBase64: string | null;
}

/** Die Felder im Fenster, so wie sie getippt sind. */
export interface DokumentFormular {
    dokumentTyp: string;
    dokumentNummer: string;
    dokumentDatum: string;
    betragNetto: string;
    betragBrutto: string;
    /** In Prozent, so wie er auf der Rechnung steht. */
    mwstSatz: string;
    liefertermin: string;
    zahlungsziel: string;
    bestellnummer: string;
    referenzNummer: string;
    skontoTage: string;
    skontoProzent: string;
    nettoTage: string;
    bereitsGezahlt: boolean;
    zahlungsart: string;
}

/** Teil `metadata` beim Speichern. */
export interface DokumentMetadaten {
    dokumentTyp: string;
    dokumentNummer: string | null;
    dokumentDatum: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    /** Als Anteil: 0.19 für 19 %. */
    mwstSatz: number | null;
    liefertermin: string | null;
    zahlungsziel: string | null;
    bestellnummer: string | null;
    referenzNummer: string | null;
    skontoTage: number | null;
    skontoProzent: number | null;
    nettoTage: number | null;
    bereitsGezahlt: boolean;
    zahlungsart: string | null;
    bankkonto: RechnungsBankkonto | null;
}

type ZahlFeld = 'betragNetto' | 'betragBrutto' | 'mwstSatz' | 'skontoTage' | 'skontoProzent' | 'nettoTage';
export type FeldFehler = Partial<Record<ZahlFeld, string>>;
export type WichtigesFeld = 'dokumentNummer' | 'dokumentDatum' | 'betragBrutto';

/** Art eines Dokuments, auf dem kein Gesamtbetrag zu erwarten ist. */
const OHNE_BETRAG = ['LIEFERSCHEIN', 'WERKSTOFFZEUGNIS', 'SONSTIG'];

/** Welche Felder es nur bei manchen Arten gibt, wie im Dialog „Dokument bearbeiten“. Unsichtbares wird nicht gespeichert. */
export const zeigtMwstSatz = (typ: string) => typ === 'RECHNUNG' || typ === 'GUTSCHRIFT';
export const zeigtLiefertermin = (typ: string) => typ === 'AUFTRAGSBESTAETIGUNG' || typ === 'LIEFERSCHEIN';

const ZAHLEN: Record<ZahlFeld, DecimalRules & { stellen: number }> = {
    betragBrutto: { label: 'Betrag brutto', stellen: 2 },
    betragNetto: { label: 'Betrag netto', stellen: 2 },
    mwstSatz: { label: 'MwSt-Satz', min: 0, max: 99, stellen: 2 },
    skontoTage: { label: 'Skonto-Tage', integer: true, min: 0, max: 365, stellen: 0 },
    skontoProzent: { label: 'Skonto', min: 0, max: 100, stellen: 2 },
    nettoTage: { label: 'Tage ohne Abzug', integer: true, min: 0, max: 365, stellen: 0 },
};
const ZAHL_FELDER = Object.keys(ZAHLEN) as ZahlFeld[];

const betragText = (wert: number | null) => wert === null || wert === undefined ? '' : wert.toLocaleString('de-DE', { useGrouping: false, minimumFractionDigits: 2, maximumFractionDigits: 2 });
const zahlText = (wert: number | null) => wert === null || wert === undefined ? '' : formatDecimalInput(wert);

/** 0.19 → 19, ohne Rundungsreste der Kommazahl; und zurück. */
const prozent = (anteil: number | null) => anteil === null ? null : Math.round(anteil * 10_000) / 100;
const anteil = (satz: number | null) => satz === null ? null : Math.round(satz * 100) / 10_000;

/** Aus Bestellung oder Lieferschein bekannt; `bestellnummer` hat Vorrang vor der gelesenen. */
export interface BestellVorgabe { bestellnummer: string | null }

/** Felder aus dem Gelesenen. Was nicht erkannt wurde, bleibt leer: kein Datum von heute, kein Haken bei „bezahlt“. */
export function formularAus(analyse: AnalyzeResponse | null, bestellung?: BestellVorgabe): DokumentFormular {
    return {
        dokumentTyp: bestellung ? 'RECHNUNG' : analyse?.dokumentTyp || 'RECHNUNG',
        dokumentNummer: analyse?.dokumentNummer ?? '',
        dokumentDatum: analyse?.dokumentDatum ?? '',
        betragNetto: betragText(analyse?.betragNetto ?? null),
        betragBrutto: betragText(analyse?.betragBrutto ?? null),
        mwstSatz: zahlText(prozent(analyse?.mwstSatz ?? null)),
        liefertermin: analyse?.liefertermin ?? '',
        zahlungsziel: analyse?.zahlungsziel ?? '',
        bestellnummer: bestellung?.bestellnummer || (analyse?.bestellnummer ?? ''),
        referenzNummer: analyse?.referenzNummer ?? '',
        skontoTage: zahlText(analyse?.skontoTage ?? null),
        skontoProzent: zahlText(analyse?.skontoProzent ?? null),
        nettoTage: zahlText(analyse?.nettoTage ?? null),
        bereitsGezahlt: analyse?.bereitsGezahlt === true,
        zahlungsart: analyse?.zahlungsart ?? '',
    };
}

const vergleichbar = (nummer: string) => nummer.toLocaleLowerCase('de-DE').replace(/[\s\-_/.]/g, '');

/** Bestellnummer auf der Rechnung, wenn sie nicht zur Bestellung passt; sonst `null`. */
export function andereBestellnummer(analyse: AnalyzeResponse | null, erwartet: string | null | undefined): string | null {
    const gelesen = analyse?.bestellnummer?.trim();
    if (!gelesen || !erwartet?.trim() || vergleichbar(gelesen) === vergleichbar(erwartet)) return null;
    return gelesen;
}

/** Wichtige Felder, die noch leer sind. */
export function fehlendeAngaben(f: DokumentFormular): WichtigesFeld[] {
    const wichtig: WichtigesFeld[] = ['dokumentNummer', 'dokumentDatum', 'betragBrutto'];
    return wichtig.filter((feld) => !f[feld].trim() && (feld !== 'betragBrutto' || !OHNE_BETRAG.includes(f.dokumentTyp)));
}

const entwurf = (f: DokumentFormular, feld: ZahlFeld) => ohneTausenderpunkte(f[feld]);

/** Fehler je Zahlenfeld; leer = alles lesbar. */
export function pruefeFormular(f: DokumentFormular): FeldFehler {
    const fehler: FeldFehler = {};
    for (const feld of ZAHL_FELDER) {
        if (feld === 'mwstSatz' && !zeigtMwstSatz(f.dokumentTyp)) continue;
        const { stellen, ...regeln } = ZAHLEN[feld];
        const text = entwurf(f, feld);
        const ergebnis = validateDecimalInput(text, regeln);
        if (!ergebnis.valid) fehler[feld] = ergebnis.message;
        else if (!regeln.integer && (text.split(',')[1] ?? '').replace(/0+$/, '').length > stellen) fehler[feld] = `${regeln.label}: Bitte höchstens ${stellen} Nachkommastellen eingeben.`;
    }
    return fehler;
}

/** Genau das, was im Fenster steht. Nur nach {@link pruefeFormular} ohne Fehler aufrufen. */
export function zuMetadaten(f: DokumentFormular, bankkonto: RechnungsBankkonto | null | undefined): DokumentMetadaten {
    const zahl = (feld: ZahlFeld) => {
        const ergebnis = validateDecimalInput(entwurf(f, feld), ZAHLEN[feld]);
        return ergebnis.valid ? ergebnis.value : null;
    };
    const text = (wert: string) => wert.trim() || null;
    return {
        dokumentTyp: f.dokumentTyp,
        dokumentNummer: text(f.dokumentNummer),
        dokumentDatum: text(f.dokumentDatum),
        betragNetto: zahl('betragNetto'),
        betragBrutto: zahl('betragBrutto'),
        mwstSatz: zeigtMwstSatz(f.dokumentTyp) ? anteil(zahl('mwstSatz')) : null,
        liefertermin: zeigtLiefertermin(f.dokumentTyp) ? text(f.liefertermin) : null,
        zahlungsziel: text(f.zahlungsziel),
        bestellnummer: text(f.bestellnummer),
        referenzNummer: text(f.referenzNummer),
        skontoTage: zahl('skontoTage'),
        skontoProzent: zahl('skontoProzent'),
        nettoTage: zahl('nettoTage'),
        bereitsGezahlt: f.bereitsGezahlt,
        zahlungsart: text(f.zahlungsart),
        bankkonto: bankkonto ?? null,
    };
}

export const istGeaendert = (start: DokumentFormular, f: DokumentFormular) =>
    (Object.keys(start) as (keyof DokumentFormular)[]).some((feld) => start[feld] !== f[feld]);
