import { Download, File } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '../../components/ui/dialog';
import { ImageViewer } from '../../components/ui/image-viewer';
import { PdfCanvasViewer } from '../../components/ui/PdfCanvasViewer';
import { isImageAttachment, type EmailAttachment, type EmailItem } from './emailCenterModel';

const anhangName = (anhang: EmailAttachment) => anhang.originalFilename || anhang.filename || anhang.storedFilename || '';

export interface AnhangVorschau { url: string; type: 'image' | 'pdf'; name: string }

/** Vorschau eines Anhangs der geöffneten Mail: Bilder als Galerie, PDFs und anderes im Dialog. */
export function EmailAnhangVorschau({ email, vorschau, onSchliessen }: {
    email: EmailItem | null; vorschau: AnhangVorschau | null; onSchliessen: () => void;
}) {
    if (vorschau?.type === 'image') {
        // Alle Bilder der Mail, auch inline gesendete: Sie stehen als Anhang da, nicht im Text.
        const bilder = (email?.attachments ?? []).filter(anhang => isImageAttachment(anhangName(anhang)))
            .map(anhang => ({ url: `/api/emails/${email?.id}/attachments/${anhang.id}`, name: anhangName(anhang) || 'Bild' }));
        return <ImageViewer src={vorschau.url} alt={vorschau.name} onClose={onSchliessen} images={bilder}
            startIndex={bilder.findIndex(bild => bild.url === vorschau.url)} />;
    }
    const herunterladen = () => {
        if (!vorschau?.url) return;
        const link = document.createElement('a');
        link.href = vorschau.url;
        link.download = vorschau.name;
        link.click();
    };
    return (
        <Dialog open={!!vorschau} onOpenChange={offen => { if (!offen) onSchliessen(); }}>
            <DialogContent className="max-w-[95vw] w-[95vw] h-[95vh] flex flex-col">
                <DialogHeader className="shrink-0 pr-10">
                    <DialogTitle className="flex items-center gap-3">
                        <span className="truncate flex-1">{vorschau?.name}</span>
                        <Button variant="outline" size="sm" onClick={herunterladen}>
                            <Download className="w-4 h-4 mr-1" />Herunterladen
                        </Button>
                    </DialogTitle>
                </DialogHeader>
                <div className="flex-1 min-h-0 rounded-lg overflow-y-auto overflow-x-hidden border border-slate-200 bg-slate-100">
                    {vorschau?.type === 'pdf' ? (
                        <PdfCanvasViewer url={vorschau.url} herunterladenVorhanden className="w-full" />
                    ) : (
                        <div className="flex items-center justify-center h-full text-center text-slate-500">
                            <File className="w-16 h-16 mx-auto mb-4" />
                            <p>Keine Vorschau verfügbar</p>
                        </div>
                    )}
                </div>
            </DialogContent>
        </Dialog>
    );
}
