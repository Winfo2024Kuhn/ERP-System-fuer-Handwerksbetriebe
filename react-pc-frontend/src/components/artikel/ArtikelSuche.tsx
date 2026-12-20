import { useEffect, useImperativeHandle } from "react";
import { useNavigate } from "react-router-dom";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { Button } from "../ui/button";
import { cn } from "../../lib/utils";
import type { Artikel } from "../../types";
import { STANDARD_SEITENGROESSE, type ZeilenBeschriftung } from "./suche/artikelSucheRegeln";
import { useArtikelSuche } from "./suche/useArtikelSuche";
import { useArtikelFilterOptionen } from "./suche/useArtikelFilterOptionen";
import { ArtikelFilterLeiste } from "./suche/ArtikelFilterLeiste";
import { ArtikelTabelle } from "./suche/ArtikelTabelle";

/** Fernbedienung fuer Bedienelemente ausserhalb der Liste (Aktualisieren-Knopf der Seite). */
export interface ArtikelSucheHandle {
    /** Laedt die aktuelle Trefferliste neu. */
    neuLaden: () => void;
}

export interface ArtikelSucheProps {
    /** Filterzustand in der URL spiegeln. Die Artikelverwaltung: true, ein Dialog: false. */
    urlSync?: boolean;
    /** Wird je Zeile gerendert. Fehlt sie, rendert die Komponente die Standardzeile der Artikelverwaltung. */
    zeilenAktion?: (artikel: Artikel) => React.ReactNode;
    /** Klick auf eine Zeile. Fehlt er, navigiert die Zeile zur Detailseite. */
    onZeilenKlick?: (artikel: Artikel) => void;
    /**
     * Ist diese Zeile gerade ausgewaehlt? Nur zusammen mit
     * {@link ArtikelSucheProps.onZeilenKlick} sinnvoll.
     *
     * Ohne die Auskunft ist die Zeile ein Schalter, der seinen Zustand
     * verschweigt: Der Screenreader sagt "an- oder abwaehlen", nennt aber nie
     * das Ergebnis, und optisch unterscheidet sich eine gewaehlte Zeile nur
     * durch das Haekchen am rechten Rand.
     */
    zeilenGedrueckt?: (artikel: Artikel) => boolean;
    /**
     * Wie die Zeile mit {@link ArtikelSucheProps.onZeilenKlick} angesagt wird.
     * Standard `umschalten` ("… an- oder abwählen") fuer Mehrfachauswahl;
     * Einzelauswahl-Dialoge setzen `auswaehlen` ("… auswählen").
     */
    zeilenBeschriftung?: ZeilenBeschriftung;
    /** Seitengroesse. Standard 12 wie bisher in der Artikelverwaltung. */
    seitenGroesse?: number;
    /**
     * Statt einer festen Seitengroesse nur so viele Treffer laden, wie
     * vollstaendig in die Liste passen.
     *
     * Gedacht fuer Fenster mit fester Hoehe: Dort ist die Seite dahinter nicht
     * scrollbar, und eine feste Seitengroesse schneidet die letzte Zeile mitten
     * durch. Der Rest bleibt ueber "Weiter" erreichbar. Auf einer normalen Seite
     * waere das falsch - die waechst einfach mit.
     */
    seitenGroesseAusHoehe?: boolean;
    /**
     * Nur Artikel zeigen, hinter denen ein Lieferantenpreis steht.
     *
     * Fuer die Artikelverwaltung waere das falsch - dort soll auch auffallen,
     * wo noch ein Preis fehlt. Wer die Auswahl dagegen als Einkauf weiterreicht
     * (Materialkosten im Projekt), braucht Lieferant und Preis zwingend: Ohne
     * sie liesse sich die Position gar nicht buchen.
     */
    nurMitLieferantenpreis?: boolean;
    /** Meldet den Ladezustand nach aussen - fuer den Spinner im Aktualisieren-Knopf der Seite. */
    onLadezustand?: (laedt: boolean) => void;
    /** Zugriff auf {@link ArtikelSucheHandle}. */
    ref?: React.Ref<ArtikelSucheHandle>;
}

