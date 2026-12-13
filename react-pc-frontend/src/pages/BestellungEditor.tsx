import { useState } from "react";
import { Package, RefreshCw } from "lucide-react";
import { Button } from "../components/ui/button";
import { Card } from "../components/ui/card";
import { PageLayout } from '../components/layout/PageLayout';
import { cn } from "../lib/utils";
import { BestellungEmailModal } from '../features/bestellungen/bedarf/BestellungEmailModal';
import { LieferantGruppeCard } from '../features/bestellungen/bedarf/LieferantGruppeCard';
import { LADEFEHLER_TEXT, useOffeneBestellungen } from '../features/bestellungen/bedarf/useOffeneBestellungen';
import { VerbindungsHinweis } from '../components/ui/lade-anzeige';

/** Seite „Bedarf“: offene Bestellpositionen je Lieferant. Teile und Logik in `features/bestellungen/bedarf/`. */
export default function BestellungEditor() {
    const { gruppen, loading, fehler, neuLaden, bestelltSetzen, inArbeit } = useOffeneBestellungen();
    const [emailModal, setEmailModal] = useState<{ lieferantId: number; lieferantName: string } | null>(null);

    return (
        <PageLayout
            ribbonCategory="Einkauf"
            title="Bestellungen"
            subtitle="Offene Bestellungen nach Lieferanten verwalten und versenden."
            actions={
                <Button variant="outline" size="sm" onClick={neuLaden} disabled={loading}>
                    <RefreshCw className={cn("w-4 h-4 mr-2", loading && "animate-spin")} />
                    Aktualisieren
                </Button>
            }
        >
            {loading ? (
                <div className="flex items-center justify-center py-12">
                    <RefreshCw className="w-8 h-8 text-rose-600 animate-spin" />
                </div>
            ) : fehler ? (
                <Card className="p-12 flex justify-center">
                    <VerbindungsHinweis text={LADEFEHLER_TEXT} onErneut={() => void neuLaden()} />
                </Card>
            ) : gruppen.length === 0 ? (
                <Card className="p-12 text-center">
                    <Package className="w-16 h-16 text-slate-300 mx-auto mb-4" />
                    <p className="text-slate-500 text-lg">Keine offenen Bestellungen vorhanden.</p>
                </Card>
            ) : (
                <div className="space-y-6">
                    {gruppen.map((gruppe) => (
                        <LieferantGruppeCard
                            key={gruppe.lieferantId || gruppe.lieferantName || 'ohne-lieferant'}
                            gruppe={gruppe}
                            onToggleBestellt={bestelltSetzen}
                            inArbeit={inArbeit}
                            onEmailClick={(lieferantId, lieferantName) => setEmailModal({ lieferantId, lieferantName })}
                        />
                    ))}
                </div>
            )}

            {emailModal && (
                <BestellungEmailModal
                    isOpen={true}
                    onClose={() => setEmailModal(null)}
                    lieferantId={emailModal.lieferantId}
                    lieferantName={emailModal.lieferantName}
                    onSuccess={neuLaden}
                />
            )}
        </PageLayout>
    );
}
