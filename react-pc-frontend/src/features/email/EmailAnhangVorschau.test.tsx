import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { EmailAnhangVorschau } from './EmailAnhangVorschau';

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

    it('zeigt PDFs im Dialog mit „Herunterladen“', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={{ url: '/api/emails/5/attachments/9', type: 'pdf', name: 'Rechnung.pdf' }} onSchliessen={vi.fn()} />);
        expect(screen.getByRole('dialog')).toHaveTextContent('Rechnung.pdf');
        expect(screen.getByText('PDF /api/emails/5/attachments/9')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Herunterladen' })).toBeInTheDocument();
    });

    it('zeigt ohne Vorschau nichts', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={null} onSchliessen={vi.fn()} />);
        expect(screen.queryByRole('dialog')).toBeNull();
    });
});
