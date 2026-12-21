import { ChevronRight, Hammer } from "lucide-react";
import { ThumbnailImage } from "../../ui/ThumbnailImage";
import { cn } from "../../../lib/utils";
import type { Artikel } from "../../../types";
import { formatCurrency } from "../formatCurrency";
import { artikelBezeichnung } from "../artikelBezeichnung";
import { einheitText, formatKg, zeilenBeschriftungText, type ZeilenBeschriftung } from "./artikelSucheRegeln";
import { VorschaubildHoverVorschau } from "./VorschaubildHoverVorschau";

interface Props {
    artikel: Artikel;
    /** Auswahl-Betrieb: Die Zeile ist ein Schalter statt ein Link auf die Detailseite. */
    auswahlBetrieb: boolean;
    beschriftung: ZeilenBeschriftung;
    /** Ist die Zeile gewaehlt? `undefined` = keine Auskunft, dann ohne aria-pressed. */
    gedrueckt?: boolean;
    zeilenAktion?: (artikel: Artikel) => React.ReactNode;
    onOeffnen: (artikel: Artikel) => void;
}

const CHIP = "inline-block rounded bg-slate-100 text-slate-700 text-xs px-1.5 py-0.5";

/** Eine Trefferzeile der Artikelsuche. */
export function ArtikelZeile({ artikel, auswahlBetrieb, beschriftung, gedrueckt, zeilenAktion, onOeffnen }: Props) {
    const weitere = (artikel.anzahlLieferanten ?? 1) - 1;
    return (
        <tr
            className={cn(
                "group transition-colors cursor-pointer",
                // Eine gewaehlte Zeile hebt sich ab - sonst erkennt man sie nur am Haekchen ganz rechts.
                gedrueckt ? "bg-rose-50 hover:bg-rose-100" : "hover:bg-slate-50",
            )}
            onClick={() => onOeffnen(artikel)}
            tabIndex={0}
            // Im Auswahl-Betrieb navigiert die Zeile nirgendwohin, sondern waehlt aus.
            // role und Ansage muessen dazu passen, sonst verspricht der Screenreader
            // eine Detailseite, die der Klick nie oeffnet.
            role={auswahlBetrieb ? "button" : "link"}
            // Ein Schalter muss seinen Zustand nennen, nicht nur seine Wirkung.
            aria-pressed={auswahlBetrieb ? gedrueckt : undefined}
            aria-label={zeilenBeschriftungText(artikel, auswahlBetrieb, beschriftung)}
            onKeyDown={(e) => {
                if (e.key === "Enter" || e.key === " ") {
                    e.preventDefault();
                    onOeffnen(artikel);
                }
            }}
        >
            {/* Zukaufteile erkennt der Handwerker am Bild. Feste 40x40-px-Box; py-0.5
                ergibt 2 + 40 + 2 = 44 px, genau die Hoehe einer einzeiligen Textzelle
                (px-4 py-3, text-sm) - die Bildspalte laesst die Zeile nicht wachsen. */}
            <td className="px-2 py-0.5">
                {artikel.vorschaubildUrl ? (
                    // Nur wo wirklich ein Bild haengt, gibt es die Hover-/Fokus-Vorschau.
                    <VorschaubildHoverVorschau src={artikel.vorschaubildUrl} alt={artikel.produktname}>
                        <ThumbnailImage src={artikel.vorschaubildUrl} alt={artikel.produktname} className="object-cover" />
                    </VorschaubildHoverVorschau>
                ) : (
                    <div
                        className="w-10 h-10 shrink-0 rounded border border-slate-200 bg-slate-50 flex items-center justify-center"
                        role="img"
                        aria-label={`Kein Vorschaubild für ${artikel.produktname}`}
                    >
                        {/* Hammer statt durchgestrichenem Bild: "kein Bild hinterlegt" ist
                            bei fast jedem Bestandsartikel der Normalfall, kein Fehler. */}
                        <Hammer className="w-4 h-4 text-slate-300" aria-hidden="true" />
                    </div>
                )}
            </td>
            <td className="px-4 py-3 font-mono text-xs text-slate-600">{artikel.artikelnummer || '-'}</td>
            <td className="px-4 py-3">
                <div className="font-medium text-slate-900" title={artikel.profilform?.erklaerung}>
                    {artikelBezeichnung(artikel)}
                </div>
                {artikel.massnorm && <div className="text-xs text-slate-400">{artikel.massnorm}</div>}
            </td>
            <td className="px-4 py-3 text-slate-600">{artikel.werkstoffName || '-'}</td>
            <td className="px-4 py-3">
                {/* Klartext statt Normnummer - der Anwender soll sehen, was er bekommt. */}
                <div className="flex flex-wrap gap-1">
                    {artikel.herstellverfahren && (
                        <span title={artikel.herstellverfahren.erklaerung} className={CHIP}>
                            {artikel.herstellverfahren.anzeigename}
                        </span>
                    )}
                    {artikel.fertigungszustand && (
                        <span title={artikel.fertigungszustand.erklaerung} className={CHIP}>
                            {artikel.fertigungszustand.anzeigename}
                        </span>
                    )}
                    {!artikel.herstellverfahren && !artikel.fertigungszustand && (
                        <span className="text-slate-400">-</span>
                    )}
                </div>
            </td>
            <td className="px-4 py-3 text-right text-slate-600 tabular-nums">{formatKg(artikel.kgProMeter)}</td>
            <td className="px-4 py-3 text-right font-medium text-slate-900 tabular-nums">
                {artikel.guenstigsterPreis !== undefined && artikel.guenstigsterPreis !== null ? (
                    <>
                        {formatCurrency(artikel.guenstigsterPreis)}
                        <span className="text-xs font-normal text-slate-400"> / {einheitText(artikel.verrechnungseinheit)}</span>
                    </>
                ) : (
                    <span className="text-slate-400 font-normal">kein Preis</span>
                )}
            </td>
            <td className="px-4 py-3 text-slate-600">
                {artikel.guenstigsterLieferantName ? (
                    <>
                        <div>{artikel.guenstigsterLieferantName}</div>
                        {weitere > 0 && (
                            <div className="text-xs text-slate-400">+{weitere} weitere{weitere === 1 ? 'r' : ''}</div>
                        )}
                    </>
                ) : '-'}
            </td>
            {/* Eine eigene Zeilenaktion gehoert sich selbst: Ihr Klick darf nicht zusaetzlich
                den Zeilen-Handler ausloesen (doppelte Uebernahme bzw. Navigation aus dem
                Auswahlfenster heraus). Die Zeile faengt auch Enter/Leertaste ab, deshalb der
                Stopp fuer beide Wege. Ohne Zeilenaktion zeigt der Pfeil auf die Detailseite,
                und sein Klick ist Teil des Zeilen-Klicks. */}
            <td
                className="px-4 py-3 text-center"
                onClick={zeilenAktion ? (e) => e.stopPropagation() : undefined}
                onKeyDown={zeilenAktion ? (e) => e.stopPropagation() : undefined}
            >
                {zeilenAktion ? zeilenAktion(artikel) : (
                    <ChevronRight
                        className="w-4 h-4 inline-block text-slate-300 group-hover:text-rose-600 transition-colors"
                        aria-hidden="true"
                    />
                )}
            </td>
        </tr>
    );
}
