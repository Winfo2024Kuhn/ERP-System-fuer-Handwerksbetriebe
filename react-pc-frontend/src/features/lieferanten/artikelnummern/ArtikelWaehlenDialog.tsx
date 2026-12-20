import { useId } from 'react';
import { Loader2 } from 'lucide-react';
import { ArtikelSuche } from '../../../components/artikel/ArtikelSuche';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import type { Artikel } from '../../../types';

interface Props {
    offen: boolean;
    /** Artikelnummer des Lieferanten, für die ein Artikel gesucht wird. */
    nummer: string;
    /** Während des Zuordnens sind Auswahl und Abbrechen gesperrt. */
    sendet: boolean;
    onSchliessen: () => void;
    onWaehlen: (artikel: Artikel) => void;
}

/**
 * Einen eigenen Artikel für eine neue Artikelnummer des Lieferanten wählen.
 * Nutzt die Suche der Materialverwaltung; ein Klick auf die Zeile wählt den Artikel.
 */
export function ArtikelWaehlenDialog({ offen, nummer, sendet, onSchliessen, onWaehlen }: Props) {
    const titelId = useId();
    const waehlen = (artikel: Artikel) => { if (!sendet) onWaehlen(artikel); };
    return (
        <Dialog
            open={offen}
            onOpenChange={(auf) => { if (!auf && !sendet) onSchliessen(); }}
            aria-labelledby={titelId}
            className="w-full max-w-5xl h-[85vh]"
        >
            <DialogContent>
                <DialogHeader>
                    <DialogTitle id={titelId}>Artikel für Nr. {nummer} wählen</DialogTitle>
                    <DialogDescription>
                        Klick auf eine Zeile ordnet den Artikel zu. Die Nummer wird am Artikel gespeichert, der Preis aus dem neuesten Beleg übernommen.
                    </DialogDescription>
                </DialogHeader>
                {/* onZeilenKlick ist Pflicht: Ohne ihn öffnet ein Klick auf die Zeile die Detailseite des Artikels.
                    Bewusst ohne zeilenAktion: Die Zeile selbst ist der Knopf, ein Knopf darin wäre verschachtelt.
                    Einzelauswahl: Die Zeile heißt „… auswählen“, nicht „an- oder abwählen“. */}
                <div className="flex-1 min-h-0 overflow-y-auto -m-1 p-1" aria-busy={sendet}>
                    <ArtikelSuche urlSync={false} seitenGroesse={20} onZeilenKlick={waehlen} zeilenBeschriftung="auswaehlen" />
                </div>
                <DialogFooter>
                    {sendet && (
                        <span className="flex items-center gap-2 text-sm text-slate-500" role="status">
                            <Loader2 className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" />
                            Wird zugeordnet …
                        </span>
                    )}
                    <Button variant="outline" size="sm" onClick={onSchliessen} disabled={sendet}>
                        Abbrechen
                    </Button>
                </DialogFooter>
            </DialogContent>
        </Dialog>
    );
}
