import { describe, expect, it } from 'vitest';
import { abweichungVomPdf, pdfVeraltetMeldung } from './pdfStand';

const PDF = { steuerart: 'REGEL', betragNetto: 1000, betragBrutto: 1190 } as const;

describe('abweichungVomPdf', () => {
    it('meldet nichts, wenn alles gleich ist oder nichts zu vergleichen ist', () => {
        expect(abweichungVomPdf(PDF, { ...PDF })).toBeNull();
        expect(abweichungVomPdf(null, PDF)).toBeNull();
        expect(abweichungVomPdf(PDF, null)).toBeNull();
        expect(abweichungVomPdf(PDF, { betragNetto: 1000 })).toBeNull();
    });

    it('erkennt eine andere Umsatzsteuer an der Art oder nur am Bruttobetrag', () => {
        expect(abweichungVomPdf(PDF, { steuerart: 'KLEINUNTERNEHMER', betragNetto: 1000, betragBrutto: 1000 })).toBe('umsatzsteuer');
        expect(abweichungVomPdf(PDF, { ...PDF, betragBrutto: 1160 })).toBe('umsatzsteuer');
    });

    it('erkennt einen anderen Betrag', () => {
        expect(abweichungVomPdf(PDF, { ...PDF, betragNetto: 812.5, betragBrutto: 966.88 })).toBe('betrag');
    });
});

describe('pdfVeraltetMeldung', () => {
    it('sagt nur dann, dass gebucht ist, wenn es stimmt', () => {
        expect(pdfVeraltetMeldung('umsatzsteuer', { gebucht: false, istRechnung: true })).toBe('Die Umsatzsteuer der Rechnung wurde inzwischen geändert. '
            + 'Die E-Mail wurde nicht gesendet: Das angehängte PDF zeigt noch die alte Umsatzsteuer. '
            + 'Schließ das Mailfenster, lade die Seite neu und öffne die E-Mail noch einmal.');
        expect(pdfVeraltetMeldung('betrag', { gebucht: true, istRechnung: true })).toContain('Die Rechnung ist jetzt gebucht, die E-Mail wurde aber nicht gesendet:');
    });

    it('spricht bei Angebot und Auftragsbestätigung nicht von einer Rechnung', () => {
        expect(pdfVeraltetMeldung('umsatzsteuer', { gebucht: false, istRechnung: false })).toMatch(/^Die Umsatzsteuer des Dokuments wurde/);
        expect(pdfVeraltetMeldung('betrag', { gebucht: false, istRechnung: false })).not.toMatch(/[Rr]echnung/);
    });
});
