// Krankenkassen, SV-Sätze und Gewerke unter Firma → Lohn-Stammdaten (/api/lohn-stammdaten).

export interface Krankenkasse {
    id?: number;
    name: string;
    kuerzel?: string;
    zusatzbeitragProzent: number;
    aktiv?: boolean;
    gueltigAb?: string;
    bemerkung?: string;
}

export interface SvSatz {
    id?: number;
    satzTyp: string;
    prozent: number;
    gueltigAb: string;
    beschreibung?: string;
}

export interface Gewerk {
    id?: number;
    name: string;
    bgName: string;
    bgSatzProzent: number;
    aktiv?: boolean;
    bemerkung?: string;
}

/** Formularstand: der Prozentwert steht als Eingabetext mit Dezimalkomma im Feld. */
export type AlsEntwurf<T, Feld extends keyof T> = Omit<T, Feld> & Record<Feld, string>;

export const SV_SATZ_TYPEN = [
    { value: 'KV_GESAMT', label: 'Krankenversicherung (gesamt)' },
    { value: 'PV_GESAMT', label: 'Pflegeversicherung (gesamt)' },
    { value: 'PV_KINDERLOS_AN_ZUSCHLAG', label: 'PV-Zuschlag für Kinderlose (nur AN)' },
    { value: 'RV_GESAMT', label: 'Rentenversicherung (gesamt)' },
    { value: 'AV_GESAMT', label: 'Arbeitslosenversicherung (gesamt)' },
    { value: 'MINIJOB_AG_KV', label: 'Minijob: KV-Pauschale (AG)' },
    { value: 'MINIJOB_AG_RV', label: 'Minijob: RV-Pauschale (AG)' },
    { value: 'MINIJOB_AG_PAUSCHALSTEUER', label: 'Minijob: Pauschalsteuer (AG)' },
    { value: 'U1_UMLAGE', label: 'Umlage U1 (Krankheit)' },
    { value: 'U2_UMLAGE', label: 'Umlage U2 (Mutterschaft)' },
    { value: 'INSOLVENZGELDUMLAGE', label: 'Insolvenzgeldumlage' },
];

export const satzTypText = (typ: string): string => SV_SATZ_TYPEN.find(t => t.value === typ)?.label ?? typ;

/** Beitragssatz mit mindestens zwei Nachkommastellen, z. B. „14,60 %“. */
export const beitragssatzText = (prozent: number): string =>
    `${Number(prozent).toLocaleString('de-DE', { minimumFractionDigits: 2 })}\u00a0%`;
