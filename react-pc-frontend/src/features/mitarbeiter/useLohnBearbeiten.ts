import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { aendereLohnabrechnung } from './lohnabrechnungApi';
import { lohnabrechnungTitel } from './lohnabrechnungListe';
import { bearbeitenGeaendert } from './lohnBearbeiten';
import { bruttolohnEntwurf, KI_LIEST_NOCH } from './lohnNachtragen';
import { seitenPflichtGrund } from './lohnSeiten';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import { useLohnPdfFelder } from './useLohnPdfFelder';

const NICHTS_GEAENDERT = 'Nichts geändert.';

/**
 * Zustand und Senden für „Lohnabrechnung bearbeiten“: Bruttolohn korrigieren, PDF optional ersetzen.
 * Mitarbeiter, Monat und Jahr bleiben; ohne Änderung ist „Speichern“ gesperrt.
 */
export function useLohnBearbeiten({ lohnabrechnung: la, onGespeichert, onSchliessen }: {
    lohnabrechnung: Lohnabrechnung;
    onGespeichert: () => void;
    onSchliessen: () => void;
}) {
    const toast = useToast();
    const [sendet, setSendet] = useState(false);
    const pdf = useLohnPdfFelder({ mitarbeiterId: la.mitarbeiterId, jahr: la.jahr, monat: la.monat, startBrutto: bruttolohnEntwurf(la.bruttolohn) });
    const geaendert = bearbeitenGeaendert(la.bruttolohn, pdf.werte.bruttolohn, pdf.datei);
    const sperrgrund = pdf.kiLiest ? KI_LIEST_NOCH
        : !geaendert ? NICHTS_GEAENDERT
            : pdf.seitenFehlen ? seitenPflichtGrund(la.mitarbeiterName) : null;

    const speichern = () => {
        if (sendet || sperrgrund) return;
        const werte = pdf.pruefe();
        if (!werte) return;
        setSendet(true);
        aendereLohnabrechnung(la.id, { ...werte, datei: pdf.datei })
            .then(() => {
                toast.success(`Lohnabrechnung für ${la.mitarbeiterName}, ${lohnabrechnungTitel(la)} gespeichert.`);
                setSendet(false);
                onGespeichert();
                onSchliessen();
            })
            .catch(err => {
                setSendet(false);
                toast.error(fehlerText(err, 'Die Lohnabrechnung konnte nicht gespeichert werden.'));
            });
    };

    return { pdf, sendet, sperrgrund, speichern };
}
