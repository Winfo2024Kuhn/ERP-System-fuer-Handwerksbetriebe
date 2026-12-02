import { useState } from 'react';
import type { LieferantDokument } from '../../../types';
import { formularAusDokument, type DokumentFormular, type FormularFeld } from './dokumentFormular';

/**
 * Formularstand des Dialogs. Neu befüllt wird nur beim Öffnen bzw. bei einem
 * ANDEREN Dokument – lädt der Aufrufer dasselbe Dokument neu (z. B. nach einer
 * Zuordnung), bleiben ungespeicherte Eingaben stehen.
 */
export function useDokumentFormular(isOpen: boolean, dokument: LieferantDokument | null) {
    const [formular, setFormular] = useState<DokumentFormular>(() =>
        dokument ? formularAusDokument(dokument) : formularAusDokument({ id: 0, typ: 'RECHNUNG', originalDateiname: '', uploadDatum: '', projektAnteile: [], verknuepfteDokumente: [] }));
    const [fehler, setFehler] = useState<Partial<Record<FormularFeld, string>>>({});

    const formularFuer = `${isOpen}|${dokument?.id}`;
    const [gefuelltFuer, setGefuelltFuer] = useState<string | null>(null);
    if (gefuelltFuer !== formularFuer) {
        setGefuelltFuer(formularFuer);
        if (isOpen && dokument) {
            setFormular(formularAusDokument(dokument));
            setFehler({});
        }
    }

    return { formular, setFormular, fehler, setFehler };
}
