import { useState, useMemo, useCallback, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import { Search, FileText, Link2, Upload, ArrowUpDown, ArrowUp, ArrowDown } from "lucide-react";
import { Button } from "./ui/button";
import { cn } from "../lib/utils";
import type { LieferantDokument } from "../types";
import LieferantDokumentModal from "./LieferantDokumentModal";
import { ZuordnungModal } from "./ZuordnungModal";
import { prependUniqueById } from "../lib/optimisticUploads";
import { useAuth } from "../auth/AuthContext";
import { useToast } from "./ui/toast";
import { useConfirm } from "./ui/confirm-dialog";
import { vereinigeTreffer } from "../lib/positionsTreffer";
import { DokumentSuchenDialog } from "../features/bestellungen/DokumentSuchenDialog";
import { istVorschlagsTyp, lieferantDokumentAlsBeleg } from "../features/bestellungen/kettenVorschlag";
import { DokumentKarte } from "../features/lieferanten/dokumente/DokumentKarte";
import { DokumenteSuchleiste } from "../features/lieferanten/dokumente/DokumenteSuchleiste";
import { usePositionssuche } from "../features/lieferanten/dokumente/usePositionssuche";
import { useVerlinktesDokument } from "../features/lieferanten/dokumente/useVerlinktesDokument";
import { LieferantHochladenFenster } from "../features/lieferanten/dokumente/hochladen/LieferantHochladenFenster";
import { DokumentenKette } from "../features/lieferanten/dokumente/DokumentenKette";
import { gruppiereDokumente, passtZurSuche, type SortFeld, type SortRichtung } from "../features/lieferanten/dokumente/dokumentGruppen";

interface LieferantDokumenteTabProps {
    lieferantId: number | string;
    lieferantName?: string;
    dokumente?: LieferantDokument[];
}

export default function LieferantDokumenteTab({ lieferantId, lieferantName, dokumente: initialDokumente }: LieferantDokumenteTabProps) {
    const navigate = useNavigate();
    const { isAdmin } = useAuth();
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [dokumente, setDokumente] = useState<LieferantDokument[]>(initialDokumente || []);
    const [loading, setLoading] = useState(!initialDokumente);
    const [searchQuery, setSearchQuery] = useState("");
    const [filterTyp, setFilterTyp] = useState<string>("");
    const suche = searchQuery.trim();
    // Sortier-State
    const [sortField, setSortField] = useState<SortFeld>('datum');
    const [sortDirection, setSortDirection] = useState<SortRichtung>('desc');

    const handleSort = (field: SortFeld) => {
        if (sortField === field) {
            setSortDirection(prev => prev === 'asc' ? 'desc' : 'asc');
        } else {
            setSortField(field);
            setSortDirection('asc');
        }
    };

    // UI State für Modals
    const [selectedDokument, setSelectedDokument] = useState<LieferantDokument | null>(null);
    const [showDokumentModal, setShowDokumentModal] = useState(false);
    const [zeigtHochladen, setZeigtHochladen] = useState(false);

    // Großes Zuordnungsfenster (Aufteilung nach Positionen), geöffnet aus „Dokument bearbeiten“
    const [zuordnungDokument, setZuordnungDokument] = useState<LieferantDokument | null>(null);
    const [zuordnungStand, setZuordnungStand] = useState(0);

    // Dokument nachträglich einer Kette zuordnen: Kette oder einzelnes Dokument, zu dem gesucht wird
    const [kettenSuche, setKettenSuche] = useState<{ dokumente: LieferantDokument[]; einzeldokument: boolean } | null>(null);
    const suchKette = useMemo(() => kettenSuche && {
        lieferantName: lieferantName ?? null,
        dokumente: kettenSuche.dokumente.map(dok => lieferantDokumentAlsBeleg(dok, lieferantId)),
    }, [kettenSuche, lieferantName, lieferantId]);

    // Handler für Dokument-Klick
    const handleDokumentSelect = (dok: LieferantDokument) => {
        setSelectedDokument(dok);
        setShowDokumentModal(true);
    };

    const handleLoescheDokument = async (dok: LieferantDokument) => {
        const label = dok.geschaeftsdaten?.dokumentNummer || dok.originalDateiname || `ID ${dok.id}`;
        const bestaetigt = await confirmDialog({
            title: 'Beleg löschen',
            message: `Beleg „${label}“ wirklich löschen? Das lässt sich nicht rückgängig machen.`,
            variant: 'danger',
            confirmLabel: 'Löschen',
        });
        if (!bestaetigt) return;
        try {
            const res = await fetch(`/api/lieferant-dokumente/${dok.id}`, { method: 'DELETE' });
            if (res.ok) {
                setDokumente(prev => prev.filter(d => d.id !== dok.id));
                toast.success('Beleg wurde gelöscht.');
                return;
            }
            // Der Server sagt in Klartext, warum es nicht geht (z. B. Rechnung nach GoBD).
            const body = await res.json().catch(() => ({}));
            toast.error(typeof body?.message === 'string' && body.message
                ? body.message
                : 'Der Beleg konnte nicht gelöscht werden. Bitte Seite neu laden und erneut versuchen.');
        } catch {
            toast.error('Der Beleg konnte nicht gelöscht werden. Bitte Verbindung prüfen und erneut versuchen.');
        }
    };

    const ladeDokumente = useCallback(() => fetch(`/api/lieferanten/${lieferantId}/dokumente`)
        .then(async (res) => {
            if (!res.ok) return;
            const data: LieferantDokument[] = await res.json();
            setDokumente(data);
            // Ein offenes Bearbeiten-Fenster bekommt den frischen Stand (z. B. die neue
            // Projekt-Zuordnung); es befüllt sein Formular nur bei anderer ID neu.
            setSelectedDokument(prev => (prev ? data.find(d => d.id === prev.id) ?? prev : prev));
        })
        .catch((err: unknown) => {
            console.error("Fehler beim Laden der Dokumente", err);
        })
        .finally(() => setLoading(false)), [lieferantId]);

    /**
     * Lädt die Dokumente neu. `still` = ohne Ladeanzeige: Die Ladeanzeige ersetzt den
     * ganzen Reiter und würde ein offenes Bearbeiten-Fenster samt Eingaben schließen.
     */
    const loadDokumente = ({ still = false }: { still?: boolean } = {}) => {
        if (!still) setLoading(true);
        return ladeDokumente();
    };

    // Anderer Lieferant ohne mitgegebene Dokumente: sofort die Ladeanzeige zeigen.
    const [ladeQuelle, setLadeQuelle] = useState({ lieferantId, initialDokumente });
    if (ladeQuelle.lieferantId !== lieferantId || ladeQuelle.initialDokumente !== initialDokumente) {
        setLadeQuelle({ lieferantId, initialDokumente });
        if (!initialDokumente) setLoading(true);
    }

    // Dokumente laden falls nicht übergeben
    useEffect(() => {
        if (!initialDokumente) {
            void ladeDokumente();
        }
    }, [ladeDokumente, initialDokumente]);

    const verlinkt = useVerlinktesDokument(lieferantId, dokumente, !loading);
    const positionsTreffer = usePositionssuche(lieferantId, suche);

    // Intelligente Suche über alle relevanten Felder – vereinigt mit den Positionstreffern
    const filteredDokumente = useMemo(() => {
        const passendeTypen = filterTyp ? dokumente.filter(dok => dok.typ === filterTyp) : dokumente;
        return vereinigeTreffer(passendeTypen, dok => passtZurSuche(dok, searchQuery), positionsTreffer);
    }, [dokumente, filterTyp, searchQuery, positionsTreffer]);

    // Verknüpfte Belege als Ketten, der Rest als sortierte Einzeldokumente
    const { ketten, einzelDokumente } = useMemo(
        () => gruppiereDokumente(filteredDokumente, sortField, sortDirection),
        [filteredDokumente, sortField, sortDirection],
    );

    if (loading) {
        return (
            <div className="flex items-center justify-center py-12 text-slate-500">
                <div className="animate-spin w-5 h-5 border-2 border-rose-500 border-t-transparent rounded-full mr-3" />
                Dokumente werden geladen...
            </div>
        );
    }

    return (
        <div className="space-y-6">
            <DokumenteSuchleiste
                suche={searchQuery}
                onSuche={setSearchQuery}
                filterTyp={filterTyp}
                onFilterTyp={setFilterTyp}
                treffer={filteredDokumente.length}
                gesamt={dokumente.length}
            />

            {/* Action Bar */}
            <div className="flex justify-between items-center">
                <div className="grid grid-cols-2 md:grid-cols-4 gap-3 flex-1">
                    <div className="bg-slate-50 p-3 rounded-xl border border-slate-100">
                        <p className="text-xs text-slate-500 uppercase tracking-wide">Gesamt</p>
                        <p className="text-lg font-semibold text-slate-900">{dokumente.length}</p>
                    </div>
                    <div className="bg-blue-50 p-3 rounded-xl border border-blue-100">
                        <p className="text-xs text-blue-600 uppercase tracking-wide">Anfragen</p>
                        <p className="text-lg font-semibold text-blue-900">{dokumente.filter(d => d.typ === 'ANGEBOT').length}</p>
                    </div>
                    <div className="bg-purple-50 p-3 rounded-xl border border-purple-100">
                        <p className="text-xs text-purple-600 uppercase tracking-wide">ABs</p>
                        <p className="text-lg font-semibold text-purple-900">{dokumente.filter(d => d.typ === 'AUFTRAGSBESTAETIGUNG').length}</p>
                    </div>
                    <div className="bg-rose-50 p-3 rounded-xl border border-rose-100">
                        <p className="text-xs text-rose-600 uppercase tracking-wide">Rechnungen</p>
                        <p className="text-lg font-semibold text-rose-900">{dokumente.filter(d => d.typ === 'RECHNUNG').length}</p>
                    </div>
                </div>
                <Button
                    size="sm"
                    onClick={() => setZeigtHochladen(true)}
                    className="bg-rose-600 text-white hover:bg-rose-700 ml-4"
                >
                    <Upload className="w-4 h-4 mr-2" />
                    Dokument hochladen
                </Button>
            </div>

            {/* Dokumentenketten */}
            {ketten.length > 0 && (
                <div className="space-y-4">
                    <h3 className="text-sm font-semibold text-slate-700 uppercase tracking-wide flex items-center gap-2">
                        <Link2 className="w-4 h-4" />
                        Dokumentenketten ({ketten.length})
                    </h3>
                    {ketten.map(kette => (
                        <DokumentenKette
                            key={kette.id}
                            kette={kette}
                            onBearbeiten={handleDokumentSelect}
                            onNavigate={navigate}
                            onDokumentHinzufuegen={() => setKettenSuche({ dokumente: kette.dokumente, einzeldokument: false })}
                            positionsTreffer={positionsTreffer}
                            suchbegriff={suche}
                        />
                    ))}
                </div>
            )}

            {/* Einzeldokumente */}
            {einzelDokumente.length > 0 && (
                <div className="space-y-4">
                    <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
                        <h3 className="text-sm font-semibold text-slate-700 uppercase tracking-wide flex items-center gap-2">
                            <FileText className="w-4 h-4" />
                            Einzeldokumente ({einzelDokumente.length})
                        </h3>
                        {/* Sortierleiste */}
                        <div className="flex items-center gap-1 flex-wrap">
                            <span className="text-xs text-slate-400 mr-1">Sortieren:</span>
                            {[
                                { field: 'nummer' as SortFeld, label: 'Nr.' },
                                { field: 'datum' as SortFeld, label: 'Datum' },
                                { field: 'betrag' as SortFeld, label: 'Betrag' },
                                { field: 'typ' as SortFeld, label: 'Typ' },
                            ].map(({ field, label }) => {
                                const isActive = sortField === field;
                                const SortIcon = isActive
                                    ? (sortDirection === 'asc' ? ArrowUp : ArrowDown)
                                    : ArrowUpDown;
                                return (
                                    <button
                                        key={field}
                                        onClick={() => handleSort(field)}
                                        className={cn(
                                            "flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-medium transition-colors",
                                            isActive
                                                ? "bg-rose-100 text-rose-700 border border-rose-200"
                                                : "bg-slate-100 text-slate-500 hover:bg-slate-200 border border-transparent"
                                        )}
                                    >
                                        {label}
                                        <SortIcon className="w-3 h-3" />
                                    </button>
                                );
                            })}
                        </div>
                    </div>
                    <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
                        {einzelDokumente.map(dok => (
                            <DokumentKarte
                                key={dok.id}
                                dokument={dok}
                                onBearbeiten={() => handleDokumentSelect(dok)}
                                onNavigate={navigate}
                                onZuKetteZuordnen={istVorschlagsTyp(dok.typ) ? () => setKettenSuche({ dokumente: [dok], einzeldokument: true }) : undefined}
                                onDelete={isAdmin ? () => handleLoescheDokument(dok) : undefined}
                                treffer={positionsTreffer.get(dok.id)}
                                suchbegriff={suche}
                            />
                        ))}
                    </div>

                </div>
            )}

            {/* Empty State */}
            {dokumente.length === 0 && (
                <div className="text-center py-12 text-slate-500">
                    <FileText className="w-12 h-12 mx-auto mb-3 text-slate-300" />
                    <p>Keine Dokumente vorhanden</p>
                    <p className="text-sm mt-1">Dokumente werden automatisch aus E-Mail-Anhängen erstellt</p>
                </div>
            )}

            {/* No Results */}
            {dokumente.length > 0 && filteredDokumente.length === 0 && (
                <div className="text-center py-8 text-slate-500">
                    <Search className="w-8 h-8 mx-auto mb-2 text-slate-300" />
                    <p>Keine Dokumente gefunden</p>
                    <Button variant="ghost" size="sm" onClick={() => { setSearchQuery(""); setFilterTyp(""); }} className="mt-2">
                        Filter zurücksetzen
                    </Button>
                </div>
            )}

            {/* Dokument Detail Modal */}
            <LieferantDokumentModal
                isOpen={showDokumentModal || verlinkt.dokument !== null}
                onClose={() => {
                    setShowDokumentModal(false);
                    if (verlinkt.dokument) verlinkt.schliesse();
                }}
                dokument={verlinkt.dokument ?? selectedDokument}
                lieferantId={lieferantId}
                onSave={(updated, { zuordnungGeaendert }) => {
                    setDokumente(prev => prev.map(d => d.id === updated.id ? updated : d));
                    // Die neue Zuordnung steht erst nach dem Neuladen an der Karte (still, ohne Ladeanzeige).
                    if (zuordnungGeaendert) void loadDokumente({ still: true });
                }}
                onNachPositionen={(dok) => setZuordnungDokument(dok)}
                zuordnungStand={zuordnungStand}
                verlinkt={verlinkt.dokument !== null}
            />

            {zeigtHochladen && (
                <LieferantHochladenFenster
                    lieferantId={lieferantId}
                    onClose={() => setZeigtHochladen(false)}
                    onGespeichert={(neu) => {
                        setDokumente(prev => prependUniqueById(prev, [neu]));
                        // Still: Die Ladeanzeige würde das Fenster mit dem Rest einer Sammel-PDF schließen.
                        void loadDokumente({ still: true });
                    }}
                />
            )}

            {/* Dokument einer Kette zuordnen */}
            {suchKette && (
                <DokumentSuchenDialog
                    kette={suchKette}
                    einzeldokument={kettenSuche?.einzeldokument ?? false}
                    onClose={() => setKettenSuche(null)}
                    onVerknuepft={() => {
                        setKettenSuche(null);
                        void loadDokumente();
                    }}
                />
            )}

            {/* Aufteilung nach Positionen – steht im DOM nach dem Bearbeiten-Fenster und liegt
                bei gleichem z-Index darüber, wenn es von dort geöffnet wird. */}
            {zuordnungDokument && zuordnungDokument.geschaeftsdaten && (
                <ZuordnungModal
                    geschaeftsdokumentId={zuordnungDokument.id}
                    dokumentTyp={zuordnungDokument.typ}
                    dokumentNummer={zuordnungDokument.geschaeftsdaten.dokumentNummer}
                    lieferantName={lieferantName ?? null}
                    pdfUrl={zuordnungDokument.url ?? null}
                    onClose={() => setZuordnungDokument(null)}
                    onSuccess={() => {
                        setZuordnungDokument(null);
                        setZuordnungStand(stand => stand + 1);
                        // Still: Die Ladeanzeige ersetzt den Reiter und schlösse ein offenes Bearbeiten-Fenster.
                        void loadDokumente({ still: true });
                    }}
                />
            )}
        </div>
    );
}
