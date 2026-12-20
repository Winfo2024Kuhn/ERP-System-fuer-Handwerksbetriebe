import { useState } from "react";
import { Folder, Search, X } from "lucide-react";
import { Input } from "../../ui/input";
import { Label } from "../../ui/label";
import { Select } from "../../ui/select-custom";
import { cn } from "../../../lib/utils";
import { SupplierSelectModal } from "../../SupplierSelectModal";
import { CategoryTreeModal } from "../../CategoryTreeModal";
import type { FilterOptionen, FilterSchluessel, Filterzustand } from "./artikelSucheRegeln";

interface Props {
    filter: Filterzustand;
    werkstoffOptionen: string[];
    filterOptionen: FilterOptionen;
    /** Im Fenster fester Hoehe: Box schrumpft nicht, Hinweis auf die Seitengroesse entfaellt. */
    festeHoehe: boolean;
    seitenGroesse: number;
    onFilterSetzen: (schluessel: FilterSchluessel, wert: string | number) => void;
    onFilterAendern: (aenderung: Partial<Filterzustand>) => void;
    onZuruecksetzen: () => void;
    onAbsenden: () => void;
}

const LABEL = "text-sm font-medium text-gray-700";
const AUSWAHL_FELD = "flex h-10 w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm ring-offset-white file:border-0 file:bg-transparent file:text-sm file:font-medium placeholder:text-slate-500 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-50 cursor-pointer flex items-center justify-between";
const KREUZ = "absolute right-8 top-2.5 text-slate-400 hover:text-rose-600";

