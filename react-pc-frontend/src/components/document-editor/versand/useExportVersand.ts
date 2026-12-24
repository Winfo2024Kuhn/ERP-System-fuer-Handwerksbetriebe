import { useState } from 'react';
import { useConfirm } from '../../ui/confirm-dialog';
import { useToast } from '../../ui/toast';
import { brauchtBuchungsWarnung } from '../helpers';
import { pruefeVorERechnung } from '../eRechnungPruefung';
import type { PdfFormat } from '../EmailFormatDialog';
import { erzeugePdf, ladePdfHerunter, legePdfAb, pdfEndpunkt } from './pdfAblage';
import { halteStandFest } from '../../dokument/staende/staendeApi';
import { useDirektVersand } from './useDirektVersand';
import { eRechnungMoeglich, exportDateiname, pruefeFormat } from './versandRegeln';
import type { VersandKontext } from './versandTypen';

/**
 * PDF herunterladen: Formatwahl bzw. Datumsfrage, bei offenen Rechnungen die
 * Buchungswarnung, dann gewähltes Datum setzen, speichern, ggf. buchen, PDF
 * erzeugen und laden. Gibt es nichts zu wählen und zu fragen, geht es direkt los.
 */
export function useExportVersand(k: VersandKontext) {
    const toast = useToast();
    const confirm = useConfirm();
    const [formatOffen, setFormatOffen] = useState(false);
    const [warnungOffen, setWarnungOffen] = useState(false);
    /** Gewähltes Format, solange die Buchungswarnung offen ist. */
    const [wartendesFormat, setWartendesFormat] = useState<PdfFormat | null>(null);
    const [laedt, setLaedt] = useState(false);

    /** @returns true, wenn das PDF heruntergeladen ist. Fehler zeigt ein Toast. */
    const exportieren = async (buchen: boolean, format: PdfFormat): Promise<boolean> => {
        if (!k.dokument?.id) return false;
        try {
            pruefeFormat(format, k.dokumentTyp, false);
            // E-Rechnung: Firmendaten VOR dem Buchen prüfen, sonst bliebe die Rechnung
            // gebucht und gesperrt, ohne dass ein PDF entsteht.
            // Fehlt einer Behörde die Leitweg-ID, wird nachgefragt: Hier wird sofort gebucht
            // und festgeschrieben, ein kurzer Hinweis ginge leicht unter.
            if (format === 'zugferd') {
                const weiter = await pruefeVorERechnung(k.kontextDaten.kundeId, hinweis => confirm({
                    title: 'Leitweg-ID fehlt',
                    message: hinweis,
                    confirmLabel: 'Trotzdem erstellen',
                    cancelLabel: 'Abbrechen',
                    variant: 'warning',
                    standardFokus: 'abbrechen',
                }));
                if (!weiter) return false;
            }
            k.versandDatum.uebernehmen();
            if (!(await k.sichern(true)).ok) return false;
            // Den Grund hat bucheDokument schon gemeldet.
            if (buchen && !(await k.bucheDokument())) return false;

            const anfrage = await k.createPdfRequest(false);
            if (!anfrage) throw new Error('Konnte PDF-Anfrage nicht erstellen');
            const pdf = await erzeugePdf(pdfEndpunkt(format), anfrage);
            // PDF für die Offenen Posten ablegen; ohne Ablage (Angebot, AB) den Stand
            // für den Verlauf festhalten. Gespeichert wurde oben schon.
            if (buchen) await legePdfAb(k.dokument.id, pdf);
            else if (!k.standAnsicht) await halteStandFest(k.dokument.id, toast.warning);
            ladePdfHerunter(pdf, exportDateiname(k.dokumentTyp, k.dokumentNummer, format));
            // Ein erfolgreicher Download startet den Verlauf neu, für jeden Dokumenttyp.
            k.verlaufLeeren();
            return true;
        } catch (err) {
            console.error('Fehler beim Export:', err);
            toast.error('Export fehlgeschlagen: ' + (err instanceof Error ? err.message : ''));
            return false;
        }
    };

    const direkt = useDirektVersand(async () => {
        // Hier schließt sich kein Fenster, das den Erfolg zeigen würde.
        if (await exportieren(k.istRechnung, 'pdf')) toast.success('PDF heruntergeladen.');
    });

    const oeffnen = () => direkt.starte(async () => {
        // Scheitert das Speichern, ist der Grund schon gemeldet.
        if (!k.dokument?.id && !(await k.handleSave())) return false;
        const fragt = k.versandDatum.beginne(false);
        const mitFenster = fragt || eRechnungMoeglich(k.dokumentTyp, false);
        if (mitFenster) setFormatOffen(true);
        return !mitFenster;
    });

    const formatGewaehlt = async (format: PdfFormat) => {
        // Rechnungen werden beim PDF-Export gebucht und gesperrt. Wie beim Drucken
        // vorher deutlich warnen; Abbrechen im Warndialog lässt alles unverändert.
        if (brauchtBuchungsWarnung(k.istRechnung, k.dokument)) {
            setWartendesFormat(format);
            setFormatOffen(false);
            setWarnungOffen(true);
            return;
        }
        setLaedt(true);
        try {
            await exportieren(k.istRechnung, format);
        } finally {
            setLaedt(false);
            setFormatOffen(false);
        }
    };

    const warnungBestaetigt = async () => {
        setLaedt(true);
        try {
            await exportieren(true, wartendesFormat ?? 'pdf');
        } finally {
            setLaedt(false);
            setWarnungOffen(false);
            setWartendesFormat(null);
        }
    };

    const warnungAbgebrochen = () => {
        setWarnungOffen(false);
        setWartendesFormat(null);
    };

    const formatSchliessen = () => {
        setFormatOffen(false);
        setLaedt(false);
    };

    return { formatOffen, warnungOffen, laedt: laedt || direkt.laeuft, oeffnen, formatGewaehlt, formatSchliessen, warnungBestaetigt, warnungAbgebrochen };
}
