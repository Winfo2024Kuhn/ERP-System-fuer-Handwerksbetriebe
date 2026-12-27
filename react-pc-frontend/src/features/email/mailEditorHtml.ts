import { parseHtmlInert, sanitizeHtml } from '../../lib/htmlSanitizer';
import { verlinkeAdressen } from '../../lib/linkErkennungDom';
import { entferneStammtextMarken } from './stammtext';

/**
 * Gemeinsame HTML-Bausteine der Mail-Editoren (E-Mail-Formular, Bestellung,
 * Steuerberater-Mails): Signatur laden, Editor befüllen, in eigenen Text,
 * Signatur und Zitat zerlegen, Versand vorbereiten. Die KI-Aufrufe liegen in `ki/`.
 *
 * Alles, was in einen angezeigten contentEditable-Editor geschrieben wird,
 * läuft über `sanitizeHtml()` – Signaturen, Zitate fremder E-Mails, Entwürfe
 * und KI-Antworten sind ungeprüfte Quellen.
 */

const SIGNATUR_RAHMEN_STYLE = 'margin-top: 20px; padding-top: 10px; border-top: 1px solid #ddd;';

/**
 * Steckt im HTML schon ein Signatur-Rahmen (ein Element mit der Klasse `email-signature`)?
 * Geprüft wird nur die genaue Klasse am Element, kein Text und keine Adresse: Signaturen
 * aus Generatoren tragen das Wort oft in Bild-Adressen, das ist kein Rahmen. Das Backend
 * (`EmailSignatureService.SIGNATURE_CLASS_PATTERN`) prüft das `class`-Attribut etwas
 * großzügiger auf den Teilstring; für den dort erzeugten Rahmen ist das Ergebnis gleich.
 */
export function hatSignaturRahmen(html: string): boolean {
    return !!html && parseHtmlInert(html).querySelector('.email-signature') !== null;
}

/** Bereinigt eine Signatur und legt sie, falls nötig, in den einheitlichen `email-signature`-Rahmen. */
export function signaturAlsEditorHtml(rawHtml?: string | null): string {
    const sauber = sanitizeHtml(rawHtml).trim();
    if (!sauber) return '';
    if (hatSignaturRahmen(sauber)) return sauber;
    return `<div class="email-signature" style="${SIGNATUR_RAHMEN_STYLE}">${sauber}</div>`;
}

/**
 * Lädt die Standard-Signatur des angemeldeten Benutzers, bereinigt und eingerahmt.
 * Liefert einen leeren String, wenn es keine gibt oder das Laden scheitert –
 * eine Mail ohne Signatur bleibt schreibbar.
 */
export async function ladeStandardSignatur(frontendUserId?: number | null): Promise<string> {
    const url = frontendUserId
        ? `/api/email/signatures/default?${new URLSearchParams({ frontendUserId: String(frontendUserId) })}`
        : '/api/email/signatures/default';
    try {
        const res = await fetch(url);
        if (!res.ok || res.status === 204) return '';
        const data = await res.json() as { html?: string | null } | null;
        return signaturAlsEditorHtml(data?.html);
    } catch (err) {
        console.error('Signatur konnte nicht geladen werden:', err);
        return '';
    }
}

/**
 * Schreibt HTML bereinigt in einen angezeigten Editor und liefert das
 * tatsächlich gesetzte HTML zurück (für den Body-State).
 */
export function setzeEditorHtml(editor: HTMLElement | null | undefined, html: string): string {
    const sauber = sanitizeHtml(html);
    if (editor) editor.innerHTML = sauber;
    return sauber;
}

/**
 * Bereitet Editor-HTML für den Versand auf: bereinigt, ohne `<style>`-Blöcke
 * (die Mailprogramme sonst als Text zeigen oder auf die ganze Mail anwenden)
 * ohne `contenteditable` und ohne die Marken am Vorlagentext. Nackte Adressen werden zu Links, damit sie auch
 * in Mailprogrammen klickbar sind, die selbst nichts erkennen.
 */
export function htmlFuerVersand(rawHtml?: string | null): string {
    const wrapper = parseHtmlInert(sanitizeHtml(rawHtml));
    wrapper.querySelectorAll('style').forEach(n => n.remove());
    wrapper.querySelectorAll('[contenteditable]').forEach(n => n.removeAttribute('contenteditable'));
    entferneStammtextMarken(wrapper);
    verlinkeAdressen(wrapper);
    return wrapper.innerHTML.trim();
}

export interface EditorTeile {
    /** Eigener Text ohne Signatur und Zitat, als HTML (Formatierung, Tabellen). */
    eigenerHtml: string;
    signaturHtml: string;
    zitatHtml: string;
}

/**
 * Zitierte Vorgänger-Mail: an der Klasse erkennen, sonst am typischen Rand-Stil. Ein Kasten
 * aus der Vorlage (z. B. zum Online-Annehmen) hat denselben Rand, ist aber kein Zitat.
 */
export function findeZitat(container: Element): Element | null {
    return container.querySelector('.email-quote')
        ?? [...container.querySelectorAll('div[style*="border-left"]')].find(e => !e.closest('[data-stammtext]')) ?? null;
}

/** Trennt den Editor-Inhalt in eigenen Text, Signatur und zitierte Vorgänger-Mail. */
export function zerlegeEditorHtml(editorHtml: string): EditorTeile {
    const container = parseHtmlInert(editorHtml);

    const signatur = container.querySelector('.email-signature');
    const signaturHtml = signatur?.outerHTML ?? '';
    signatur?.remove();

    const zitat = findeZitat(container);
    const zitatHtml = zitat?.outerHTML ?? '';
    zitat?.remove();

    entferneLeerraumAmEnde(container);
    return { eigenerHtml: container.innerHTML.trim(), signaturHtml, zitatHtml };
}

/** Setzt neuen eigenen Text wieder mit Signatur und Zitat zusammen (bereinigt). */
export function setzeEditorTeileZusammen(eigenerHtml: string, teile: EditorTeile, ersatzSignaturHtml = ''): string {
    const zitat = teile.zitatHtml ? `<br>${teile.zitatHtml}` : '';
    return sanitizeHtml(`${eigenerHtml}${teile.signaturHtml || ersatzSignaturHtml}${zitat}`);
}

/** Leere Zeilen vor Signatur und Zitat gehören nicht zum eigenen Text. */
function entferneLeerraumAmEnde(container: HTMLElement): void {
    for (let letztes = container.lastChild; letztes; letztes = container.lastChild) {
        const leer = !(letztes.textContent ?? '').trim();
        const leererAbsatz = leer && (letztes.nodeName === 'P' || letztes.nodeName === 'DIV')
            && !(letztes as Element).querySelector('img, table, hr');
        if (!(leer && letztes.nodeType === Node.TEXT_NODE) && letztes.nodeName !== 'BR' && !leererAbsatz) return;
        letztes.remove();
    }
}

/** Hat der Editor eine zitierte Vorgänger-Mail mit Text (also eine Antwort)? */
export function hatZitiertenVerlauf(editorHtml: string): boolean {
    return hatZitat(parseHtmlInert(editorHtml));
}

/** Wie {@link hatZitiertenVerlauf}, direkt am Editor: billig genug für jeden Tastendruck. */
export function hatZitat(container: Element): boolean {
    return !!findeZitat(container)?.textContent?.trim();
}
