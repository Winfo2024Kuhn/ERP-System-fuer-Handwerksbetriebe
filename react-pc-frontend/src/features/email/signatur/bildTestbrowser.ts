import { vi } from 'vitest';

/** Canvas und Bild-Laden gibt es in jsdom nicht – beides wird hier nachgestellt. */
export function stelleBrowserNach(optionen: { breite: number; hoehe: number; alpha?: number; groessen?: number[]; ladeFehler?: boolean }) {
    const groessen = [...(optionen.groessen ?? [10_000])];
    const aufrufe: { typ: string; breite: number }[] = [];
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:test'), revokeObjectURL: vi.fn() }));
    class TestBild {
        onload: (() => void) | null = null;
        onerror: (() => void) | null = null;
        naturalWidth = optionen.breite;
        naturalHeight = optionen.hoehe;
        width = optionen.breite;
        height = optionen.hoehe;
        set src(_wert: string) {
            setTimeout(() => (optionen.ladeFehler ? this.onerror?.() : this.onload?.()), 0);
        }
    }
    vi.stubGlobal('Image', TestBild);
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(function (this: HTMLCanvasElement) {
        return {
            fillStyle: '', imageSmoothingEnabled: true, imageSmoothingQuality: 'high',
            fillRect: vi.fn(), drawImage: vi.fn(),
            getImageData: () => ({ data: new Uint8ClampedArray([0, 0, 0, optionen.alpha ?? 255, 0, 0, 0, 255]) }),
            canvas: this,
        } as unknown as CanvasRenderingContext2D;
    } as unknown as typeof HTMLCanvasElement.prototype.getContext);
    vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockImplementation(function (this: HTMLCanvasElement, typ?: string) {
        aufrufe.push({ typ: typ ?? '', breite: this.width });
        const bytes = groessen.length > 1 ? groessen.shift()! : groessen[0];
        const base64 = 'A'.repeat(Math.ceil(bytes / 3) * 4);
        return `data:${typ ?? 'image/png'};base64,${base64}`;
    });
    return aufrufe;
}
