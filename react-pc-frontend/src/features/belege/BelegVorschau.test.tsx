import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { BelegVorschau } from './BelegVorschau';

const viewer = vi.hoisted(() => vi.fn());
vi.mock('../../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: (props: { url: string; onBereit?: () => void }) => { viewer(props); return <div data-testid="pdf">{props.url}</div>; },
}));

afterEach(() => { cleanup(); viewer.mockClear(); });

describe('BelegVorschau', () => {
    it('zeigt ein PDF in der gemeinsamen Vorschau und auf Klick groß', () => {
        const onBereit = vi.fn();
        const { container } = render(<BelegVorschau url="/api/buchhaltung/belege/1/datei" mimeType="application/pdf" dateiname="rechnung.pdf" onBereit={onBereit} />);
        expect(container.querySelector('iframe')).toBeNull();
        expect(screen.getByTestId('pdf')).toHaveTextContent('/api/buchhaltung/belege/1/datei');
        expect(onBereit).not.toHaveBeenCalled();
        act(() => (viewer.mock.lastCall![0] as { onBereit: () => void }).onBereit());
        expect(onBereit).toHaveBeenCalled();
        fireEvent.click(screen.getByRole('button', { name: 'rechnung.pdf groß ansehen' }));
        expect(screen.getByRole('dialog', { name: 'rechnung.pdf' })).toBeVisible();
    });

    it('meldet ein Bild erst als bereit, wenn es da ist, auch wenn es sich nicht laden lässt', () => {
        const onBereit = vi.fn();
        render(<BelegVorschau url="/api/buchhaltung/belege/1/datei" mimeType="image/png" dateiname="bon.png" onBereit={onBereit} />);
        expect(onBereit).not.toHaveBeenCalled();
        fireEvent.error(screen.getByRole('img', { name: 'bon.png' }));
        expect(onBereit).toHaveBeenCalled();
        expect(screen.getByText('Das Bild lässt sich nicht anzeigen.')).toBeVisible();
    });

    it('ohne Datei gibt es nichts zu warten', () => {
        const onBereit = vi.fn();
        render(<BelegVorschau url="/x" mimeType={null} onBereit={onBereit} />);
        expect(onBereit).toHaveBeenCalled();
        expect(screen.getByText('Zu diesem Beleg gibt es keine Datei.')).toBeVisible();
    });
});
