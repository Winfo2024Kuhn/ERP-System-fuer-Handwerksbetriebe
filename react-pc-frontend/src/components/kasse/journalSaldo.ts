import type { BelegKategorie, KassenBewegung } from '../../types';

const KATEGORIE_LABELS: Record<BelegKategorie, string> = {
    UNZUGEORDNET: 'Noch nicht zugeordnet',
    KASSE_EINNAHME: 'Einnahme',
    KASSE_AUSGABE: 'Ausgabe',
    PRIVATENTNAHME: 'Privatentnahme',
    PRIVATEINLAGE: 'Privateinlage',
    BANK: 'Bank',
    KREDITKARTE: 'Kreditkarte',
    SONSTIGER_BELEG: 'Sonstiger Beleg',
};

export interface JournalZeile extends KassenBewegung {
    anzeigeNummer: number | null;
    vorlaeufigeNummer: number;
    einnahme: number | null;
    ausgabe: number | null;
}

/** Handwerker-Sprache fuer Kategorie-Badge und Suche im Journal. */
export function journalKategorieLabel(kategorie: KassenBewegung['kategorie']): string {
    if (kategorie === 'PRIVATEINLAGE') return 'Eigenes Geld eingelegt';
    if (kategorie === 'PRIVATENTNAHME') return 'Geld privat entnommen';
    return KATEGORIE_LABELS[kategorie];
}

/** Nummeriert vor dem Filtern; der laufende Bestand kommt unverändert vom Server. */
export function baueJournal(bewegungen: KassenBewegung[], suche: string): JournalZeile[] {
    const term = suche.trim().toLocaleLowerCase('de-DE');
    return bewegungen.map((bewegung, index) => ({
        ...bewegung,
        anzeigeNummer: bewegung.laufendeNummer ?? null,
        vorlaeufigeNummer: index + 1,
        // Auch Nullbuchungen sichtbar halten, wie bisher auf der Einnahmenseite.
        einnahme: bewegung.betrag >= 0 ? bewegung.betrag : null,
        ausgabe: bewegung.betrag < 0 ? Math.abs(bewegung.betrag) : null,
    })).filter(bewegung => !term || [bewegung.beschreibung, bewegung.lieferantName,
        journalKategorieLabel(bewegung.kategorie), KATEGORIE_LABELS[bewegung.kategorie]].some(text => text?.toLocaleLowerCase('de-DE').includes(term)));
}
