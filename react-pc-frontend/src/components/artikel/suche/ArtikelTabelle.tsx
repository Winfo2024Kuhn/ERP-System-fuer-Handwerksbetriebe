import { Package } from "lucide-react";
import { cn } from "../../../lib/utils";
import type { Artikel } from "../../../types";
import type { ZeilenBeschriftung } from "./artikelSucheRegeln";
import { ArtikelZeile } from "./ArtikelZeile";

interface Props {
    artikelList: Artikel[];
    laedt: boolean;
    /** Im Fenster fester Hoehe fuellt der Rahmen den Platz und wird ausgemessen. */
    festeHoehe: boolean;
    listenRahmen: React.Ref<HTMLDivElement>;
    sortierung: string;
    richtung: string;
    onSortieren: (spalte: string) => void;
    auswahlBetrieb: boolean;
    beschriftung: ZeilenBeschriftung;
    zeilenGedrueckt?: (artikel: Artikel) => boolean;
    zeilenAktion?: (artikel: Artikel) => React.ReactNode;
    onOeffnen: (artikel: Artikel) => void;
}

/** Trefferliste der Artikelsuche mit Lade- und Leer-Zustand. */
export function ArtikelTabelle({
    artikelList, laedt, festeHoehe, listenRahmen, sortierung, richtung, onSortieren,
    auswahlBetrieb, beschriftung, zeilenGedrueckt, zeilenAktion, onOeffnen,
}: Props) {
    if (laedt) return <div className="text-center py-8 text-slate-500">Artikel werden geladen...</div>;
    if (artikelList.length === 0) {
        return (
            <div className="bg-white p-8 rounded-2xl text-center text-slate-500 border-dashed border-2">
                <Package className="w-10 h-10 mx-auto mb-2 text-rose-200" />
                Keine Artikel gefunden.
            </div>
        );
    }
    const kopf = { aktuell: sortierung, richtung, onSortieren };
    return (
        // Im Fenster nimmt der Rahmen den ganzen verbleibenden Platz ein (flex-1) - das
        // ist die Bezugsgroesse, an der die Seitengroesse ausgemessen wird.
        // `overflow-hidden` wuerde dort die letzte Zeile spurlos abschneiden, deshalb
        // in dieser Betriebsart `overflow-auto`.
        <div
            ref={listenRahmen}
            className={cn(
                "bg-white rounded-2xl shadow-lg border border-slate-100",
                festeHoehe ? "flex-1 min-h-0 overflow-auto" : "overflow-hidden",
            )}
        >
            <div className={cn(!festeHoehe && "overflow-x-auto")}>
                <table className="w-full text-sm text-left">
                    <thead className="bg-slate-50 text-slate-500 font-medium border-b border-slate-200">
                        <tr>
                            {/* Nur ein Erkennungsmerkmal, nichts zu sortieren. Die Beschriftung
                                bleibt fuer Screenreader, ohne die schmale Spalte zu belasten. */}
                            <th className="px-2 py-3 w-12" scope="col">
                                <span className="sr-only">Vorschaubild</span>
                            </th>
                            <SortierKopf label="Artikel-Nr." spalte="artikelnummer" {...kopf} />
                            <SortierKopf label="Bezeichnung" spalte="produktname" {...kopf} />
                            <SortierKopf label="Werkstoff" spalte="werkstoffName" {...kopf} />
                            <th className="px-4 py-3">Ausführung</th>
                            <SortierKopf label="kg/m" spalte="kgProMeter" rechts {...kopf} />
                            <SortierKopf label="Bester Preis" spalte="preis" rechts {...kopf} />
                            <th className="px-4 py-3">Günstigster Anbieter</th>
                            <th className="px-4 py-3 text-center w-12"></th>
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                        {artikelList.map((artikel) => (
                            <ArtikelZeile
                                key={artikel.id}
                                artikel={artikel}
                                auswahlBetrieb={auswahlBetrieb}
                                beschriftung={beschriftung}
                                gedrueckt={zeilenGedrueckt?.(artikel)}
                                zeilenAktion={zeilenAktion}
                                onOeffnen={onOeffnen}
                            />
                        ))}
                    </tbody>
                </table>
            </div>
        </div>
    );
}

interface SortierKopfProps {
    label: string;
    spalte: string;
    aktuell: string;
    richtung: string;
    onSortieren: (spalte: string) => void;
    rechts?: boolean;
}

function SortierKopf({ label, spalte, aktuell, richtung, onSortieren, rechts }: SortierKopfProps) {
    return (
        <th
            className={cn("px-4 py-3 cursor-pointer hover:bg-slate-100 transition-colors select-none group", rechts && "text-right")}
            onClick={() => onSortieren(spalte)}
        >
            <div className={cn("flex items-center gap-1", rechts && "justify-end")}>
                {label}
                <span className="text-slate-400 w-4">
                    {aktuell === spalte && (richtung === 'asc' ? '▲' : '▼')}
                </span>
            </div>
        </th>
    );
}
