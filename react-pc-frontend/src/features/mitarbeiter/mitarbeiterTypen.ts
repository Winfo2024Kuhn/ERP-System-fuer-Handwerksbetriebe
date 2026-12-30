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
    /** Letzter Arbeitstag; am Tag danach stellt der Server auf nicht aktiv. */
    austrittsdatum?: string | null;
    /** Aufgabe im Betrieb (Firma, Organigramm, Positionen). */
    positionId?: number | null;
    positionName?: string | null;
    aktiv: boolean;
    abteilungIds: number[] | null;  // N:M - Multiple abteilungen
    abteilungNames: string | null;  // Komma-separiert
    /** Es gibt einen Anmelde-Code für die Handy-App; den Code selbst holt erst der QR-Dialog. */
    hatAnmeldeCode: boolean;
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
    /** `null` bei von Hand nachgetragenen Abrechnungen ohne PDF. */
    originalDateiname: string | null;
    downloadUrl: string | null;
    bruttolohn: number | null;
    nettolohn: number | null;
    importDatum: string;
    /** z. B. `NEU`, `IMPORTIERT`; `VON_HAND` = von Hand nachgetragen. */
    status: string;
    /** `false` ohne PDF; dann ist auch `downloadUrl` null. */
    hatPdf: boolean;
    /** Wie oft Bruttolohn oder PDF schon geändert wurden (frühere Fassungen); fehlt bei älteren Antworten. */
    anzahlFassungen?: number;
}

/** Ein früherer Stand einer Lohnabrechnung, gespeichert beim Ändern (`GET /api/lohnabrechnungen/{id}/fassungen`). */
export interface LohnFassung {
    id: number;
    ersetztAm: string;
    ersetztVon: string | null;
    bruttolohn: number | null;
    nettolohn: number | null;
    originalDateiname: string | null;
    hatPdf: boolean;
    downloadUrl: string | null;
}

export type MitarbeiterReiterId = 'dokumente' | 'notizen' | 'lohnabrechnungen' | 'stundenlohn';