/**
 * Artikelsuche mit Filterleiste, Trefferliste und Seiten. Genutzt von der
 * Materialverwaltung (mit `urlSync`) und den Auswahlfenstern. Teile und Logik
 * liegen in `./suche/`; diese Datei setzt nur zusammen.
 */
export function ArtikelSuche({
    urlSync = false,
    zeilenAktion,
    onZeilenKlick,
    zeilenGedrueckt,
    zeilenBeschriftung = "umschalten",
    seitenGroesse = STANDARD_SEITENGROESSE,
    seitenGroesseAusHoehe = false,
    nurMitLieferantenpreis = false,
    onLadezustand,
    ref,
}: ArtikelSucheProps) {
    const navigate = useNavigate();
    const suche = useArtikelSuche({ urlSync, seitenGroesse, seitenGroesseAusHoehe, nurMitLieferantenpreis });
    const { werkstoffOptionen, filterOptionen } = useArtikelFilterOptionen();

    // Der Aktualisieren-Knopf steht in der Kopfzeile der Seite, die Liste eine Ebene
    // tiefer - deshalb die Fernbedienung nach aussen.
    useImperativeHandle(ref, () => ({ neuLaden: suche.neuLaden }), [suche.neuLaden]);

    useEffect(() => {
        onLadezustand?.(suche.loading);
    }, [suche.loading, onLadezustand]);

    // Ohne onZeilenKlick oeffnet die Zeile die Detailseite und vermerkt, dass sie aus
    // der Liste kam: Deren Zurueck-Knopf geht dann einen Schritt in der History zurueck
    // und landet auf genau dieser Suche. Wer die Auswahl selbst verarbeitet
    // (Auswahlfenster), bekommt sie gemeldet und bleibt, wo er ist.
    const oeffneArtikel = (artikel: Artikel) => {
        if (onZeilenKlick) {
            onZeilenKlick(artikel);
            return;
        }
        navigate(`/artikel/${artikel.id}`, { state: { vonListe: true } });
    };

    return (
        <>
            <ArtikelFilterLeiste
                filter={suche.filters}
                werkstoffOptionen={werkstoffOptionen}
                filterOptionen={filterOptionen}
                festeHoehe={seitenGroesseAusHoehe}
                seitenGroesse={suche.effektiveSeitenGroesse}
                onFilterSetzen={suche.filterSetzen}
                onFilterAendern={suche.filterAendern}
                onZuruecksetzen={suche.filterZuruecksetzen}
                onAbsenden={suche.absenden}
            />

            <ArtikelTabelle
                artikelList={suche.artikelList}
                laedt={suche.loading}
                festeHoehe={seitenGroesseAusHoehe}
                listenRahmen={suche.listenRahmen}
                sortierung={suche.sortColumn}
                richtung={suche.sortDirection}
                onSortieren={suche.sortieren}
                auswahlBetrieb={!!onZeilenKlick}
                beschriftung={zeilenBeschriftung}
                zeilenGedrueckt={zeilenGedrueckt}
                zeilenAktion={zeilenAktion}
                onOeffnen={oeffneArtikel}
            />

            {/* Seiten - im Fenster fester Hoehe der Weg zu den uebrigen Treffern,
                darf also auf keinen Fall mitschrumpfen. */}
            <div className={cn(
                "flex flex-col md:flex-row md:items-center justify-between gap-3",
                seitenGroesseAusHoehe && "shrink-0",
            )}>
                <p className="text-sm text-gray-600">{suche.status}</p>
                <div className="flex gap-2 justify-end">
                    <Button variant="outline" size="sm" disabled={!suche.hatVorherigeSeite} onClick={suche.vorherigeSeite}>
                        <ChevronLeft className="w-4 h-4" /> zurück
                    </Button>
                    <Button variant="outline" size="sm" disabled={!suche.hatNaechsteSeite} onClick={suche.naechsteSeite}>
                        Weiter <ChevronRight className="w-4 h-4" />
                    </Button>
                </div>
            </div>
        </>
    );
}
