import { useId } from 'react';
import { File } from 'lucide-react';
import DocumentPreviewModal from '../../../components/DocumentPreviewModal';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '../../../components/ui/dialog';
import { ImageViewer } from '../../../components/ui/image-viewer';
import { dateiSymbolUrl } from '../../../lib/dateiSymbol';
import type { BestellAnhang } from './bedarfTypen';
import { istBildDatei, istPdfDatei } from './dateiArt';

interface Props {
    file: BestellAnhang | null;
    onClose: () => void;
}

/**
 * Vorschau eines zusätzlichen Anhangs im Bestell-Dialog: Bilder im `ImageViewer`,
 * PDFs im `DocumentPreviewModal` (beide liegen von selbst über dem Dialog), andere
 * Dateien als kleiner Dialog mit Dateisymbol.
 */
export function BestellAnhangVorschau({ file, onClose }: Props) {
    const titelId = useId();
    if (!file) return null;

    const filename = file.file.name;
    if (istBildDatei(filename) && file.previewUrl) {
        return <ImageViewer src={file.previewUrl} alt={filename} onClose={onClose} />;
    }
    if (istPdfDatei(filename) && file.previewUrl) {
        return <DocumentPreviewModal doc={{ url: file.previewUrl, title: filename }} isPdf onClose={onClose} />;
    }

    const iconUrl = dateiSymbolUrl(filename);
    return (
        <Dialog open onOpenChange={offen => { if (!offen) onClose(); }} aria-labelledby={titelId} className="w-full max-w-md">
            <DialogContent>
                <DialogHeader className="pr-10">
                    <DialogTitle id={titelId} className="truncate">{filename}</DialogTitle>
                </DialogHeader>
                <div className="text-center py-6">
                    {iconUrl ? (
                        <img src={iconUrl} alt="" className="w-24 h-24 mx-auto mb-4 object-contain" />
                    ) : (
                        <File className="w-24 h-24 mx-auto mb-4 text-slate-400" aria-hidden="true" />
                    )}
                    <p className="text-slate-600">Vorschau nicht verfügbar</p>
                </div>
            </DialogContent>
        </Dialog>
    );
}
