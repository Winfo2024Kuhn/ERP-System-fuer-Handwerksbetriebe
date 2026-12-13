/** Typen der Seite „Bedarf“ (offene Bestellpositionen je Lieferant). */

/** Eine offene Bestellposition aus `GET /api/bestellungen/offen`. */
export interface Bestellung {
    id: number;
    artikelId: number;
    externeArtikelnummer?: string;
    produktname?: string;
    produkttext?: string;
    werkstoffName?: string;
    kategorieName?: string;
    rootKategorieId?: number;
    rootKategorieName?: string;
    stueckzahl: number;
    menge?: number;
    einheit?: string;
    projektId?: number;
    projektName?: string;
    projektNummer?: string;
    kundenName?: string;
    lieferantName?: string;
    lieferantId?: number;
    bestellt: boolean;
    bestelltAm?: string;
    kommentar?: string;
    kilogramm?: number;
    gesamtKilogramm?: number;
    schnittForm?: string;
    anschnittWinkelLinks?: string;
    anschnittWinkelRechts?: string;
}

/** Alle offenen Positionen eines Lieferanten. */
export interface LieferantGruppe {
    lieferantId: number | null;
    lieferantName: string;
    items: Bestellung[];
}

/** Zusätzlicher Anhang im Bestell-Dialog; Vorschau-Adresse nur bei Bild und PDF. */
export interface BestellAnhang {
    /** Eindeutig je Dialog, auch bei gleichem Dateinamen (Schlüssel in der Liste). */
    id: number;
    file: File;
    previewUrl?: string;
}
