import { useId } from 'react';
import { Button } from '../../../components/ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { EmailEntityDocumentPicker } from '../../../components/EmailEntityDocumentPicker';
import type { ProjektDokument } from '../../../types';

interface VorgangDateienDialogProps {
    anfrage: boolean;
    dokumente: ProjektDokument[];
    bautagebuch: ProjektDokument[];
    laedt: boolean;
    gewaehlteIds: Set<number>;
    ladendeIds: Set<number>;
    onUmschalten: (dokument: ProjektDokument) => void;
    onSchliessen: () => void;
}

/** Auswahl der Dateien aus Projekt bzw. Anfrage als Anhang; Escape oder X lassen die Auswahl stehen. */
export function VorgangDateienDialog(p: VorgangDateienDialogProps) {
    const titelId = useId();
    return (
        <Dialog open onOpenChange={p.onSchliessen} aria-labelledby={titelId} aria-describedby={`${titelId}-hinweis`}
            className="h-[82vh] w-full max-w-5xl overflow-hidden p-0">
            <DialogContent className="gap-0">
                <DialogHeader className="space-y-0 border-b border-slate-200 py-4 pl-5 pr-14">
                    <DialogTitle id={titelId} className="text-base leading-normal text-slate-900">{p.anfrage ? 'Anfrage-Dateien' : 'Projekt-Dateien'}</DialogTitle>
                    <p id={`${titelId}-hinweis`} className="mt-1 text-xs text-slate-500">Dateien anklicken, um sie als E-Mail-Anhang auszuwählen.</p>
                </DialogHeader>
                <div className="min-h-0 flex-1 overflow-y-auto p-4">
                    <EmailEntityDocumentPicker
                        documents={p.dokumente}
                        loading={p.laedt}
                        selectedIds={p.gewaehlteIds}
                        loadingIds={p.ladendeIds}
                        onToggle={p.onUmschalten}
                        bautagebuchDocuments={p.bautagebuch}
                    />
                </div>
                <div className="flex shrink-0 items-center justify-between border-t border-slate-200 bg-slate-50 px-5 py-3">
                    <span className="text-xs text-slate-500">{p.gewaehlteIds.size} Datei(en) ausgewählt</span>
                    <Button type="button" onClick={p.onSchliessen}>Auswahl übernehmen</Button>
                </div>
            </DialogContent>
        </Dialog>
    );
}
