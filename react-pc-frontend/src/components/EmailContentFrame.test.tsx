import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { EmailContentFrame } from './EmailContentFrame';

/** Kein Test löst `load` aus, außer es geht genau darum: Der Rahmen darf nicht auf Bilder warten. */
const rahmen = () => screen.getByTitle('Inhalt der E-Mail') as HTMLIFrameElement;
const inhalt = () => rahmen().contentDocument!;
const huelle = () => rahmen().parentElement!;

/** jsdom kennt kein Layout: Die Inhaltshöhe kommt aus dieser Variable. */
let inhaltsHoehe = 0;
let nachmessen: Array<() => void> = [];
let getrennt = 0;
const echterBeobachter = window.ResizeObserver;

beforeEach(() => {
    inhaltsHoehe = 840;
    nachmessen = [];
    getrennt = 0;
    vi.spyOn(Element.prototype, 'scrollHeight', 'get').mockImplementation(() => inhaltsHoehe);
    vi.stubGlobal('requestAnimationFrame', (rueckruf: () => void) => nachmessen.push(rueckruf));
    vi.stubGlobal('cancelAnimationFrame', (nr: number) => { nachmessen[nr - 1] = () => {}; });
    window.ResizeObserver = class { observe() {} unobserve() {} disconnect() { getrennt += 1; } };
});
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals(); window.ResizeObserver = echterBeobachter; });

const naechstesBild = () => act(() => { nachmessen.splice(0).forEach(rueckruf => rueckruf()); });

describe('EmailContentFrame – sofort in voller Höhe', () => {
    it('zeigt Inhalt und volle Höhe gleich nach dem Einhängen, auch wenn ein Bild nie lädt', () => {
        render(<EmailContentFrame html={'<p>Winteraktion</p><img src="https://example.com/zaehlpixel.png"><p>Letzter Absatz</p>'} />);
        expect(inhalt().body.textContent).toContain('Letzter Absatz');
        expect(huelle().style.height).toBe('842px');
        expect(inhalt().compatMode).toBe('CSS1Compat');
    });

    it('misst nach, wenn ein Bild fertig ist oder scheitert, und fasst mehrere zusammen', () => {
        render(<EmailContentFrame html={'<img id="a" src="https://example.com/a.png"><img id="b" src="https://example.com/b.png">'} />);
        inhaltsHoehe = 1200;
        inhalt().getElementById('a')!.dispatchEvent(new Event('load'));
        inhalt().getElementById('b')!.dispatchEvent(new Event('error'));
        expect(nachmessen).toHaveLength(1);
        naechstesBild();
        expect(huelle().style.height).toBe('1202px');
    });

    it('schreibt bei neuem Inhalt neu und räumt den alten Beobachter auf', () => {
        const { rerender, unmount } = render(<EmailContentFrame html="<p>Erste Mail</p>" />);
        rerender(<EmailContentFrame html="<p>Zweite Mail</p>" />);
        expect(inhalt().body.textContent!.trim()).toBe('Zweite Mail');
        expect(getrennt).toBe(1);
        unmount();
        expect(getrennt).toBe(2);
    });

    it('lässt den Inhalt stehen, wenn sich nur die Umgebung ändert', () => {
        const { rerender } = render(<EmailContentFrame html="<p>Mail</p>" />);
        const absatz = inhalt().querySelector('p');
        rerender(<EmailContentFrame html="<p>Mail</p>" className="bg-white" />);
        expect(inhalt().querySelector('p')).toBe(absatz);
    });

    it('schreibt noch einmal, wenn der Browser das leere Dokument nachträglich austauscht', () => {
        render(<EmailContentFrame html="<p>Mail von Max Mustermann</p>" />);
        const ersatz = document.implementation.createHTMLDocument('');
        Object.defineProperty(rahmen(), 'contentDocument', { value: ersatz, configurable: true });
        fireEvent.load(rahmen());
        expect(ersatz.body.textContent).toContain('Mail von Max Mustermann');
    });
});

describe('EmailContentFrame – Sicherheit', () => {
    it('erlaubt im Rahmen keine Skripte', () => {
        render(<EmailContentFrame html="<p>Mail</p>" />);
        expect(rahmen().getAttribute('sandbox')).toBe('allow-same-origin allow-popups allow-popups-to-escape-sandbox');
    });

    it('zeigt Klartext mit HTML-Zeichen als Text, nicht als HTML', () => {
        render(<EmailContentFrame html={'Hallo\n&lt;script&gt;parent.boese = 1&lt;/script&gt; Maß < 5 mm\nGruß Max'} />);
        expect(inhalt().querySelector('body *')).toBeNull();
        expect(inhalt().body.textContent).toContain('&lt;script&gt;parent.boese = 1&lt;/script&gt; Maß < 5 mm');
    });

    it('führt weder <script> noch onerror aus', () => {
        render(<EmailContentFrame html={'<p>Mail</p><script>parent.boese = 1; window.boese = 1</script><img src="x" onerror="parent.boese = 2">'} />);
        inhalt().querySelector('img')!.dispatchEvent(new Event('error'));
        expect((window as unknown as { boese?: number }).boese).toBeUndefined();
        expect((rahmen().contentWindow as unknown as { boese?: number }).boese).toBeUndefined();
    });
});

describe('EmailContentFrame – Links und Zitate', () => {
    it('macht nackte Adressen zu Links in einem neuen Tab', () => {
        render(<EmailContentFrame html="<p>Hier die Freigabe: https://onedrive.example.com/f/c/abc123?e=XyZ.</p>" />);
        const link = inhalt().querySelector('a')!;
        expect(link.getAttribute('href')).toBe('https://onedrive.example.com/f/c/abc123?e=XyZ');
        expect(link.getAttribute('target')).toBe('_blank');
        expect(link.getAttribute('rel')).toBe('noopener noreferrer');
        expect(inhalt().body.textContent!.trim()).toBe('Hier die Freigabe: https://onedrive.example.com/f/c/abc123?e=XyZ.');
    });

    it('lässt vorhandene Links stehen und verlinkt auch eingeklappte Zitate', () => {
        render(<EmailContentFrame hideQuotes html={
            '<p><a href="https://example.com/angebot">Angebot</a></p>'
            + '<blockquote type="cite">Am Montag schrieb Max Mustermann: siehe www.example.com</blockquote>'} />);
        const links = Array.from(inhalt().querySelectorAll('a'), a => a.getAttribute('href'));
        expect(links).toEqual(['https://example.com/angebot', 'https://www.example.com']);
        expect(inhalt().querySelector('a')!.textContent).toBe('Angebot');
        expect(inhalt().querySelector('[data-quote-btn]')!.textContent).toBe('Zitierten Verlauf anzeigen');
    });

    it('passt die Höhe sofort an, wenn der zitierte Verlauf aufgeklappt wird', () => {
        render(<EmailContentFrame hideQuotes html={'<p>Danke</p><blockquote type="cite">Alte Mail</blockquote>'} />);
        inhaltsHoehe = 1500;
        inhalt().querySelector<HTMLButtonElement>('[data-quote-btn]')!.click();
        expect(huelle().style.height).toBe('1502px');
    });
});
