import { useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { RefreshCw, FolderPlus, Plus, Percent, Cuboid } from "lucide-react";
import { Button } from "../components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogFooter } from "../components/ui/dialog";
import { cn } from "../lib/utils";
import { CategoryTreeModal } from "../components/CategoryTreeModal";
import { CreateArticleModal } from "../components/CreateArticleModal";
import { PageLayout } from "../components/layout/PageLayout";
import { ArtikelSuche, type ArtikelSucheHandle } from "../components/artikel/ArtikelSuche";
import { AufschlaegeDialog } from "../features/aufschlaege/AufschlaegeDialog";
import { useDarfAufschlaegeAendern } from "../features/aufschlaege/useDarfAufschlaegeAendern";
import { WerkstoffPflege } from "../components/artikel/WerkstoffPflege";

// ==================== MAIN COMPONENT ====================

export default function ArtikelEditor() {
    const navigate = useNavigate();
    // Filterleiste und Trefferliste stecken in ArtikelSuche - dieselbe Suche nutzt
    // das Auswahlfenster im Dokument-Editor. Hier bleibt nur das Seitengeruest.
    const sucheRef = useRef<ArtikelSucheHandle>(null);
    // Der Aktualisieren-Knopf steht in der Kopfzeile, die Liste eine Ebene tiefer:
    // Damit sein Spinner mitlaeuft, meldet die Suche ihren Ladezustand herauf.
    const [loading, setLoading] = useState(false);

    // Modals state
    const [showCategoryManagerModal, setShowCategoryManagerModal] = useState(false);
    const [showCreateModal, setShowCreateModal] = useState(false);
    // Aufschläge sind eine Preisregel: Knopf und Fenster gibt es nur für Benutzer mit dem Recht „Aufschläge ändern“
    const darfAufschlaegeAendern = useDarfAufschlaegeAendern();
    const [showAufschlaege, setShowAufschlaege] = useState(false);
    // Werkstoffe gehören nur zu Artikeln und werden deshalb hier neben den Kategorien gepflegt
    const [showWerkstoffe, setShowWerkstoffe] = useState(false);
    // Nach Änderungen an den Werkstoffen lädt die Suche ihre Filterlisten neu (die Filter selbst stehen in der Adresszeile und bleiben)
    const [sucheSchluessel, setSucheSchluessel] = useState(0);
    const werkstoffeGeaendert = useRef(false);
    const werkstoffFensterSchliessen = () => {
        setShowWerkstoffe(false);
        if (werkstoffeGeaendert.current) {
            werkstoffeGeaendert.current = false;
            setSucheSchluessel(k => k + 1);
        }
    };

    return (
        <PageLayout
            ribbonCategory="Katalog"
            title="Artikelübersicht"
            subtitle="Verwaltung der Artikel und Preise."
            actions={
                <>
                    <Button size="sm" className="bg-rose-600 text-white hover:bg-rose-700" onClick={() => setShowCreateModal(true)}>
                        <Plus className="w-4 h-4 mr-2" />
                        Neu
                    </Button>
                    <Button
                        variant="outline"
                        size="sm"
                        className="border-rose-300 text-rose-700 hover:bg-rose-50"
                        onClick={() => setShowCategoryManagerModal(true)}
                    >
                        <FolderPlus className="w-4 h-4 mr-2" />
                        Kategorien bearbeiten
                    </Button>
                    {darfAufschlaegeAendern && (
                        <Button
                            variant="outline"
                            size="sm"
                            className="border-rose-300 text-rose-700 hover:bg-rose-50"
                            onClick={() => setShowAufschlaege(true)}
                        >
                            <Percent className="w-4 h-4 mr-2" aria-hidden="true" />
                            Aufschläge
                        </Button>
                    )}
                    <Button
                        variant="outline"
                        size="sm"
                        className="border-rose-300 text-rose-700 hover:bg-rose-50"
                        onClick={() => setShowWerkstoffe(true)}
                    >
                        <Cuboid className="w-4 h-4 mr-2" aria-hidden="true" />
                        Werkstoffe pflegen
                    </Button>
                    <Button variant="outline" size="sm" onClick={() => sucheRef.current?.neuLaden()}>
                        <RefreshCw className={cn("w-4 h-4 mr-2", loading && "animate-spin")} />
                        Neu laden
                    </Button>
                </>
            }
        >
            {/* Die Artikelverwaltung haelt ihre Suche in der Adresszeile: Filter
                ueberleben einen Reload und lassen sich als Link weitergeben. */}
            <ArtikelSuche key={sucheSchluessel} ref={sucheRef} urlSync onLadezustand={setLoading} />

            {/* Modals */}
            {showCreateModal && (
                <CreateArticleModal
                    onClose={() => setShowCreateModal(false)}
                    // Gleich auf die Seite des neuen Artikels: Dort geht es mit Preisen und
                    // Angebotstexten weiter. "Zurueck" fuehrt wieder auf die Liste mit ihrer Suche.
                    onSave={(artikel) => {
                        setShowCreateModal(false);
                        navigate(`/artikel/${encodeURIComponent(artikel.id)}`, { state: { vonListe: true } });
                    }}
                />
            )}
            {showCategoryManagerModal && (
                <CategoryTreeModal
                    mode="manage"
                    onClose={() => setShowCategoryManagerModal(false)}
                />
            )}
            {darfAufschlaegeAendern && showAufschlaege && (
                <AufschlaegeDialog
                    onSchliessen={() => setShowAufschlaege(false)}
                    // Die Liste zeigt danach die neuen Preisvorschläge.
                    onGespeichert={() => { setShowAufschlaege(false); sucheRef.current?.neuLaden(); }}
                />
            )}
            <Dialog open={showWerkstoffe} onOpenChange={(offen) => { if (offen) setShowWerkstoffe(true); else werkstoffFensterSchliessen(); }} className="w-full max-w-5xl max-h-[90vh]" aria-labelledby="artikel-werkstoffe-titel">
                <DialogContent>
                    <DialogHeader>
                        <DialogTitle id="artikel-werkstoffe-titel">Werkstoffe</DialogTitle>
                        <DialogDescription>Die Auswahlliste „Werkstoff“ am Artikel: Stahl, Edelstahl, Aluminium und was du sonst verarbeitest.</DialogDescription>
                    </DialogHeader>
                    <div className="min-h-0 flex-1 overflow-y-auto -m-1 p-1">
                        {showWerkstoffe && <WerkstoffPflege onGeaendert={() => { werkstoffeGeaendert.current = true; }} />}
                    </div>
                    <DialogFooter>
                        <Button variant="outline" size="sm" onClick={werkstoffFensterSchliessen}>Schließen</Button>
                    </DialogFooter>
                </DialogContent>
            </Dialog>
        </PageLayout>
    );
}
