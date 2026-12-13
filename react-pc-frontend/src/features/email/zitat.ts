import { parseHtmlInert } from '../../lib/htmlSanitizer';

/** „01.12.2026, 09:30 Uhr“ für die Kopfzeile eines Zitats; ohne Datum leer. */
export function zitatKopfDatum(iso?: string): string {
    if (!iso) return '';
    const datum = new Date(iso);
    return datum.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
        + ', ' + datum.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' }) + ' Uhr';
}

/**
 * Kopfzeile über dem Zitat: „Am 01.12.2026, 09:30 Uhr schrieb Max Mustermann:“, ohne Datum
 * „Max Mustermann schrieb:“. `zusatz` steht hinter dem Absender (z. B. „an max@example.com“).
 */
export function zitatKopf(iso: string | undefined, absender: string, verb: string, zusatz?: string): string {
    const datum = zitatKopfDatum(iso);
    const ende = zusatz ? ` ${zusatz}:` : ':';
    return datum ? `Am ${datum} ${verb} ${absender}${ende}` : `${absender} ${verb}${ende}`;
}

/**
 * Text der Original-Mail fürs Zitat beim Antworten und Weiterleiten: ohne Skripte, Stile, Stilvorlagen und
 * Kopfangaben (Titel, Meta, Basis-Adresse),
 * inert geparst (nie im angezeigten Dokument). Angezeigt wird das Zitat erst im Mail-Editor.
 */
export function zitatHtml(html?: string | null): string {
    const wrapper = parseHtmlInert(html);
    wrapper.querySelectorAll('script, style, link, title, meta, base').forEach(element => element.remove());
    return wrapper.innerHTML;
}
