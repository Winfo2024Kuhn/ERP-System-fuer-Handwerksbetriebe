import { sanitizeHtml } from '../../lib/htmlSanitizer';
import { ersetzeAdressPlatzhalterFuerVorschau } from '../email/emailButton';

const PREVIEW_BADGE_CLASSES =
  'inline-flex items-center px-2 py-0.5 bg-yellow-200 text-slate-900 font-mono text-sm rounded';

const PLATZHALTER = /\{\{\s*([A-Z0-9_]+)\s*\}\}/g;

/** Beispielwerte für die Vorschau „Mit Beispieldaten“ (DSGVO: nur Dummy-Daten). */
export const SAMPLE_CONTEXT: Record<string, string> = {
  ANREDE: 'Sehr geehrter Herr Mustermann',
  KUNDENNAME: 'Mustermann GmbH',
  ANSPRECHPARTNER: 'Max Mustermann',
  BAUVORHABEN: 'Einfamilienhaus Musterstraße 1',
  PROJEKTNUMMER: '2026-05-00012',
  DOKUMENTNUMMER: 'RG-2026-0042',
  RECHNUNGSDATUM: '01.05.2026',
  FAELLIGKEITSDATUM: '15.05.2026',
  BETRAG: '1.234,56 €',
  BENUTZER: 'Erika Musterfrau',
  REVIEW_LINK: '<em>(Bewertungs-Link)</em>',
  BANK: 'Musterbank',
  IBAN: 'DE89 3704 0044 0532 0130 00',
  BIC: 'COBADEFFXXX',
  NACHRICHT: 'Wir möchten den Wintergarten neu eindecken und benötigen ein Angebot.',
  ANFRAGE_DATUM: '11.05.2026',
  ANFRAGENUMMER: '00042',
  // Frist der Website-Anfragen (Einstellungen → Kalender); 11.05. + 4 Werktage ohne Christi Himmelfahrt.
  ANTWORTFRIST: '3–4 Werktage',
  ANTWORTFRIST_DATUM: '18.05.2026'
};

const HTML_ZEICHEN: Record<string, string> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;'
};

export function escapeHtml(value: string) {
  return value.replace(/[&<>"']/g, (char) => HTML_ZEICHEN[char] ?? char);
}

export function highlightPlaceholder(token: string) {
  return `<span class="${PREVIEW_BADGE_CLASSES}">${escapeHtml(token)}</span>`;
}

/** Baut das Vorschau-HTML einer Vorlage, bereinigt über sanitizeHtml(). */
export function renderPreview(html: string, useSampleData: boolean) {
  if (!html) return '';
  const ersetzt = ersetzeAdressPlatzhalterFuerVorschau(html).replace(PLATZHALTER, (match, key: string) => {
    if (useSampleData && SAMPLE_CONTEXT[key] !== undefined) {
      return SAMPLE_CONTEXT[key];
    }
    return highlightPlaceholder(match);
  });
  // sanitizeHtml (DOMPurify) behaelt Tabellen, bgcolor, style und data-*-
  // Attribute (Button-Darstellung) und entfernt target - ein Klick in der
  // Vorschau oeffnet so keinen neuen Tab mit der ERP-Seite.
  return sanitizeHtml(ersetzt);
}

/** Betreff als reiner Text: Beispielwerte einsetzen, unbekannte Platzhalter bleiben stehen. */
export function betreffVorschau(betreff: string, useSampleData: boolean) {
  return betreff.replace(PLATZHALTER, (match, key: string) => {
    if (useSampleData && SAMPLE_CONTEXT[key] !== undefined) {
      return SAMPLE_CONTEXT[key];
    }
    return match;
  });
}
