import type { FormBlockType, FormBlockStyles } from '../../types';

// Page Formats - Only DIN A4 is supported
export type PageFormat = 'A4';

export const PAGE_FORMATS: Record<PageFormat, { width: number; height: number; label: string }> = {
    A4: { width: 595, height: 842, label: 'DIN A4 (210 × 297 mm)' }
};

// Constants
export const MIN_WIDTH = 20;
export const MIN_HEIGHT = 10;

export const SAMPLE_DATA: Record<string, string> = {
    dokumentnummer: 'RE-2025/10/00042',
    projektnummer: 'PRJ-2025-0815',
    kundennummer: 'KD-10023',
    kundenadresse: 'Beispiel GmbH\nFrau Erika Muster\nHauptstraße 12\n97070 Würzburg',
    kundenname: 'Beispiel GmbH',
    dokumenttyp: 'Rechnung',
    datum: '01.12.2025',
    leistungsdatum: '15.03.2026',
    seitenzahl: '1 / 2',
    bauvorhaben: 'Anbau Musterstraße 12',
    betreff: 'Rechnung Anbau Musterstraße 12',
    anrede: 'Sehr geehrte Frau',
    ansprechpartner: 'Erika Muster',
    bezugsdokument: 'AN-2025-001',
    bezugsdokumentTyp: 'Angebot'
};

/** Replace all {{PLACEHOLDER}} tokens in a string with sample data values */
export function replacePlaceholders(text: string, data: Record<string, string>): string {
    return text.replace(/\{\{(\w+)\}\}/g, (_match, key: string) => {
        const lowerKey = key.toLowerCase();
        return data[lowerKey] ?? _match;
    });
}

import { AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN, GESCHAEFTSDOKUMENT_TYPEN } from '../../types';
export const DOCUMENT_TYPES = [
    ...new Set([
        ...AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN.map(d => d.label),
        ...GESCHAEFTSDOKUMENT_TYPEN.map(d => d.label),
    ])
];

export const PLACEHOLDER_MAP: Record<string, string> = {
    '{{DOKUMENTNUMMER}}': SAMPLE_DATA.dokumentnummer,
    '{{PROJEKTNUMMER}}': SAMPLE_DATA.projektnummer,
    '{{BAUVORHABEN}}': SAMPLE_DATA.bauvorhaben,
    '{{BETREFF}}': SAMPLE_DATA.betreff,
    '{{KUNDENADRESSE}}': SAMPLE_DATA.kundenadresse,
    '{{KUNDENNAME}}': SAMPLE_DATA.kundenname,
    '{{KUNDENNUMMER}}': SAMPLE_DATA.kundennummer,
    '{{DATUM}}': SAMPLE_DATA.datum,
    '{{LEISTUNGSDATUM}}': SAMPLE_DATA.leistungsdatum,
    '{{SEITENZAHL}}': SAMPLE_DATA.seitenzahl,
    '{{DOKUMENTTYP}}': SAMPLE_DATA.dokumenttyp,
    '{{ANREDE}}': SAMPLE_DATA.anrede,
    '{{ANSPRECHPARTNER}}': SAMPLE_DATA.ansprechpartner,
    '{{BEZUGSDOKUMENT}}': SAMPLE_DATA.bezugsdokument,
    '{{BEZUGSDOKUMENTNUMMER}}': SAMPLE_DATA.bezugsdokument,
    '{{BEZUGSDOKUMENTTYP}}': SAMPLE_DATA.bezugsdokumentTyp,
    '{{SKONTO}}': 'Bei Zahlung bis 25.03.2026 2 % Skonto (23,80 €): 1.166,20 €',
    '{{SKONTO_PROZENT}}': '2',
    '{{SKONTO_TAGE}}': '10',
    '{{SKONTO_DATUM}}': '25.03.2026',
    '{{SKONTO_BETRAG}}': '23,80 €',
    '{{SKONTO_ZAHLBETRAG}}': '1.166,20 €',
};

export const SIZE_DEFAULTS: Record<FormBlockType, { width: number; height: number }> = {
    heading: { width: 300, height: 72 },
    text: { width: 340, height: 180 },
    doknr: { width: 120, height: 52 },
    projektnr: { width: 120, height: 52 },
    kundennummer: { width: 120, height: 52 },
    kunde: { width: 120, height: 64 },
    adresse: { width: 180, height: 150 },
    dokumenttyp: { width: 140, height: 48 },
    datum: { width: 120, height: 48 },
    seitenzahl: { width: 120, height: 48 },
    logo: { width: 200, height: 120 },
    table: { width: 560, height: 220 }
};

