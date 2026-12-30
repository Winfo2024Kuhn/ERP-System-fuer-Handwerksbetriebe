import { useState } from 'react';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { Dialog } from '../../components/ui/dialog';
import { EmailAnhangVorschau, type AnhangVorschau } from './EmailAnhangVorschau';

vi.mock('../../components/ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <p>PDF {url}</p> }));
vi.mock('../../components/ui/image-viewer', () => ({
    ImageViewer: ({ images, startIndex }: { images: { url: string }[]; startIndex: number }) =>
        <p>Bilder {images.map(bild => bild.url).join(',')} ab {startIndex}</p>,
}));

const mail: EmailItem = {
    id: 5, type: 'EMAIL', direction: 'IN', htmlBody: '<p><img src="cid:logo123@firma"></p>',
    attachments: [
        { id: 1, originalFilename: 'logo.png', contentId: '<logo123@firma>' },
        { id: 2, originalFilename: 'aufmass.jpg' },
        { id: 3, originalFilename: 'skizze.png', inline: true },
        { id: 4, originalFilename: 'foto.jpg' },
    ],
};

describe('EmailAnhangVorschau', () => {
    it('zeigt alle Bilder als Galerie, auch inline oder per cid verwiesene, ab dem gewählten', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={{ url: '/api/emails/5/attachments/4', type: 'image', name: 'foto.jpg' }} onSchliessen={vi.fn()} />);
        expect(screen.getByText('Bilder /api/emails/5/attachments/1,/api/emails/5/attachments/2,/api/emails/5/attachments/3,/api/emails/5/attachments/4 ab 3')).toBeInTheDocument();
    });

    it('zeigt PDFs in der Dokumentvorschau mit Dateinamen und „Herunterladen“', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={{ url: '/api/emails/5/attachments/9', type: 'pdf', name: 'Rechnung.pdf' }} onSchliessen={vi.fn()} />);
        const vorschau = screen.getByRole('dialog', { name: 'Rechnung.pdf' });
        expect(within(vorschau).getByText('PDF /api/emails/5/attachments/9')).toBeInTheDocument();
        expect(within(vorschau).getByRole('button', { name: 'Herunterladen' })).toBeInTheDocument();
        expect(within(vorschau).getByRole('button', { name: 'Vorschau schließen' })).toHaveFocus();
    });

    it('zeigt ohne geöffnete Mail (Formular) nur das gewählte Bild', () => {
        render(<EmailAnhangVorschau vorschau={{ url: 'blob:http://localhost/1', type: 'image', name: 'foto.jpg' }} onSchliessen={vi.fn()} />);
        expect(screen.getByText('Bilder ab -1')).toBeInTheDocument();
    });

    it('schließt mit Escape nur die Vorschau und stellt den Fokus zurück auf den Anhang', async () => {
        const verlaufSchliessen = vi.fn();
        function Seite() {
            const [vorschau, setVorschau] = useState<AnhangVorschau | null>(null);
            return (
                <Dialog open onOpenChange={verlaufSchliessen} aria-label="Mail">
                    <button onClick={() => setVorschau({ url: '/api/emails/5/attachments/9', type: 'pdf', name: 'Rechnung.pdf' })}>Anhang</button>
                    <EmailAnhangVorschau email={mail} vorschau={vorschau} onSchliessen={() => setVorschau(null)} />
                </Dialog>
            );
        }
        const user = userEvent.setup();
        render(<Seite />);
        await user.click(screen.getByRole('button', { name: 'Anhang' }));
        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: 'Rechnung.pdf' })).toBeNull();
        expect(screen.getByRole('dialog', { name: 'Mail' })).toBeInTheDocument();
        expect(verlaufSchliessen).not.toHaveBeenCalled();
        await waitFor(() => expect(screen.getByRole('button', { name: 'Anhang' })).toHaveFocus());
    });

    it('zeigt ohne Vorschau nichts', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={null} onSchliessen={vi.fn()} />);
        expect(screen.queryByRole('dialog')).toBeNull();
    });
});
