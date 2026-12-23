import { render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LivePreviewPanel } from './LivePreviewPanel';

const { oeffnePdf } = vi.hoisted(() => ({ oeffnePdf: vi.fn() }));
vi.mock('../../lib/pdfjs', () => ({ ladePdfjs: () => Promise.resolve({}), oeffnePdf }));

function pdfMitSeiten(anzahl: number) {
    const seite = {
        getViewport: ({ scale }: { scale: number }) => ({ width: 595 * scale, height: 842 * scale }),
        render: () => ({ promise: Promise.resolve() }),
    };
    oeffnePdf.mockReturnValue({
        promise: Promise.resolve({ numPages: anzahl, getPage: () => Promise.resolve(seite), destroy: vi.fn() }),
    });
}

async function zeigeVorschau(anzahl: number) {
    pdfMitSeiten(anzahl);
    const { container } = render(
        <LivePreviewPanel previewUrl="blob:vorschau" loading={false} stale={false} onRefresh={vi.fn()} isOpen />,
    );
    await waitFor(() => expect(container.querySelectorAll('canvas')).toHaveLength(anzahl));
    return container;
}

describe('LivePreviewPanel: Seitenwechsel', () => {
    beforeEach(() => {
        vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(600);
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve({ ok: true, arrayBuffer: () => Promise.resolve(new ArrayBuffer(0)) })));
    });
    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('trennt die Seiten sichtbar, aber nicht vor der ersten und nach der letzten', async () => {
        const container = await zeigeVorschau(3);
        const inhalt = container.querySelector('canvas')!.parentElement!.parentElement!;
        const folge = Array.from(inhalt.children, kind => (kind.hasAttribute('data-seitenwechsel') ? 'wechsel' : 'seite'));
        expect(folge).toEqual(['seite', 'wechsel', 'seite', 'wechsel', 'seite']);
    });

    it('zeigt bei einer Seite keinen Seitenwechsel', async () => {
        const container = await zeigeVorschau(1);
        expect(container.querySelector('[data-seitenwechsel]')).toBeNull();
    });
});
