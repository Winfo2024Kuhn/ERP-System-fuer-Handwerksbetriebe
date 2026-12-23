import { useEffect } from 'react';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { ladeSteuerangaben } from './steuerNachladen';

interface Optionen {
    dokument: AusgangsGeschaeftsDokument | null;
    /** Aus, solange sich nichts umstellen lässt (nur Lesen, alter Stand). */
    aktiv: boolean;
    setDokument: (neu: (d: AusgangsGeschaeftsDokument | null) => AusgangsGeschaeftsDokument | null) => void;
}

/**
 * Ist § 13b gesperrt, liegt es meist am Kunden: Die USt-IdNr. fehlt oder er ist nicht als
 * Firma angelegt. Das ändert der Nutzer in einem anderen Tab. Kommt er zurück, fragt der
 * Editor nach, damit der Schalter ohne Neuladen frei wird. Bei Kleinunternehmern gibt es
 * keinen Schalter (`bauleistung` ist null), dort zählt der Sperrgrund von „Umsatzsteuer umstellen“.
 */
export function useSteuerangabenAuffrischen({ dokument, aktiv, setDokument }: Optionen) {
    const gesperrt = aktiv && !!(dokument?.bauleistung?.sperrgrund || dokument?.steuerartSperrgrund);
    useEffect(() => {
        if (!gesperrt || !dokument) return;
        const auffrischen = async () => {
            const angaben = await ladeSteuerangaben(dokument.id);
            // Inzwischen gespeichert oder umgestellt: Dann ist der Stand im Editor der neuere.
            if (angaben) setDokument(d => (d === dokument ? { ...d, ...angaben } : d));
        };
        window.addEventListener('focus', auffrischen);
        return () => window.removeEventListener('focus', auffrischen);
    }, [gesperrt, dokument, setDokument]);
}
