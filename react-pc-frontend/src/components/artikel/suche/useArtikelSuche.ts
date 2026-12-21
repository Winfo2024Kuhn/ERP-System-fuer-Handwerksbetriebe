import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import type { Artikel } from "../../../types";
import {
    LEERE_FILTER,
    SORT_STANDARD,
    filterAusUrl,
    listenAbfrage,
    statusText,
    urlAusFilter,
    type FilterSchluessel,
    type Filterzustand,
    type Sortierrichtung,
} from "./artikelSucheRegeln";
import { useSeitenGroesseAusHoehe } from "./useSeitenGroesseAusHoehe";

interface Optionen {
    urlSync: boolean;
    seitenGroesse: number;
    seitenGroesseAusHoehe: boolean;
    nurMitLieferantenpreis: boolean;
}

/**
 * Lade- und Filterzustand der Artikelsuche: Filter, Sortierung, Seite, Treffer.
 *
 * Mit `urlSync` kommen die Startwerte aus der Adresszeile und werden dorthin
 * fortgeschrieben. Ohne bleibt die Adresszeile aussen vor: Ein Dialog darf
 * weder aus ihr lesen noch in sie schreiben, sonst uebernaehme er die Suche der
 * Seite dahinter.
 */
export function useArtikelSuche({ urlSync, seitenGroesse, seitenGroesseAusHoehe, nurMitLieferantenpreis }: Optionen) {
    const [searchParams, setSearchParams] = useSearchParams();
    const [artikelList, setArtikelList] = useState<Artikel[]>([]);
    const [loading, setLoading] = useState(true);
    const [total, setTotal] = useState(0);
    // Vor der ersten Antwort ist `total` nur ein Platzhalter (0) - der Seiten-Guard
    // weiter unten duerfte daraus noch keine Schluesse ziehen.
    const [ersteAntwortDa, setErsteAntwortDa] = useState(false);

    // Startwerte nur beim ersten Rendern aus der Adresse, danach fuehrt der State.
    const [page, setPage] = useState(() => (urlSync ? Math.max(0, Number(searchParams.get("page")) || 0) : 0));
    const [sortColumn, setSortColumn] = useState(() => (urlSync && searchParams.get("sort")) || SORT_STANDARD);
    const [sortDirection, setSortDirection] = useState<Sortierrichtung>(
        () => (urlSync && searchParams.get("dir") === "desc" ? "desc" : "asc"));
    const [filters, setFilters] = useState<Filterzustand>(() => (urlSync ? filterAusUrl(searchParams) : LEERE_FILTER));

    const hoehe = useSeitenGroesseAusHoehe(seitenGroesseAusHoehe, artikelList);
    const effektiveSeitenGroesse = seitenGroesseAusHoehe ? (hoehe.seitenGroesse ?? seitenGroesse) : seitenGroesse;

    // Laufende Ladevorgänge durchnummerieren: Beim schnellen Tippen in den Filterfeldern
    // starten mehrere Requests gleichzeitig. Ohne diesen Zähler kann eine späte Antwort
    // auf eine alte Filter-/Seiten-Kombination die aktuelle Liste überschreiben.
    const ladeVorgangRef = useRef(0);

    // Andere Seite, Filter oder Sortierung: Ladeanzeige beim Rendern einschalten
    // (geladen wird im Effekt unten).
    const abfrage = { page, filters, sortColumn, sortDirection, effektiveSeitenGroesse, nurMitLieferantenpreis };
    const [abfrageVorher, setAbfrageVorher] = useState(abfrage);
    if ((Object.keys(abfrage) as Array<keyof typeof abfrage>).some((k) => abfrageVorher[k] !== abfrage[k])) {
        setAbfrageVorher(abfrage);
        setLoading(true);
    }

    // Holt die Liste (ohne Start-Ladeanzeige, die setzen Startwert, Render-Anpassung bzw. neuLaden).
    const holeArtikel = useCallback(() => {
        const ladeVorgang = ++ladeVorgangRef.current;
        const istAktuell = () => ladeVorgangRef.current === ladeVorgang;
        const params = listenAbfrage({
            filter: filters, seite: page, groesse: effektiveSeitenGroesse,
            sortierung: sortColumn, richtung: sortDirection, nurMitLieferantenpreis,
        });
        return fetch(`/api/artikel?${params.toString()}`)
            .then(res => {
                if (!res.ok) throw new Error("Fehler beim Laden");
                return res.json();
            })
            .then(data => {
                if (!istAktuell()) return;
                setArtikelList(data && Array.isArray(data.artikel) ? data.artikel : []);
                setTotal(data && typeof data.gesamt === "number" ? data.gesamt : 0);
            })
            .catch(err => {
                console.error(err);
                if (!istAktuell()) return;
                setArtikelList([]);
                setTotal(0);
            })
            .finally(() => {
                if (istAktuell()) {
                    setLoading(false);
                    setErsteAntwortDa(true);
                }
            });
    }, [page, filters, sortColumn, sortDirection, effektiveSeitenGroesse, nurMitLieferantenpreis]);

    // Neu laden mit Ladeanzeige (von außen über neuLaden)
    const neuLaden = useCallback(() => {
        setLoading(true);
        void holeArtikel();
    }, [holeArtikel]);

    useEffect(() => {
        void holeArtikel();
    }, [holeArtikel]);

    // Suche in die Adresszeile spiegeln. Bewusst ohne neuen History-Eintrag: Sonst
    // muesste man sich nach dem Tippen durch jeden einzelnen Buchstaben zurueckklicken.
    const gewuenschteUrl = useMemo(
        () => urlAusFilter(filters, page, sortColumn, sortDirection).toString(),
        [filters, page, sortColumn, sortDirection],
    );
    useEffect(() => {
        if (!urlSync) return;
        if (searchParams.toString() === gewuenschteUrl) return;
        setSearchParams(gewuenschteUrl, { replace: true });
    }, [urlSync, gewuenschteUrl, searchParams, setSearchParams]);

    // Jede Filter-Änderung springt zurück auf Seite 1: Sonst bliebe man z.B. auf
    // Seite 5 stehen, während die gefilterte Liste nur noch zwei Seiten hat – die
    // Treffer wären da, aber unsichtbar.
    const filterAendern = (aenderung: Partial<Filterzustand>) => {
        setFilters((prev) => ({ ...prev, ...aenderung }));
        setPage(0);
    };
    const filterSetzen = (schluessel: FilterSchluessel, wert: string | number) => filterAendern({ [schluessel]: wert });

    const filterZuruecksetzen = () => {
        setFilters(LEERE_FILTER);
        setPage(0);
    };

    // Eine neue Sortierung stellt die gesamte Liste um – Seite 3 zeigte danach
    // beliebige Artikel. Deshalb zurück auf die erste Seite.
    const sortieren = (column: string) => {
        if (sortColumn === column) {
            setSortDirection(prev => prev === "asc" ? "desc" : "asc");
        } else {
            setSortColumn(column);
            setSortDirection("asc");
        }
        setPage(0);
    };

    const seitenAnzahl = Math.max(1, Math.ceil(total / effektiveSeitenGroesse));

    // Zeigt die Seitenzahl hinter das Ergebnis (z.B. nachdem der letzte Eintrag einer
    // Seite gelöscht wurde), springen wir auf die letzte gültige Seite zurück – sonst
    // stünde man vor einer leeren Liste. Erst nach dem Laden, denn währenddessen ist
    // `total` noch der alte Wert – und vor der allerersten Antwort schlicht 0, was
    // eine aus der URL übernommene Seite sofort verschlucken würde.
    if (!loading && ersteAntwortDa && page > seitenAnzahl - 1) {
        setPage(seitenAnzahl - 1);
    }

    const status = statusText({
        laedt: loading, gesamt: total, seite: page, groesse: effektiveSeitenGroesse, anzahl: artikelList.length,
    });

    return {
        artikelList, loading, status, filters, sortColumn, sortDirection, effektiveSeitenGroesse,
        listenRahmen: hoehe.rahmen,
        hatVorherigeSeite: page > 0,
        hatNaechsteSeite: page < seitenAnzahl - 1,
        vorherigeSeite: () => setPage(p => Math.max(0, p - 1)),
        naechsteSeite: () => setPage(p => p + 1),
        // Gefiltert wird live beim Tippen/Auswählen. Das Absenden ist nur die vertraute
        // Bestätigung und darf keinen zweiten, konkurrierenden Request starten.
        absenden: () => setPage(0),
        filterSetzen, filterAendern, filterZuruecksetzen, sortieren, neuLaden,
    };
}
