/** Datenmodell der mobilen Kalenderseite: Rohdaten der API und das vereinheitlichte Anzeigemodell. */

export interface Teilnehmer {
    id: number
    name: string
}

/** `ANFRAGE_FRIST` = Antwortfrist zu einer Website-Anfrage, vom Server angelegt. */
export type KalenderEintragArt = 'TERMIN' | 'ANFRAGE_FRIST'

/** Kalendereintrag, wie ihn /api/kalender/mobile liefert. */
export interface KalenderEintrag {
    id: number
    /** Fehlt bei älteren Servern; dann ist es ein normaler Termin. */
    art?: KalenderEintragArt
    /** Zeitpunkt, an dem die Antwortfrist erledigt wurde (ISO), sonst null. */
    erledigtAm?: string | null
    titel: string
    beschreibung: string | null
    datum: string
    startZeit: string | null
    endeZeit: string | null
    ganztaegig: boolean
    farbe: string | null
    projektId: number | null
    projektName: string | null
    kundeId: number | null
    kundeName: string | null
    lieferantId: number | null
    lieferantName: string | null
    anfrageId: number | null
    anfrageBetreff: string | null
    /** Nur Antwortfristen: Eingang der Anfrage (YYYY-MM-DD). */
    anfrageEingangAm?: string | null
    erstellerId: number | null
    erstellerName: string | null
    teilnehmer: Teilnehmer[]
}

/**
 * „ABWESEND" liefert der Server statt „KRANKHEIT", wenn der Betrachter weder Admin noch
 * Geschäftsführung ist und der Eintrag nicht sein eigener ist (Datenschutz, Issue #268).
 */
export type AbwesenheitTyp = 'URLAUB' | 'KRANKHEIT' | 'ABWESEND' | 'FORTBILDUNG' | 'ZEITAUSGLEICH'

/** Team-Abwesenheit, wie sie /api/abwesenheit/team liefert. */
export interface TeamAbwesenheit {
    id: number
    datum: string
    typ: AbwesenheitTyp
    stunden: number
    mitarbeiterId: number
    mitarbeiterName: string
}

/** Gesetzlicher Feiertag, wie ihn /api/zeiterfassung/feiertage liefert. */
export interface Feiertag {
    datum: string
    bezeichnung: string
}

/** Geburtstag, wie ihn /api/kalender/mobile/geburtstage liefert: ohne Alter und ohne Geburtsjahr. */
export interface Geburtstag {
    /** Tag im abgefragten Jahr (`YYYY-MM-DD`). */
    datum: string
    art: 'MITARBEITER' | 'KUNDE' | 'KUNDE_ANSPRECHPARTNER' | 'LIEFERANT_ANSPRECHPARTNER'
    name: string
    firma: string | null
    mitarbeiterId: number | null
    kundeId: number | null
    lieferantId: number | null
}

/** Art eines Eintrags – bestimmt Farbe, Beschriftung und Icon. */
export type EintragArt = AbwesenheitTyp | 'FEIERTAG' | 'TERMIN' | 'ANFRAGE_FRIST' | 'GEBURTSTAG'

export const EINTRAG_ARTEN: Record<EintragArt, { farbe: string; label: string }> = {
    URLAUB: { farbe: '#0ea5e9', label: 'Urlaub' },
    KRANKHEIT: { farbe: '#64748b', label: 'Krankheit' },
    ABWESEND: { farbe: '#64748b', label: 'Abwesend' },
    FORTBILDUNG: { farbe: '#10b981', label: 'Fortbildung' },
    ZEITAUSGLEICH: { farbe: '#f59e0b', label: 'Zeitausgleich' },
    FEIERTAG: { farbe: '#f43f5e', label: 'Feiertag' },
    TERMIN: { farbe: '#7c3aed', label: 'Termin' },
    ANFRAGE_FRIST: { farbe: '#d946ef', label: 'Website-Anfrage' },
    GEBURTSTAG: { farbe: '#6366f1', label: 'Geburtstag' },
}

/** Reihenfolge der Legende und der Sortierung innerhalb eines Tages. */
export const EINTRAG_ART_REIHENFOLGE: EintragArt[] = [
    'FEIERTAG', 'GEBURTSTAG', 'URLAUB', 'KRANKHEIT', 'ABWESEND', 'FORTBILDUNG', 'ZEITAUSGLEICH', 'ANFRAGE_FRIST', 'TERMIN',
]

export type VerknuepfungArt = 'projekt' | 'kunde' | 'lieferant' | 'anfrage'

export interface Verknuepfung {
    art: VerknuepfungArt
    id: number
    name: string
}

/**
 * Vereinheitlichtes Anzeigemodell: Termine, Team-Abwesenheiten und Feiertage
 * sehen für Raster, Listen und Sheet gleich aus.
 */
export interface KalenderTermin {
    /** Eindeutig über alle Quellen hinweg, z. B. `t-12`, `a-5`, `f-2026-10-03`. */
    key: string
    /** API-ID bei echten Terminen (für Deep-Links), sonst null. */
    terminId: number | null
    art: EintragArt
    titel: string
    /** Kurze Einordnung unter dem Titel, z. B. „Urlaub“ oder der Projektname. */
    untertitel: string
    datum: string
    startZeit: string | null
    endeZeit: string | null
    ganztaegig: boolean
    farbe: string
    beschreibung: string | null
    erstellerName: string | null
    teilnehmer: Teilnehmer[]
    verknuepfungen: Verknuepfung[]
    /** Nur Antwortfristen: schon erledigt (durchgestrichen, blass). */
    erledigt?: boolean
    /** Nur Antwortfristen: wann erledigt (ISO-Zeitpunkt), sonst null. */
    erledigtAm?: string | null
    /** Nur Antwortfristen: die Anfrage hinter dem Eintrag (Link „Anfrage öffnen“). */
    anfrageId?: number | null
    /** Nur Antwortfristen: Kunde, Bauvorhaben und Eingang der Anfrage. */
    frist?: { kunde: string | null; bauvorhaben: string | null; eingangAm: string | null } | null
    /** Nur Geburtstage: wer Geburtstag hat. */
    person?: { name: string; firma: string | null } | null
}

/** Sichtbarer Datumsbereich (beide Grenzen inklusive, ISO-Datum). */
export interface Bereich {
    von: string
    bis: string
}
