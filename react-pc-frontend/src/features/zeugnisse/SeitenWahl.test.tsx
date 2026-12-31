import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SeitenWahl } from './SeitenWahl';

const ladePdfjs = vi.hoisted(() => vi.fn());
vi.mock('../../lib/pdfjs', () => ({ ladePdfjs, oeffnePdf: vi.fn() }));

afterEach(() => vi.unstubAllGlobals());

describe('SeitenWahl', () => {
    it('zeigt je Seite, zu welchem Teil sie gehört, und meldet den Klick, auch wenn PDF.js fehlt', async () => {
        ladePdfjs.mockResolvedValue(null);
        vi.stubGlobal('fetch', vi.fn(async () => new Response('dummy')));
        const onSeite = vi.fn();
        render(<SeitenWahl url="/api/werkstoffzeugnisse/42/pdf" gesamt={3} teile={[[1, 2], [2]]} aktiverTeil={0} onSeite={onSeite} />);
        const knoepfe = screen.getAllByRole('button', { name: /^Seite/ });
        expect(knoepfe.map(k => k.getAttribute('aria-label'))).toEqual(['Seite 1: Teil 1', 'Seite 2: Teil 1, 2', 'Seite 3: gehört zu keinem Zeugnis']);
        expect(knoepfe.map(k => k.getAttribute('aria-pressed'))).toEqual(['true', 'true', 'false']);
        fireEvent.click(knoepfe[2]);
        expect(onSeite).toHaveBeenCalledWith(3);
        expect(await screen.findByText('Die Vorschau der Seiten klappt gerade nicht. Du kannst die Seiten trotzdem auswählen.')).toBeInTheDocument();
    });
});
