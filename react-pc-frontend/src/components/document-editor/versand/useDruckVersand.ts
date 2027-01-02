import { useState } from 'react';
import { useToast } from '../../ui/toast';
import { druckePdf, erzeugePdf, legePdfAb } from './pdfAblage';
import { halteStandFest } from '../../dokument/staende/staendeApi';
import type { VersandKontext } from './versandTypen';

const STAND_FEHLT = 'Der Ausdruck steht nicht im Verlauf: Deine letzten Änderungen sind nicht gespeichert, weil du das Dokument gerade nicht bearbeitest.';

export interface DruckOptionen {
    withBackground: boolean;
    isFinal: boolean;
}

/**
 * Drucken: Druckoptionen öffnen, dann drucken. Endgültig (Rechnungen) wird
 * vorher das gewählte Datum gesetzt, gespeichert, gebucht und das PDF bei den
 * Offenen Posten abgelegt; sonst druckt es mit Wasserzeichen und ändert nichts.
 */
export function useDruckVersand(k: VersandKontext) {
    const toast = useToast();
    const [offen, setOffen] = useState(false);

    const oeffnen = async () => {
        // Scheitert das Speichern, ist der Grund schon gemeldet.
        if (!k.dokument?.id && !(await k.handleSave())) return;
        // Nur Rechnungen drucken endgültig, alles andere mit Wasserzeichen.
        k.versandDatum.beginne(!k.istRechnung);
        setOffen(true);
    };

    const drucken = async (optionen: DruckOptionen) => {
        setOffen(false);
        try {
            // Rechnungstypen: IMMER buchen & sperren beim Drucken (instant lock)
            const endgueltig = optionen.isFinal || k.istRechnung;
            if (endgueltig) {
                k.versandDatum.uebernehmen();
                if (!(await k.sichern(true)).ok) return;
                if (!k.dokument?.id) throw new Error('Dokument muss zuerst gespeichert werden');
                // Den Grund hat bucheDokument schon gemeldet.
                if (!(await k.bucheDokument())) return;
            }

            // Druck ohne PDF-Ablage: Der Stand im Verlauf soll dem Gedruckten entsprechen, also vorher
            // speichern. Lehnt der Server ab (Sperre, Konflikt, kein Recht), wird nicht gedruckt.
            const haeltStandFest = !endgueltig && !!k.dokument?.id && !k.standAnsicht;
            if (haeltStandFest && k.lage !== 'nichtSpeicherbar' && !(await k.sichern()).ok) return;

            const anfrage = await k.createPdfRequest(!endgueltig);
            if (!optionen.withBackground) {
                anfrage.backgroundImagePage1 = null;
                anfrage.backgroundImagePage2 = null;
            }
            if (endgueltig) {
                anfrage.layoutBlocks = anfrage.layoutBlocks.filter(b => b.type !== 'watermark');
            }

            const pdf = await erzeugePdf('/api/dokument-generator/preview', anfrage);
            if (endgueltig && k.dokument?.id) {
                await legePdfAb(k.dokument.id, pdf);
            } else if (k.dokument?.id && haeltStandFest) {
                if (k.lage === 'nichtSpeicherbar') toast.warning(STAND_FEHLT);
                else await halteStandFest(k.dokument.id, toast.warning);
            }
            druckePdf(pdf);
            // Verlauf-Reset nur beim endgültigen Druck, der Vorschau-Druck lässt ihn stehen.
            if (endgueltig) k.verlaufLeeren();
        } catch (err) {
            console.error('Fehler beim Drucken:', err);
            toast.error('Drucken fehlgeschlagen: ' + (err instanceof Error ? err.message : ''));
        }
    };

    return { offen, oeffnen, schliessen: () => setOffen(false), drucken };
}
