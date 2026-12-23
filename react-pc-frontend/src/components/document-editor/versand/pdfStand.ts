import type { AusgangsGeschaeftsDokument } from '../../../types';
import { betragGeaendert } from '../helpers';

/** Was das angehängte PDF zeigt – zum Vergleich mit dem Dokument vor und nach dem Buchen. */
export type PdfStand = Pick<AusgangsGeschaeftsDokument, 'steuerart' | 'betragNetto' | 'betragBrutto'>;

export type PdfAbweichung = 'umsatzsteuer' | 'betrag';

export const pdfStandAus = ({ steuerart, betragNetto, betragBrutto }: PdfStand): PdfStand => ({ steuerart, betragNetto, betragBrutto });

/** Passt das PDF nicht mehr zum Dokument? Fehlende Werte lassen sich nicht vergleichen. */
export function abweichungVomPdf(pdf: PdfStand | null, jetzt: PdfStand | null): PdfAbweichung | null {
    if (!pdf || !jetzt) return null;
    if (pdf.steuerart && jetzt.steuerart && pdf.steuerart !== jetzt.steuerart) return 'umsatzsteuer';
    if (betragGeaendert(pdf.betragNetto, jetzt.betragNetto)) return 'betrag';
    // Gleiches Netto, anderes Brutto: Der Steuersatz ist ein anderer.
    return betragGeaendert(pdf.betragBrutto, jetzt.betragBrutto) ? 'umsatzsteuer' : null;
}

const RECHNUNG = 'der Rechnung';

const TEXTE: Record<PdfAbweichung, { ursache: (vom: string) => string; alt: string }> = {
    umsatzsteuer: { ursache: vom => `Die Umsatzsteuer ${vom} wurde inzwischen geändert.`, alt: 'die alte Umsatzsteuer' },
    betrag: {
        ursache: vom => `Der Betrag ${vom} hat sich inzwischen geändert${vom === RECHNUNG ? ' (zum Beispiel, weil eine Abschlagsrechnung storniert wurde)' : ''}.`,
        alt: 'den alten Betrag',
    },
};

/** `gebucht`: Die Rechnung wurde vor dem Senden schon gebucht. */
export function pdfVeraltetMeldung(abweichung: PdfAbweichung, { gebucht, istRechnung }: { gebucht: boolean; istRechnung: boolean }): string {
    const { ursache, alt } = TEXTE[abweichung];
    const stand = gebucht ? 'Die Rechnung ist jetzt gebucht, die E-Mail wurde aber nicht gesendet:' : 'Die E-Mail wurde nicht gesendet:';
    return `${ursache(istRechnung ? RECHNUNG : 'des Dokuments')} ${stand} Das angehängte PDF zeigt noch ${alt}. Schließ das Mailfenster, lade die Seite neu und öffne die E-Mail noch einmal.`;
}
