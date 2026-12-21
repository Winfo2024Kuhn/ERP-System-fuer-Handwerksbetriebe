import { describe, expect, it } from 'vitest';
import { betreffVorschau, escapeHtml, highlightPlaceholder, renderPreview, SAMPLE_CONTEXT } from './vorschau';

// DSGVO: nur Dummy-Daten (Max Mustermann).
describe('escapeHtml', () => {
  it('maskiert &, <, >, " und \'', () => {
    expect(escapeHtml(`a & b < c > d " e ' f`)).toBe('a &amp; b &lt; c &gt; d &quot; e &#39; f');
  });

  it('lässt normalen Text unverändert', () => {
    expect(escapeHtml('Max Mustermann')).toBe('Max Mustermann');
  });
});

describe('highlightPlaceholder', () => {
  it('setzt den Platzhalter als gelbes Vorschau-Schild', () => {
    const html = highlightPlaceholder('{{KUNDENNAME}}');
    expect(html).toContain('{{KUNDENNAME}}');
    expect(html).toMatch(/^<span class="[^"]*bg-yellow-200[^"]*">\{\{KUNDENNAME\}\}<\/span>$/);
  });

  it('maskiert den Inhalt', () => {
    expect(highlightPlaceholder('<b>')).toContain('&lt;b&gt;');
  });
});

describe('renderPreview', () => {
  it('liefert bei leerem Text einen leeren String', () => {
    expect(renderPreview('', true)).toBe('');
  });

  it('setzt mit Beispieldaten die Beispielwerte ein', () => {
    const html = renderPreview('<p>{{ANREDE}}, {{ANSPRECHPARTNER}}</p>', true);
    expect(html).toBe('<p>Sehr geehrter Herr Mustermann, Max Mustermann</p>');
  });

  it('erlaubt Leerzeichen innerhalb der Klammern', () => {
    expect(renderPreview('<p>{{ BETRAG }}</p>', true)).toBe(`<p>${SAMPLE_CONTEXT.BETRAG}</p>`);
  });

  it('markiert unbekannte Platzhalter auch mit Beispieldaten', () => {
    const html = renderPreview('<p>{{UNBEKANNT}}</p>', true);
    expect(html).toContain('bg-yellow-200');
    expect(html).toContain('{{UNBEKANNT}}');
  });

  it('markiert ohne Beispieldaten jeden Platzhalter', () => {
    const html = renderPreview('<p>{{ANREDE}}</p>', false);
    expect(html).not.toContain('Mustermann');
    expect(html).toContain('{{ANREDE}}');
    expect(html).toContain('bg-yellow-200');
  });

  it('macht Platzhalter in Link-Adressen zu "#"', () => {
    const html = renderPreview('<p><a href="{{REVIEW_LINK}}">Bewerten</a></p>', true);
    expect(html).toContain('href="#"');
    expect(html).not.toContain('REVIEW_LINK');
  });

  it('entfernt Skripte und Ereignis-Attribute (sanitizeHtml)', () => {
    const html = renderPreview('<p>Hallo</p><img src=x onerror="alert(1)"><script>alert(2)</script>', true);
    expect(html).not.toContain('onerror');
    expect(html).not.toContain('<script');
    expect(html).toContain('<p>Hallo</p>');
  });

  it('entfernt target an Links, damit kein neuer Tab aufgeht', () => {
    const html = renderPreview('<p><a href="https://www.beispiel.de" target="_blank">Link</a></p>', true);
    expect(html).not.toContain('target');
  });
});

describe('betreffVorschau', () => {
  it('setzt mit Beispieldaten die Werte ein', () => {
    expect(betreffVorschau('Rechnung {{DOKUMENTNUMMER}}', true)).toBe('Rechnung RG-2026-0042');
  });

  it('lässt unbekannte Platzhalter stehen', () => {
    expect(betreffVorschau('Rechnung {{UNBEKANNT}}', true)).toBe('Rechnung {{UNBEKANNT}}');
  });

  it('lässt ohne Beispieldaten alles stehen', () => {
    expect(betreffVorschau('Rechnung {{ DOKUMENTNUMMER }}', false)).toBe('Rechnung {{ DOKUMENTNUMMER }}');
  });
});
