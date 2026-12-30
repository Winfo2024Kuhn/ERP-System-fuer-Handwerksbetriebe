// Aufbau der Seite „Firma“: Reiter oben, je Reiter die Themen im Inhaltsverzeichnis, dazu die Adresse.
import type { FirmaReiter, FirmenPruefFeld, SteuerberaterUnterreiter } from './firmaTypen';

export interface FirmaThemen {
    firma: 'anschrift' | 'kontakt' | 'logo' | 'steuer' | 'bank' | 'mahnverfahren';
    'lohn-stammdaten': 'krankenkassen' | 'sv-saetze' | 'minijob' | 'gewerke';
    unfallversicherung: 'gewerk' | 'beitraege';
    steuerberater: SteuerberaterUnterreiter;
    steuerpruefung: 'pruefpaket' | 'pruefung';
    organigramm: 'uebersicht' | 'positionen';
}

export type FirmaThema = FirmaThemen[FirmaReiter];

/** Reiter mit einem Thema, das zu ihm gehört. */
export type FirmaOrt = { [R in FirmaReiter]: { reiter: R; thema: FirmaThemen[R] } }[FirmaReiter];

export const FIRMA_REITER: readonly { id: FirmaReiter; label: string }[] = [
    { id: 'firma', label: 'Firmendaten' },
    { id: 'lohn-stammdaten', label: 'Lohn-Stammdaten' },
    { id: 'unfallversicherung', label: 'Unfallversicherung' },
    { id: 'steuerberater', label: 'Steuerberater' },
    { id: 'steuerpruefung', label: 'Steuerprüfung' },
    { id: 'organigramm', label: 'Organigramm' },
];

export const FIRMA_THEMEN: { readonly [R in FirmaReiter]: readonly { id: FirmaThemen[R]; label: string }[] } = {
    firma: [
        { id: 'anschrift', label: 'Name und Anschrift' },
        { id: 'kontakt', label: 'Kontakt' },
        { id: 'logo', label: 'Logo und Firmenfarbe' },
        { id: 'steuer', label: 'Steuer' },
        { id: 'bank', label: 'Bankverbindung' },
        { id: 'mahnverfahren', label: 'Mahnverfahren' },
    ],
    'lohn-stammdaten': [
        { id: 'krankenkassen', label: 'Krankenkassen' },
        { id: 'sv-saetze', label: 'SV-Sätze' },
        { id: 'minijob', label: 'Minijob-Grenze' },
        { id: 'gewerke', label: 'Gewerke' },
    ],
    unfallversicherung: [
        { id: 'gewerk', label: 'Gewerk und Satz' },
        { id: 'beitraege', label: 'Beiträge je Jahr' },
    ],
    steuerberater: [
        { id: 'kontakte', label: 'Kontakte' },
        { id: 'lohnabrechnungen', label: 'Lohnabrechnungen im System' },
        { id: 'bwa', label: 'BWA / Auswertungen' },
    ],
    steuerpruefung: [
        { id: 'pruefpaket', label: 'Prüfpaket' },
        { id: 'pruefung', label: 'Auf Manipulation prüfen' },
    ],
    organigramm: [
        { id: 'uebersicht', label: 'Organigramm' },
        { id: 'positionen', label: 'Positionen' },
    ],
};

/** Reiter und Thema aus `?reiter=&unterreiter=`; Unbekanntes fällt auf den ersten Eintrag zurück. */
export function leseFirmaAdresse(parameter: URLSearchParams): FirmaOrt {
    const reiter = FIRMA_REITER.find(r => r.id === parameter.get('reiter'))?.id ?? 'firma';
    const themen: readonly { id: FirmaThema }[] = FIRMA_THEMEN[reiter];
    // Das Thema stammt aus der Liste genau dieses Reiters, das weiß TypeScript hier nicht mehr.
    return { reiter, thema: (themen.find(t => t.id === parameter.get('unterreiter')) ?? themen[0]).id } as FirmaOrt;
}

/** Setzt Reiter und Thema in die Adresse, ohne Thema das erste des Reiters. Andere Angaben bleiben stehen. */
export function schreibeFirmaAdresse(parameter: URLSearchParams, reiter: FirmaReiter, thema: FirmaThema = FIRMA_THEMEN[reiter][0].id): URLSearchParams {
    const neu = new URLSearchParams(parameter);
    neu.delete('reiter');
    neu.delete('unterreiter');
    neu.append('reiter', reiter);
    neu.append('unterreiter', thema);
    return neu;
}

/** Link zu einem Thema der Seite „Firma“, für Verweise von anderen Seiten. */
export const firmaPfad = <R extends FirmaReiter>(reiter: R, thema: FirmaThemen[R]): string =>
    `/firma?${schreibeFirmaAdresse(new URLSearchParams(), reiter, thema).toString()}`;

const FELD_ORT: Record<FirmenPruefFeld, FirmaOrt> = {
    tageBisZahlungserinnerung: { reiter: 'firma', thema: 'mahnverfahren' },
    tageBisErsteMahnung: { reiter: 'firma', thema: 'mahnverfahren' },
    tageBisZweiteMahnung: { reiter: 'firma', thema: 'mahnverfahren' },
    mahnverfahrenNeuesZahlungszielTage: { reiter: 'firma', thema: 'mahnverfahren' },
    bgSatzOverride: { reiter: 'unfallversicherung', thema: 'gewerk' },
    firmenfarbe: { reiter: 'firma', thema: 'logo' },
};

/** Wo ein beim Speichern geprüftes Feld steht, damit die Seite dorthin wechseln kann. */
export const themaZuFeld = (feld: FirmenPruefFeld): FirmaOrt => FELD_ORT[feld];
