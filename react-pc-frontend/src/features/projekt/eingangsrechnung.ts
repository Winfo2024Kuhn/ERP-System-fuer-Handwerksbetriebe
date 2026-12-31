import type { KettenVerbindung } from '../bestellungen/kettenLinieLogik';

export interface EingangsrechnungAnteil {
    projektId?: number;
    projektName?: string;
    projektNummer?: string;
    kostenstelleId?: number;
    kostenstelleName?: string;
    prozent?: number;
    berechneterBetrag?: number;
    beschreibung?: string;
    zugeordnetVonName?: string;
    zugeordnetAm?: string;
}

/** Ein Beleg der ganzen Lieferanten-Kette zur Eingangsrechnung (alle über Verknüpfungen erreichbaren). */
export interface DokumentKetteRef {
    id: number;
    typ: string;
    dokumentNummer?: string | null;
    dokumentDatum?: string | null;
    betragNetto?: number | null;
    betragBrutto?: number | null;
    /** Eingang im System – Ersatz, wenn kein Belegdatum erkannt wurde. */
    eingangsDatum?: string | null;
    dateiname?: string | null;
    ausgeblendet?: boolean;
    pdfUrl?: string | null;
}

/** Kosten von außen am Projekt: ein Lieferanten-Dokument oder ein Beleg ohne Dokument (Kassenbon). */
export interface Eingangsrechnung {
    /** Nummer des Anteils, nicht der Rechnung. */
    id: number;
    dokumentId?: number | null;
    belegId?: number | null;
    geschaeftsdokumentId?: number | null;
    dokumentNummer?: string | null;
    dateiname?: string | null;
    dokumentDatum?: string | null;
    gesamtbetrag?: number | null;
    prozent?: number | null;
    berechneterBetrag: number;
    beschreibung?: string | null;
    lieferantId?: number | null;
    lieferantName?: string | null;
    /** Fehlt, wenn es keine Datei gibt oder das Recht zum Ansehen fehlt. */
    pdfUrl?: string | null;
    zugeordnetVonName?: string;
    zugeordnetAm?: string;
    alleZuordnungen?: EingangsrechnungAnteil[];
    dokumentenKette?: DokumentKetteRef[];
    /** Verknüpfungen innerhalb der Kette (von = Nachfolger, zu = Vorgänger). */
    dokumentenKetteVerbindungen?: KettenVerbindung[];
}

export const istBeleg = (er: Eingangsrechnung) => er.dokumentId == null && er.belegId != null;

/** Anteile von Belegen und Dokumenten zählen getrennt, dieselbe Nummer kann doppelt vorkommen. */
export const zeilenSchluessel = (er: Eingangsrechnung) => `${istBeleg(er) ? 'beleg' : 'dokument'}-${er.id}`;

const BILDER: Record<string, string> = { jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', webp: 'image/webp', gif: 'image/gif' };

/** Bildart aus dem Dateinamen; `null` heißt: kein Bild, das der Browser zeigt. */
export function bildTyp(dateiname?: string | null): string | null {
    const endung = dateiname?.split('.').pop()?.toLowerCase() ?? '';
    return BILDER[endung] ?? null;
}
