/**
 * Vorschau der Projekt-Dateien über die Pflicht-Bausteine: Bilder im ImageViewer
 * (Galerie), PDFs im DocumentPreviewModal, sonst ein kleiner Dialog.
 * DSGVO: nur Dummy-Daten.
 */
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { ProjektDokument } from '../../types';
import { ProjektDokumentVorschau } from './ProjektDokumentVorschau';

vi.mock('../ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const dok = (teil: Partial<ProjektDokument>) =>
    ({ id: 1, originalDateiname: 'a.pdf', url: '/api/dokumente/1', dokumentGruppe: 'BILDER', ...teil }) as ProjektDokument;

function zeige(doc: ProjektDokument, extra: Partial<Parameters<typeof ProjektDokumentVorschau>[0]> = {}) {
    const props = { onClose: vi.fn(), onOpenExternal: vi.fn(), onDownload: vi.fn(), ...extra };
    render(<ProjektDokumentVorschau doc={doc} {...props} />);
    return props;
}

describe('ProjektDokumentVorschau', () => {
    it('zeigt ein Bild im ImageViewer und blättert durch die Bilder der Liste', async () => {
        const bilder = [
            dok({ id: 1, originalDateiname: 'Gelaender-vorher.jpg', url: '/api/dokumente/1' }),
            dok({ id: 2, originalDateiname: 'Gelaender-nachher.jpg', url: '/api/dokumente/2' }),
        ];
        const { onClose } = zeige(bilder[1], { allImageDocs: bilder });

        expect(screen.getByRole('dialog', { name: 'Gelaender-nachher.jpg' })).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'In neuem Tab öffnen' })).toHaveAttribute('href', '/api/dokumente/2');
        await userEvent.click(screen.getByRole('button', { name: 'Vorheriges Bild' }));
        expect(screen.getByRole('dialog', { name: 'Gelaender-vorher.jpg' })).toBeInTheDocument();

        await userEvent.keyboard('{Escape}');
        expect(onClose).toHaveBeenCalled();
    });

    it('zeigt ein PDF im DocumentPreviewModal, Escape schließt', async () => {
        const { onClose } = zeige(dok({ originalDateiname: 'Aufmass.pdf', url: '/api/dokumente/7' }));

        expect(screen.getByRole('dialog', { name: 'Aufmass.pdf' })).toBeInTheDocument();
        expect(screen.getByTestId('pdf')).toHaveTextContent('/api/dokumente/7');
        await userEvent.keyboard('{Escape}');
        expect(onClose).toHaveBeenCalled();
    });

    it('bietet für andere Dateien Herunterladen und In neuem Tab öffnen in einem kleinen Dialog', async () => {
        const { onClose, onDownload, onOpenExternal } = zeige(dok({ originalDateiname: 'Angebot.docx' }));

        const dialog = screen.getByRole('dialog', { name: 'Angebot.docx' });
        expect(dialog).toHaveTextContent('Diese Datei kann nicht direkt angezeigt werden.');
        await userEvent.click(screen.getByRole('button', { name: 'Herunterladen' }));
        expect(onDownload).toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'In neuem Tab öffnen' }));
        expect(onOpenExternal).toHaveBeenCalled();

        await userEvent.keyboard('{Escape}');
        expect(onClose).toHaveBeenCalled();
    });

    it('öffnet Dateien mit Netzwerkpfad im Programm', async () => {
        zeige(dok({ originalDateiname: 'Treppe.sza', netzwerkPfad: '\\\\SERVER\\Projekte\\Treppe.sza' }));
        expect(screen.getByRole('button', { name: 'Im Programm öffnen' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'In neuem Tab öffnen' })).not.toBeInTheDocument();
    });
});
