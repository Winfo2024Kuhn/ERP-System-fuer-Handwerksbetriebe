import { useId } from 'react';
import { Download, ExternalLink, File } from 'lucide-react';
import DocumentPreviewModal from '../DocumentPreviewModal';
import { Button } from '../ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '../ui/dialog';
import { ImageViewer } from '../ui/image-viewer';
import { dateiSymbolUrl } from '../../lib/dateiSymbol';
import type { ProjektDokument } from '../../types';
import { isImageFile, isPdfFile, openViaNetworkPath, shouldOpenViaNetwork } from './projektDokumentArt';

interface ProjektDokumentVorschauProps {
    doc: ProjektDokument;
    onClose: () => void;
    onOpenExternal: () => void;
    onDownload: () => void;
    /** Alle Bilder der Liste: Im `ImageViewer` lässt sich dazwischen blättern. */
    allImageDocs?: ProjektDokument[];
}

/**
 * Vorschau eines Projekt-Dokuments über die Pflicht-Bausteine: Bilder im `ImageViewer`
 * (Galerie), PDFs im `DocumentPreviewModal`, andere Dateien als kleiner `Dialog` mit
 * Herunterladen und Öffnen (im Programm über den Netzwerkpfad, sonst in neuem Tab).
 * Escape, Fokus und Namen bringen die Bausteine mit.
 */
export function ProjektDokumentVorschau({ doc, onClose, onOpenExternal, onDownload, allImageDocs }: ProjektDokumentVorschauProps) {
    const titelId = useId();

    if (isImageFile(doc)) {
        const bilder = allImageDocs ?? [];
        return (
            <ImageViewer
                src={doc.url}
                alt={doc.originalDateiname}
                onClose={onClose}
                images={bilder.map(d => ({ url: d.url, name: d.originalDateiname }))}
                startIndex={bilder.findIndex(d => d.id === doc.id)}
                inNeuemTab
            />
        );
    }
    if (isPdfFile(doc)) {
        return <DocumentPreviewModal doc={{ url: doc.url, title: doc.originalDateiname }} isPdf onClose={onClose} />;
    }

    const iconUrl = dateiSymbolUrl(doc.originalDateiname);
    const imProgramm = shouldOpenViaNetwork(doc) && !!doc.netzwerkPfad;
    const imProgrammOeffnen = () => {
        if (!openViaNetworkPath(doc)) onOpenExternal();
    };

    return (
        <Dialog open onOpenChange={offen => { if (!offen) onClose(); }} aria-labelledby={titelId} className="w-full max-w-lg">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={titelId} className="truncate leading-normal" title={doc.originalDateiname}>
                        {doc.originalDateiname}
                    </DialogTitle>
                </DialogHeader>
                <div className="flex flex-col items-center justify-center py-6">
                    {iconUrl ? (
                        <img src={iconUrl} alt="" className="w-32 h-32 object-contain mb-6" />
                    ) : (
                        <File className="w-24 h-24 text-slate-300 mb-6" aria-hidden="true" />
                    )}
                    <p className="text-sm text-slate-600 mb-6">
                        Diese Datei kann nicht direkt angezeigt werden.
                    </p>
                    <div className="flex gap-3">
                        <Button onClick={onDownload}>
                            <Download className="w-4 h-4 mr-2" />
                            Herunterladen
                        </Button>
                        {imProgramm ? (
                            <Button variant="outline" onClick={imProgrammOeffnen}>
                                <ExternalLink className="w-4 h-4 mr-2" />
                                Im Programm öffnen
                            </Button>
                        ) : (
                            <Button variant="outline" onClick={onOpenExternal}>
                                <ExternalLink className="w-4 h-4 mr-2" />
                                In neuem Tab öffnen
                            </Button>
                        )}
                    </div>
                </div>
            </DialogContent>
        </Dialog>
    );
}
