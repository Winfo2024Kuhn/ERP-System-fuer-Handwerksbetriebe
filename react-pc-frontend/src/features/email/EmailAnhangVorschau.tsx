import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { ImageViewer } from '../../components/ui/image-viewer';
import { isImageAttachment, type EmailAttachment, type EmailItem } from './emailCenterModel';

const anhangName = (anhang: EmailAttachment) => anhang.originalFilename || anhang.filename || anhang.storedFilename || '';

export interface AnhangVorschau { url: string; type: 'image' | 'pdf'; name: string }

/**
 * Die eine Anhang-Vorschau für E-Mails (E-Mail-Center, Verlauf im Reiter, Formular): Bilder im
 * `ImageViewer`, PDFs im `DocumentPreviewModal`. Beide liegen als eigene Ebene über allem;
 * Escape schließt nur sie, danach steht der Fokus wieder auf dem Anhang.
 *
 * Mit `email` blättert die Bildvorschau durch alle Bilder der Mail, ohne zeigt sie nur das gewählte.
 */
export function EmailAnhangVorschau({ email, vorschau, onSchliessen }: {
    email?: EmailItem | null; vorschau: AnhangVorschau | null; onSchliessen: () => void;
}) {
    if (!vorschau) return null;
    if (vorschau.type === 'pdf') {
        return <DocumentPreviewModal doc={{ url: vorschau.url, title: vorschau.name }} isPdf onClose={onSchliessen} />;
    }
    // Alle Bilder der Mail, auch inline gesendete: Sie stehen als Anhang da, nicht im Text.
    const bilder = (email?.attachments ?? []).filter(anhang => isImageAttachment(anhangName(anhang)))
        .map(anhang => ({ url: `/api/emails/${email?.id}/attachments/${anhang.id}`, name: anhangName(anhang) || 'Bild' }));
    return <ImageViewer src={vorschau.url} alt={vorschau.name} onClose={onSchliessen} images={bilder}
        startIndex={bilder.findIndex(bild => bild.url === vorschau.url)} />;
}
