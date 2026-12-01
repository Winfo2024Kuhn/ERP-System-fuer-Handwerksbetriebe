import type { Beschaeftigungsart } from '../../components/mitarbeiter/BeschaeftigungsWizard';
import type { Lohnart } from './lohnartEntwurf';

/** Gemeinsame Typen der Seite „Mitarbeiter“ (`pages/MitarbeiterEditor.tsx`). */

export const MITARBEITER_API = '/api/mitarbeiter';

export type { Abteilung } from '../../types';

export interface Mitarbeiter {
    id: number;
    vorname: string;
    nachname: string;
    strasse: string | null;
    plz: string | null;
    ort: string | null;
    email: string | null;
    telefon: string | null;
    festnetz: string | null;
    qualifikation: string | null;
    stundenlohn: number | null;
    geburtstag: string | null;
    eintrittsdatum: string | null;
    aktiv: boolean;
    abteilungIds: number[] | null;  // N:M - Multiple abteilungen
    abteilungNames: string | null;  // Komma-separiert
    loginToken: string | null;
    jahresUrlaub: number | null;
    beschaeftigungsart?: Beschaeftigungsart | null;
    beschaeftigungsartLabel?: string | null;
    krankenkasseId?: number | null;
    krankenkasseName?: string | null;
    kinderlos?: boolean | null;
    istGeschaeftsfuehrer?: boolean | null;
    kalkulatorischerLohnMonat?: number | null;
    geldwertVorteilMonat?: number | null;
    fuehrtZeitkonto?: boolean | null;
    lohnart?: Lohnart | null;
    festerMonatslohn?: number | null;
    keineVerkaufbarenStunden?: boolean | null;
    /** Nur beim Geschäftsführer: produktive Stunden pro Woche für den Stundensatz-Rechner. */
    produktiveStundenProWoche?: number | null;
    /** Nur in der Antwort: wirksamer Monatslohn im laufenden Monat. */
    monatslohnAktuell?: number | null;
}

export interface MitarbeiterDokument {
    id: number;
    originalDateiname: string;
    dateityp: string;
    dateigroesse: number;
    uploadDatum: string;
    dokumentGruppe: string;
    url?: string;
}

export interface MitarbeiterNotiz {
    id: number;
    inhalt: string;
    erstelltAm: string;
    mitarbeiterId: number;
}

export interface Lohnabrechnung {
    id: number;
    mitarbeiterId: number;
    mitarbeiterName: string;
    steuerberaterId: number | null;
    steuerberaterName: string | null;
    jahr: number;
    monat: number;
    originalDateiname: string;
    downloadUrl: string;
    bruttolohn: number | null;
    nettolohn: number | null;
    importDatum: string;
    status: string;
}

export type MitarbeiterReiterId = 'dokumente' | 'notizen' | 'lohnabrechnungen' | 'stundenlohn';
