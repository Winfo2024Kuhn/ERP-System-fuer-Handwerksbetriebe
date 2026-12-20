import type { Artikel } from "../../../types";
import { artikelBezeichnung } from "../artikelBezeichnung";

/** Seitengroesse der Artikelverwaltung - Standard, solange nichts anderes gefordert ist. */
export const STANDARD_SEITENGROESSE = 12;
export const SORT_STANDARD = "produktname";

export type Sortierrichtung = "asc" | "desc";

/**
 * Wie die Zeile im Auswahl-Betrieb (mit `onZeilenKlick`) angesagt wird.
 * `umschalten`: Mehrfachauswahl, der Klick waehlt an oder ab ("… an- oder abwählen").
 * `auswaehlen`: Einzelauswahl, der Klick waehlt genau diesen Artikel ("… auswählen").
 */
export type ZeilenBeschriftung = "umschalten" | "auswaehlen";

/** Auswahlmoeglichkeit eines technischen Merkmals samt Klartext und Erklaerung. */
export interface Merkmalsoption {
    wert: string;
    name: string;
    erklaerung?: string;
}

export interface FilterOptionen {
    herstellverfahren: Merkmalsoption[];
    fertigungszustand: Merkmalsoption[];
}

/** Ausgangslage der Suche - zugleich das Ziel von "Filter zuruecksetzen". */
export const LEERE_FILTER = {
    q: "",
    lieferant: "",
    produktlinie: "",
    werkstoff: "",
    kategorieId: 0,
    kategorieName: "",
    // Technische Merkmale: fuer Anwender greifbarer als die Norm.
    herstellverfahren: "",
    fertigungszustand: "",
    verzinkbar: "",
    pulverbeschichtbar: "",
};
export type Filterzustand = typeof LEERE_FILTER;
export type FilterSchluessel = keyof Filterzustand;

/**
 * Suche aus der Adresszeile lesen.
 *
 * Filter, Sortierung und Seite stehen in der URL, nicht nur im Komponenten-State:
 * Oeffnet man einen Artikel und kommt zurueck, wird die Liste neu aufgebaut - ohne
 * die URL waere die muehsam eingegrenzte Suche dann weg. Nebeneffekt: Eine
 * gefilterte Liste laesst sich als Link weitergeben.
 */
export const filterAusUrl = (params: URLSearchParams): Filterzustand => ({
    q: params.get("q") ?? "",
    lieferant: params.get("lieferant") ?? "",
    produktlinie: params.get("produktlinie") ?? "",
    werkstoff: params.get("werkstoff") ?? "",
    kategorieId: Number(params.get("kategorieId")) || 0,
    kategorieName: params.get("kategorieName") ?? "",
    herstellverfahren: params.get("herstellverfahren") ?? "",
    fertigungszustand: params.get("fertigungszustand") ?? "",
    verzinkbar: params.get("verzinkbar") ?? "",
    pulverbeschichtbar: params.get("pulverbeschichtbar") ?? "",
});

/** Nur belegte Werte wandern in die URL - Standardwerte wuerden sie nur zumuellen. */
export const urlAusFilter = (
    filter: Filterzustand,
    page: number,
    sortColumn: string,
    sortDirection: string,
): URLSearchParams => {
    const params = new URLSearchParams();
    for (const [schluessel, wert] of Object.entries(filter)) {
        if (wert !== "" && wert !== 0) params.set(schluessel, String(wert));
    }
    if (page > 0) params.set("page", String(page));
    if (sortColumn !== SORT_STANDARD) params.set("sort", sortColumn);
    if (sortDirection !== "asc") params.set("dir", sortDirection);
    return params;
};

/** Filter, die an den Server gehen. Der Kategoriename ist nur Anzeige. */
const SERVER_FILTER: FilterSchluessel[] = [
    "q", "lieferant", "produktlinie", "werkstoff", "kategorieId",
    "herstellverfahren", "fertigungszustand", "verzinkbar", "pulverbeschichtbar",
];

/** Parameter fuer `GET /api/artikel`: eine Seite samt Sortierung und belegten Filtern. */
export const listenAbfrage = ({ filter, seite, groesse, sortierung, richtung, nurMitLieferantenpreis }: {
    filter: Filterzustand;
    seite: number;
    groesse: number;
    sortierung: string;
    richtung: Sortierrichtung;
    nurMitLieferantenpreis: boolean;
}): URLSearchParams => {
    const params = new URLSearchParams();
    params.set("page", String(seite));
    params.set("size", String(groesse));
    params.set("sort", sortierung);
    params.set("dir", richtung);
    if (nurMitLieferantenpreis) params.set("nurMitLieferantenpreis", "true");
    for (const schluessel of SERVER_FILTER) {
        const wert = filter[schluessel];
        if (wert) params.set(schluessel, String(wert));
    }
    return params;
};

/** Zeile unter der Liste: Laden, keine Treffer oder der gezeigte Ausschnitt. */
export const statusText = ({ laedt, gesamt, seite, groesse, anzahl }: {
    laedt: boolean;
    gesamt: number;
    seite: number;
    groesse: number;
    anzahl: number;
}): string => {
    if (laedt) return "Artikel werden geladen...";
    if (gesamt === 0) return "Keine Artikel gefunden.";
    const start = seite * groesse + 1;
    const ende = Math.min(start + anzahl - 1, gesamt);
    return `Zeige ${start}-${ende} von ${gesamt} Artikeln`;
};

export const formatKg = (val?: number) => val
    ? new Intl.NumberFormat("de-DE", { minimumFractionDigits: 3, maximumFractionDigits: 3 }).format(val)
    : "";

/** Verrechnungseinheit kommt je nach Endpunkt als Text oder als Objekt. */
export const einheitText = (einheit?: string | { name: string; anzeigename?: string }) => {
    if (!einheit) return "";
    return typeof einheit === "object" ? (einheit.anzeigename || einheit.name) : einheit;
};

/**
 * Ansage der Zeile. Ohne Auswahl-Betrieb ist sie ein Link auf die Detailseite.
 * Mit Auswahl-Betrieb navigiert sie nirgendwohin: Bei Mehrfachauswahl heisst es
 * "an- oder abwählen" (unterscheidet sich so von der Checkbox der Zeilenaktion),
 * bei Einzelauswahl "auswählen".
 */
export const zeilenBeschriftungText = (
    artikel: Artikel,
    auswahlBetrieb: boolean,
    beschriftung: ZeilenBeschriftung,
): string => {
    const name = artikelBezeichnung(artikel);
    if (!auswahlBetrieb) return `Details zu ${name} öffnen`;
    return beschriftung === "auswaehlen" ? `${name} auswählen` : `${name} an- oder abwählen`;
};
