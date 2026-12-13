import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { EmailAnhangVorschau } from './EmailAnhangVorschau';
import { sichtbareAnhaenge } from './emailAnhaenge';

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

describe('sichtbareAnhaenge', () => {
    it('lässt eingebettete Bilder weg (inline oder per cid im Text)', () => {
        expect(sichtbareAnhaenge(mail).map(anhang => anhang.id)).toEqual([2, 4]);
    });
});

describe('EmailAnhangVorschau', () => {
    it('zeigt Bilder als Galerie ohne eingebettete, ab dem gewählten', () => {
        render(<EmailAnhangVorschau email={mail} vorschau={{ url: '/api/emails/5/attachments/4', type: 'image', name: 'foto.jpg' }} onSchliessen={vi.fn()} />);
        expect(screen.getByText('Bilder /api/emails/5/attachments/2,/api/emails/5/attachments/4 ab 1')).toBeInTheDocument();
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
