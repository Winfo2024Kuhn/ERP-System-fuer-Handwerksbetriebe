import type { Beschaeftigungsart } from '../../components/mitarbeiter/BeschaeftigungsWizard';
import { validateDecimalInput } from '../../lib/numberInput';
import { lohnartOderStandard, pruefeLohnart, type Lohnart } from './lohnartEntwurf';
import { pruefeProduktiveStunden } from './produktiveStunden';

/**
 * Lohnfelder des Mitarbeiters. Nur wer das Lohn-Recht hat, sieht und ändert sie; der Server
 * liefert sie anderen leer. Deshalb schickt das Formular sie ohne Lohn-Recht
 * gar nicht mit, damit leere Felder nie wie „löschen“ aussehen.
 */
export const LOHN_FELDER = [
    'stundenlohn', 'festerMonatslohn', 'monatslohnAktuell', 'kalkulatorischerLohnMonat', 'geldwertVorteilMonat',
    'produktiveStundenProWoche', 'lohnart', 'keineVerkaufbarenStunden',
] as const;

type LohnFeld = typeof LOHN_FELDER[number];

export function ohneLohnFelder<T extends object>(daten: T): Omit<T, LohnFeld> {
    const rest = { ...daten } as Record<string, unknown>;
    for (const feld of LOHN_FELDER) delete rest[feld];
    return rest as Omit<T, LohnFeld>;
}

/** Entwürfe der Lohnfelder, wie sie im Formular stehen. */
export interface LohnEntwurf {
    istGeschaeftsfuehrer?: boolean | null;
    beschaeftigungsart?: Beschaeftigungsart | null;
    lohnart?: Lohnart | null;
    stundenlohn?: string;
    festerMonatslohn?: string;
    kalkulatorischerLohnMonat?: string;
    geldwertVorteilMonat?: string;
    produktiveStundenProWoche?: string;
    keineVerkaufbarenStunden?: boolean | null;
}

export interface LohnWerte {
    lohnart: Lohnart;
    festerMonatslohn: number | null;
    stundenlohn: number | null;
    kalkulatorischerLohnMonat: number | null;
    geldwertVorteilMonat: number | null;
    produktiveStundenProWoche: number | null;
    keineVerkaufbarenStunden: boolean;
}

/** Prüft alle Lohnfelder vor dem Speichern (nur mit Lohn-Recht) und wandelt sie in Zahlen um. */
export function lohnWerteFuerSpeichern(e: LohnEntwurf): { ok: true; werte: LohnWerte } | { ok: false; meldung: string } {
    const geschaeftsfuehrer = !!e.istGeschaeftsfuehrer;
    const lohn = pruefeLohnart({
        lohnart: lohnartOderStandard(e.lohnart), festerMonatslohn: e.festerMonatslohn ?? '',
        beschaeftigungsart: e.beschaeftigungsart, istGeschaeftsfuehrer: geschaeftsfuehrer,
    });
    if (!lohn.ok) return lohn;
    const zahlen: [keyof LohnWerte, string | undefined, string, boolean][] = [
        ['stundenlohn', e.stundenlohn, 'Stundenlohn', false],
        ['kalkulatorischerLohnMonat', e.kalkulatorischerLohnMonat, 'Wunschlohn pro Monat', geschaeftsfuehrer],
        ['geldwertVorteilMonat', e.geldwertVorteilMonat, 'Privatanteile pro Monat', false],
    ];
    const werte: Partial<Record<keyof LohnWerte, number | null>> = {};
    for (const [feld, entwurf, label, required] of zahlen) {
        const geprueft = validateDecimalInput(entwurf ?? '', { label, required, min: 0 });
        if (!geprueft.valid) return { ok: false, meldung: geprueft.message };
        werte[feld] = geprueft.value;
    }
    const produktiv = pruefeProduktiveStunden(geschaeftsfuehrer ? e.produktiveStundenProWoche ?? '' : '');
    if (!produktiv.gueltig) return { ok: false, meldung: produktiv.meldung };
    return {
        ok: true,
        werte: {
            ...lohn.werte,
            stundenlohn: werte.stundenlohn ?? null,
            kalkulatorischerLohnMonat: werte.kalkulatorischerLohnMonat ?? null,
            geldwertVorteilMonat: werte.geldwertVorteilMonat ?? null,
            produktiveStundenProWoche: produktiv.wert,
            keineVerkaufbarenStunden: !!e.keineVerkaufbarenStunden,
        },
    };
}
