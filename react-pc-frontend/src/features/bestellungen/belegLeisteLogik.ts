/**
 * Reine Hilfsfunktionen für die Beleg-Leiste im Zuordnungsdialog: Eine
 * Bestellung (Kette) kann mehrere Rechnungen und Gutschriften haben. Jede wird
 * für sich zugeordnet; der Dialog springt nach dem Speichern zum nächsten
 * offenen Beleg.
 */

import { parseIsoDatum, type KettenDokumentTyp } from './bestellungenListe';
import { istRechnungsTyp } from './kettenLinieLogik';

export interface LeistenDokument {
    id: number;
    typ: KettenDokumentTyp;
    dokumentNummer: string | null;
    dokumentDatum: string | null;
    eingangsDatum?: string | null;
    betragBrutto: number | null;
    betragNetto?: number | null;
    dateiname: string;
    /** Hat schon Projekt- oder Kostenstellen-Anteile (auch die automatische Standard-Kostenstelle). Fehlt bei älteren Antworten. */
    zugeordnet?: boolean;
    /** Als Lagerbestellung markiert. Fehlt bei älteren Antworten. */
    lagerbestellung?: boolean;
    ausgeblendet?: boolean;
}

export type ZuordnungsStatus = 'offen' | 'zugeordnet' | 'lager' | 'ausgeblendet';

/** Status für die Anzeige; ausgeblendet geht vor Lager, Lager vor zugeordnet. */
export function zuordnungsStatus(dokument: LeistenDokument): ZuordnungsStatus {
    if (dokument.ausgeblendet) return 'ausgeblendet';
    if (dokument.lagerbestellung) return 'lager';
    if (dokument.zugeordnet) return 'zugeordnet';
    return 'offen';
}

/** Offen = Rechnung oder Gutschrift, noch nicht zugeordnet, keine Lagerbestellung, nicht ausgeblendet. */
export function istOffenerBeleg(dokument: LeistenDokument): boolean {
    return istRechnungsTyp(dokument.typ) && zuordnungsStatus(dokument) === 'offen';
}

function datumVon(dokument: LeistenDokument): number | null {
    return (parseIsoDatum(dokument.dokumentDatum) ?? parseIsoDatum(dokument.eingangsDatum))?.getTime() ?? null;
}

/** Erst die Rechnungen, dann die Gutschriften: Sie richten sich nach der Rechnung. Je nach Datum (ohne Datum zuletzt), sonst nach ID. */
export function zuordenbareBelege<T extends LeistenDokument>(dokumente: readonly T[]): T[] {
    return dokumente
        .filter(d => istRechnungsTyp(d.typ))
        .sort((a, b) => {
            if (a.typ !== b.typ) return a.typ === 'RECHNUNG' ? -1 : 1;
            const da = datumVon(a);
            const db = datumVon(b);
            if (da !== db) {
                if (da == null) return 1;
                if (db == null) return -1;
                return da - db;
            }
            return a.id - b.id;
        });
}

export function anzahlOffeneBelege(dokumente: readonly LeistenDokument[]): number {
    return dokumente.filter(istOffenerBeleg).length;
}

/** Womit der Dialog startet: der erste offene Beleg, sonst der erste überhaupt. */
export function startBelegId(belege: readonly LeistenDokument[]): number | null {
    return (belege.find(istOffenerBeleg) ?? belege[0])?.id ?? null;
}

/**
 * Nächster offener Beleg nach dem aktuellen (am Ende geht es vorne weiter);
 * der aktuelle selbst zählt nie. `null` = keiner mehr offen.
 */
export function naechsterOffenerBelegId(belege: readonly LeistenDokument[], aktuelleId: number): number | null {
    const start = belege.findIndex(b => b.id === aktuelleId);
    for (let schritt = 1; schritt <= belege.length; schritt++) {
        const kandidat = belege[(start + schritt + belege.length) % belege.length];
        if (kandidat.id !== aktuelleId && istOffenerBeleg(kandidat)) return kandidat.id;
    }
    return null;
}

/** Gerade gespeicherte Belege sofort als zugeordnet zeigen, ohne auf das Neuladen zu warten. */
export function mitLokalZugeordnet<T extends LeistenDokument>(belege: readonly T[], ids: ReadonlySet<number>): T[] {
    return belege.map(b => (ids.has(b.id) && !b.zugeordnet ? { ...b, zugeordnet: true } : b));
}