export const STYLE_DEFAULTS: Partial<Record<FormBlockType, FormBlockStyles>> = {
    heading: { fontSize: 20, fontWeight: '700', color: '#111827', textAlign: 'left' },
    text: { fontSize: 14, fontWeight: '400', color: '#111827', textAlign: 'left' },
    doknr: { fontSize: 12, fontWeight: '600', color: '#111827', textAlign: 'left' },
    projektnr: { fontSize: 12, fontWeight: '600', color: '#111827', textAlign: 'left' },
    kundennummer: { fontSize: 12, fontWeight: '600', color: '#111827', textAlign: 'left' },
    kunde: { fontSize: 14, fontWeight: '600', color: '#111827', textAlign: 'left' },
    adresse: { fontSize: 13, fontWeight: '400', color: '#111827', textAlign: 'left' },
    dokumenttyp: { fontSize: 16, fontWeight: '700', color: '#111827', textAlign: 'left' },
    datum: { fontSize: 12, fontWeight: '600', color: '#111827', textAlign: 'left' },
    seitenzahl: { fontSize: 12, fontWeight: '600', color: '#111827', textAlign: 'right' }
};

export const BLOCK_LABELS: Record<FormBlockType, string> = {
    heading: 'Überschrift',
    text: 'Freitext',
    doknr: 'Dokumentnummer',
    projektnr: 'Projektnummer',
    kundennummer: 'Kundennummer',
    kunde: 'Kundenname',
    adresse: 'Kundenadresse',
    dokumenttyp: 'Dokumenttyp',
    datum: 'Datum',
    seitenzahl: 'Seitenzahl',
    logo: 'Logo',
    table: 'Leistungstabelle'
};

export const DEFAULT_TABLE_COLUMNS = {
    pos: 40,
    menge: 50,
    me: 40,
    bezeichnung: 280,
    ep: 70,
    gp: 80
};

export const DEFAULT_ITEMS: Omit<import('../../types').FormBlock, 'id'>[] = [
    // Firmenlogo oben rechts
    { type: 'logo', page: 1, x: 400, y: 24, z: 1, content: '/image001.png', width: 170, height: 80 },
    // Dokumenttyp (z.B. "Rechnung", "Angebot")
    { type: 'dokumenttyp', page: 1, x: 400, y: 110, z: 2, width: 170, height: 36, styles: STYLE_DEFAULTS.dokumenttyp },
    // Dokumentnummer
    { type: 'doknr', page: 1, x: 400, y: 148, z: 3, width: 170, height: 36, styles: STYLE_DEFAULTS.doknr },
    // Datum
    { type: 'datum', page: 1, x: 400, y: 186, z: 4, width: 170, height: 36, styles: STYLE_DEFAULTS.datum },
    // Kundennummer
    { type: 'kundennummer', page: 1, x: 400, y: 224, z: 5, width: 170, height: 36, styles: STYLE_DEFAULTS.kundennummer },
    // Projektnummer
    { type: 'projektnr', page: 1, x: 400, y: 262, z: 6, width: 170, height: 36, styles: STYLE_DEFAULTS.projektnr },
    // Kundenadresse links
    { type: 'adresse', page: 1, x: 24, y: 148, z: 7, width: 280, height: 140, styles: STYLE_DEFAULTS.adresse },
    // Betreff / Freitext
    { type: 'text', page: 1, x: 24, y: 300, z: 8, content: '{{BETREFF}}', width: 340, height: 40, styles: STYLE_DEFAULTS.text },
    // Leistungstabelle
    { type: 'table', page: 1, x: 24, y: 350, z: 9, width: 548, height: 400, tableColumns: DEFAULT_TABLE_COLUMNS },
    // Seitenzahl auf Seite 2 (Folgeseiten)
    { type: 'seitenzahl', page: 2, x: 480, y: 20, z: 1, width: 100, height: 30, styles: STYLE_DEFAULTS.seitenzahl },
    // Leistungstabelle Folgeseiten (größerer Bereich)
    { type: 'table', page: 2, x: 24, y: 60, z: 2, width: 548, height: 720, tableColumns: DEFAULT_TABLE_COLUMNS }
];

export const uid = () => 'blk-' + Math.random().toString(16).slice(2);