/** Filterbox der Artikelsuche samt Auswahlfenstern fuer Lieferant und Kategorie. Gefiltert wird live. */
export function ArtikelFilterLeiste({
    filter, werkstoffOptionen, filterOptionen, festeHoehe, seitenGroesse,
    onFilterSetzen, onFilterAendern, onZuruecksetzen, onAbsenden,
}: Props) {
    const [lieferantWahlOffen, setLieferantWahlOffen] = useState(false);
    const [kategorieWahlOffen, setKategorieWahlOffen] = useState(false);

    return (
        <>
            {/* In einem Fenster fester Hoehe darf die Filterbox nicht schrumpfen -
                sonst nimmt sie der Liste den Platz weg, den diese gerade ausmisst. */}
            <div className={cn("bg-white p-6 rounded-2xl shadow-lg border border-slate-100", festeHoehe && "shrink-0")}>
                <form
                    onSubmit={(e) => { e.preventDefault(); onAbsenden(); }}
                    className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-5 gap-4"
                >
                    <div>
                        <Label htmlFor="filter-q" className={LABEL}>Freitext</Label>
                        <Input id="filter-q" type="text" className="mt-1" placeholder="Name, Nummer..." value={filter.q} onChange={e => onFilterSetzen("q", e.target.value)} />
                    </div>
                    <div>
                        <Label className={LABEL}>Lieferant</Label>
                        <div className="relative mt-1">
                            <div className={AUSWAHL_FELD} onClick={() => setLieferantWahlOffen(true)}>
                                <span className={!filter.lieferant ? "text-slate-500" : ""}>{filter.lieferant || "Alle Lieferanten"}</span>
                                <Search className="w-4 h-4 text-slate-400" />
                            </div>
                            {filter.lieferant && (
                                <button type="button" className={KREUZ}
                                    onClick={(e) => { e.stopPropagation(); onFilterSetzen("lieferant", ""); }}>
                                    <X className="w-4 h-4" />
                                </button>
                            )}
                        </div>
                    </div>
                    <div>
                        <Label className={LABEL}>Kategorie</Label>
                        <div className="relative mt-1">
                            <div className={AUSWAHL_FELD} onClick={() => setKategorieWahlOffen(true)}>
                                <span className={!filter.kategorieName ? "text-slate-500" : "truncate"}>{filter.kategorieName || "Alle Kategorien"}</span>
                                <Folder className="w-4 h-4 text-slate-400 ml-2 shrink-0" />
                            </div>
                            {filter.kategorieId !== 0 && (
                                <button type="button" className={KREUZ}
                                    onClick={(e) => { e.stopPropagation(); onFilterAendern({ kategorieId: 0, kategorieName: "" }); }}>
                                    <X className="w-4 h-4" />
                                </button>
                            )}
                        </div>
                    </div>
                    <div>
                        <Label htmlFor="filter-werkstoff" className={LABEL}>Werkstoff</Label>
                        <div className="mt-1">
                            <Select
                                options={[{ value: "", label: "Alle Werkstoffe" }, ...werkstoffOptionen.map(opt => ({ value: opt, label: opt }))]}
                                value={filter.werkstoff}
                                onChange={val => onFilterSetzen("werkstoff", val)}
                                placeholder="Alle Werkstoffe"
                            />
                        </div>
                    </div>
                    <div>
                        <Label htmlFor="filter-produktlinie" className={LABEL}>Produktlinie</Label>
                        <Input id="filter-produktlinie" type="text" className="mt-1" placeholder="Produktlinie" value={filter.produktlinie} onChange={e => onFilterSetzen("produktlinie", e.target.value)} />
                    </div>

                    {/* Technische Merkmale: "geschweißt, kaltgefertigt" sagt mehr als "EN 10219-2". */}
                    <div>
                        <Label htmlFor="filter-verfahren" className={LABEL}>Herstellung</Label>
                        <div className="mt-1">
                            <Select
                                options={[{ value: "", label: "Egal" },
                                    ...filterOptionen.herstellverfahren.map(o => ({ value: o.wert, label: o.name }))]}
                                value={filter.herstellverfahren}
                                onChange={val => onFilterSetzen("herstellverfahren", val)}
                                placeholder="Egal"
                            />
                        </div>
                    </div>
                    <div>
                        <Label htmlFor="filter-zustand" className={LABEL}>Zustand</Label>
                        <div className="mt-1">
                            <Select
                                options={[{ value: "", label: "Egal" },
                                    ...filterOptionen.fertigungszustand.map(o => ({ value: o.wert, label: o.name }))]}
                                value={filter.fertigungszustand}
                                onChange={val => onFilterSetzen("fertigungszustand", val)}
                                placeholder="Egal"
                            />
                        </div>
                    </div>
                    <div>
                        <Label className={LABEL}>Oberfläche</Label>
                        <div className="mt-1 flex flex-wrap gap-2">
                            <OberflaechenSchalter text="verzinkbar" an={filter.verzinkbar === "true"}
                                onUmschalten={(an) => onFilterSetzen("verzinkbar", an ? "true" : "")} />
                            <OberflaechenSchalter text="pulverbeschichtbar" an={filter.pulverbeschichtbar === "true"}
                                onUmschalten={(an) => onFilterSetzen("pulverbeschichtbar", an ? "true" : "")} />
                        </div>
                    </div>

                    {/* Kein Filtern-Button: Gefiltert wird live bei jeder Eingabe. */}
                    <div className="flex items-end">
                        <button type="button" className="btn-secondary flex-1 px-4 py-2 border rounded-lg hover:bg-slate-50" onClick={onZuruecksetzen}>Filter zurücksetzen</button>
                    </div>
                </form>
                {/* Im Fenster fester Hoehe waere der Satz irrefuehrend: Dort richtet sich
                    die Zahl nach dem Platz, nicht nach der Performance. */}
                {!festeHoehe && (
                    <p className="text-xs text-gray-500 mt-3">Für Performance werden immer nur {seitenGroesse} Einträge auf einmal geladen.</p>
                )}
            </div>

            {lieferantWahlOffen && (
                <SupplierSelectModal
                    kategorieId={filter.kategorieId || undefined}
                    kategorieName={filter.kategorieName || undefined}
                    onSelect={(s) => { onFilterSetzen("lieferant", s.name); setLieferantWahlOffen(false); }}
                    onClose={() => setLieferantWahlOffen(false)}
                />
            )}
            {kategorieWahlOffen && (
                <CategoryTreeModal
                    onSelect={(id, name) => { onFilterAendern({ kategorieId: id, kategorieName: name }); setKategorieWahlOffen(false); }}
                    onClose={() => setKategorieWahlOffen(false)}
                />
            )}
        </>
    );
}

function OberflaechenSchalter({ text, an, onUmschalten }: { text: string; an: boolean; onUmschalten: (an: boolean) => void }) {
    return (
        <button
            type="button"
            aria-pressed={an}
            onClick={() => onUmschalten(!an)}
            className={cn(
                "px-3 py-2 min-h-[40px] rounded-lg border text-sm transition-colors",
                an ? "bg-rose-600 text-white border-rose-600" : "border-slate-300 text-slate-700 hover:bg-slate-50",
            )}
        >
            {text}
        </button>
    );
}
