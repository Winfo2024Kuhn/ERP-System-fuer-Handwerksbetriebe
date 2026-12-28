import { escapeHtml, isLikelyPlainText } from './emailContentFrameUtils';
import { collapseThreadQuotes } from '../features/email/threadQuotes';
import { verlinkeAdressen } from '../lib/linkErkennungDom';

export interface RahmenOptionen {
    /** Im Thread-Modus: zitierte Inhalte (blockquote, Outlook-Divs etc.) einklappen */
    hideQuotes: boolean;
    /** Weiterleitung: der weitergeleitete Inhalt ist kein alter Verlauf und bleibt sichtbar. */
    keepForwardedContent: boolean;
}

function mailDokumentHtml(html: string, hideQuotes: boolean): string {
    // Plain-Text-Mails (z. B. t-online, Hetzner-Tickets) liefern den Body als
    // Fließtext mit \n-Umbrüchen und ohne HTML-Struktur. Ohne pre-wrap kollabieren
    // alle Zeilen zu einem unleserlichen Bandwurm.
    const plainText = isLikelyPlainText(html);
    // Klartext vor dem Einsetzen in <body> escapen, damit spitze Klammern und
    // Entities als Text erscheinen und nie zu Elementen werden.
    const bodyHtml = plainText
        ? escapeHtml(html)
        : (html || '<p style="color:#94a3b8;font-style:italic">Kein Inhalt</p>');

    return `<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<style>
    html { scrollbar-width: none; }
    body {
        margin: 0;
        padding: ${hideQuotes ? '0.75rem' : '1rem'};
        font-family: ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
        font-size: 0.875rem;
        line-height: 1.5;
        color: #334155;
        overflow-wrap: anywhere;
        word-wrap: break-word;
        ${plainText ? 'white-space: pre-wrap;' : ''}
    }
    p { margin-top: 0; margin-bottom: 0.65em; }
    body > :last-child { margin-bottom: 0; }
    [data-quote-btn] { display: block; margin: 6px 0; padding: 4px 8px;
        font: inherit; font-size: 12px; line-height: 1.4; color: #64748b;
        background: #f8fafc; border: 1px solid #cbd5e1; border-radius: 6px; cursor: pointer; }
    [data-quote-btn]:hover { color: #be123c; background: #fff1f2; border-color: #fda4af; }
    [data-quote-btn]:focus-visible { outline: 2px solid #e11d48; outline-offset: 2px; }
    a { color: #e11d48; text-decoration: underline; }
    img { max-width: 100%; height: auto; display: block; }
    blockquote { border-left: 4px solid #e2e8f0; margin-left: 0; padding-left: 1rem; color: #64748b; }
    pre { background: #f1f5f9; padding: 1rem; overflow-x: auto; border-radius: 0.375rem; }
    table { border-collapse: collapse; }
    ::-webkit-scrollbar { display: none; }
</style>
<base target="_blank">
</head>
<body>
${bodyHtml}
</body>
</html>`;
}

/**
 * Setzt die Mail sofort in das leere Dokument des Rahmens, ohne auf `load` zu warten.
 *
 * Geschrieben wird per `document.write` nur ein festes, leeres Gerüst (damit gilt der Standardmodus statt
 * des Quirks-Modus). Die Mail selbst wird vorher in einem inerten Dokument geparst, fertig umgebaut (erst Zitate
 * einklappen, dann Adressen verlinken: Die Zitat-Erkennung braucht den Originaltext) und als Knoten
 * eingehängt. So geparste <script> laufen nie; alles andere verhindert die `sandbox` ohne `allow-scripts`.
 */
export function schreibeMail(dokument: Document, html: string, optionen: RahmenOptionen, beiHoehenwechsel: () => void): void {
    const mail = new DOMParser().parseFromString(mailDokumentHtml(html, optionen.hideQuotes), 'text/html');
    if (optionen.hideQuotes) {
        collapseThreadQuotes(mail, beiHoehenwechsel, { keepForwardedContent: optionen.keepForwardedContent });
    }
    verlinkeAdressen(mail.body, { neuerTab: true });

    dokument.open();
    dokument.write('<!DOCTYPE html><html><head></head><body></body></html>');
    dokument.close();
    dokument.replaceChild(dokument.adoptNode(mail.documentElement), dokument.documentElement);
}

/**
 * Stellt die Hülle auf die Höhe des Inhalts. Gemessen wird immer bei Rahmenhöhe 0: Mails mit
 * `height:100%` oder `100vh` liefern so jedes Mal denselben Wert, statt sich hochzuschaukeln. Die Hülle
 * behält dabei ihre Höhe, deshalb springt die Scrollposition des Verlaufs nicht.
 */
export function passeHoeheAn(rahmen: HTMLIFrameElement, huelle: HTMLElement): void {
    const dokument = rahmen.contentDocument;
    if (!dokument?.body) return;
    rahmen.style.height = '0px';
    const hoehe = `${dokument.documentElement.scrollHeight + 2}px`;
    rahmen.style.height = '100%';
    if (huelle.style.height !== hoehe) huelle.style.height = hoehe;
}

/** Misst nach, wenn sich die Größe ändert oder ein Bild lädt bzw. scheitert, höchstens einmal je Bildaufbau. */
export function beobachteHoehe(dokument: Document, messen: () => void): () => void {
    let geplant = 0;
    const planen = () => {
        if (geplant) return;
        geplant = requestAnimationFrame(() => { geplant = 0; messen(); });
    };
    const beobachter = new ResizeObserver(planen);
    beobachter.observe(dokument.body);
    // load/error von Bildern steigen nicht auf, kommen in der Capture-Phase aber am Dokument vorbei.
    dokument.addEventListener('load', planen, true);
    dokument.addEventListener('error', planen, true);
    return () => {
        cancelAnimationFrame(geplant);
        beobachter.disconnect();
        dokument.removeEventListener('load', planen, true);
        dokument.removeEventListener('error', planen, true);
    };
}
