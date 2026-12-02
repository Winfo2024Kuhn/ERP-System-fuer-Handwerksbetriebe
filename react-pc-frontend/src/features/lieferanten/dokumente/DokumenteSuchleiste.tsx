import { CalendarDays, Euro, FileBadge, FileText, Link2, Search, Sparkles, X } from "lucide-react";
import { Button } from "../../../components/ui/button";
import { Card } from "../../../components/ui/card";
import { Input } from "../../../components/ui/input";
import { Select } from "../../../components/ui/select-custom";

interface Props {
    suche: string;
    onSuche: (suche: string) => void;
    filterTyp: string;
    onFilterTyp: (typ: string) => void;
    /** Gefundene und alle Dokumente – für „3 von 12 Dokumenten gefunden“. */
    treffer: number;
    gesamt: number;
}

/** Suchfeld, Belegart-Filter und Suchhinweise im Lieferanten-Reiter „Dokumente“. */
export function DokumenteSuchleiste({ suche, onSuche, filterTyp, onFilterTyp, treffer, gesamt }: Props) {
    const aktiveFilter = (suche ? 1 : 0) + (filterTyp ? 1 : 0);
    return (
    <Card className="p-4 bg-gradient-to-r from-slate-50 to-rose-50/30 border-slate-200">
        <div className="flex flex-col gap-3">
            {/* Search Header */}
            <div className="flex items-center gap-2">
                <Sparkles className="w-4 h-4 text-rose-500" />
                <span className="text-sm font-medium text-slate-700">Intelligente Suche</span>
                {aktiveFilter > 0 && (
                    <span className="text-xs bg-rose-100 text-rose-700 px-2 py-0.5 rounded-full">
                        {aktiveFilter} Filter aktiv
                    </span>
                )}
                {aktiveFilter > 0 && (
                    <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => { onSuche(""); onFilterTyp(""); }}
                        className="ml-auto text-xs text-slate-500 hover:text-rose-600 h-6 px-2"
                    >
                        <X className="w-3 h-3 mr-1" />
                        Zurücksetzen
                    </Button>
                )}
            </div>

            {/* Search Input Row */}
            <div className="flex flex-col sm:flex-row gap-3">
                <div className="relative flex-1">
                    <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
                    <Input
                        placeholder="Nummer, Material, Charge, Kommission …"
                        aria-label="Dokumente durchsuchen"
                        value={suche}
                        onChange={e => onSuche(e.target.value)}
                        className="pl-10 pr-10 bg-white border-slate-200 focus:border-rose-300 focus:ring-rose-200"
                    />
                    {suche && (
                        <button
                            onClick={() => onSuche("")}
                            className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                            title="Suche zurücksetzen"
                        >
                            <X className="w-4 h-4" />
                        </button>
                    )}
                </div>
                <Select
                    value={filterTyp}
                    onChange={onFilterTyp}
                    options={[
                        { value: "", label: "Alle Typen" },
                        { value: "ANGEBOT", label: "Angebote" },
                        { value: "AUFTRAGSBESTAETIGUNG", label: "Auftragsbestätigungen" },
                        { value: "LIEFERSCHEIN", label: "Lieferscheine" },
                        { value: "WERKSTOFFZEUGNIS", label: "Werkstoffzeugnisse" },
                        { value: "RECHNUNG", label: "Rechnungen" },
                        { value: "GUTSCHRIFT", label: "Gutschriften" },
                    ]}
                    className="w-full sm:w-52"
                    aria-label="Dokumenttyp"
                />
            </div>

            {/* Search Hints */}
            {!suche && (
                <div className="flex flex-wrap gap-2 text-xs text-slate-500">
                    {[
                        { icon: FileText, text: "Dokumentnummer" },
                        { icon: Link2, text: "Referenznummer" },
                        { icon: FileBadge, text: "Material, Charge (z.B. S235JR)" },
                        { icon: Euro, text: "Betrag (z.B. 952,00)" },
                        { icon: CalendarDays, text: "Datum (z.B. 25.9.2025)" },
                    ].map(({ icon: Icon, text }) => (
                        <span key={text} className="inline-flex items-center gap-1 bg-white/60 px-2 py-0.5 rounded border border-slate-200">
                            <Icon className="w-3 h-3 text-slate-400" aria-hidden="true" />
                            {text}
                        </span>
                    ))}
                </div>
            )}

            {/* Search Results Info */}
            {suche && (
                <div className="text-xs text-slate-600">
                    <span className="font-medium text-rose-600">{treffer}</span> von {gesamt} Dokumenten gefunden
                </div>
            )}
        </div>
    </Card>
    );
}
