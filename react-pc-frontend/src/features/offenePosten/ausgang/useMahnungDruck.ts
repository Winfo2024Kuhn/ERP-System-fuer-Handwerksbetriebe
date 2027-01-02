import { useCallback, useRef, useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { apiJson, fehlerText, KEINE_VERBINDUNG } from '../../../lib/apiFehler';
import { druckePdfUndWarte } from '../../../lib/pdfDrucken';
import type { OffenerPosten } from '../../../types';
import { mahnstufeLabel } from './ausgangsrechnung';

/** Antwort von `druck-vorbereiten` und `gedruckt`. */
interface MahnungDruckDaten {
    id: number;
    url: string;
    rechnungsdatum: string;
    /** `null`, solange nicht gedruckt: Die Frist läuft erst ab dem Druck. */
    faelligkeitsdatum: string | null;
    gedrucktAm: string | null;
}

const sende = (id: number, schritt: 'druck-vorbereiten' | 'gedruckt', ersatz: string) =>
    apiJson<MahnungDruckDaten>(`/api/mahnwesen/mahnungen/${id}/${schritt}`, { method: 'POST' }, ersatz);

/**
 * Druckt eine Mahnung, die nicht per E-Mail rausgeht: PDF vorbereiten lassen, drucken, beim ersten
 * Druck nachfragen (der Browser meldet nicht, ob wirklich gedruckt wurde) und das Druckdatum
 * speichern. Danach lädt die Liste neu, weil schon das Vorbereiten das Datum ändern kann.
 */
export function useMahnungDruck(neuLaden: () => Promise<void>) {
    const toast = useToast();
    const confirm = useConfirm();
    const [inArbeit, setInArbeit] = useState<number | null>(null);
    // Sofort sichtbar, anders als der State: schützt vor zwei Klicks im selben Render.
    const laeuft = useRef(false);

    const drucken = useCallback(async (mahnung: OffenerPosten) => {
        if (laeuft.current) return;
        laeuft.current = true;
        setInArbeit(mahnung.id);
        const stufe = mahnstufeLabel(mahnung);
        const nummer = mahnung.rechnungsnummer || stufe;
        let listeVeraltet = true;
        try {
            const { url } = await sende(mahnung.id, 'druck-vorbereiten', `${nummer} konnte nicht für den Druck vorbereitet werden.`);
            await druckePdfUndWarte(url);
            // Auch beim schon gemailten Brief fragen: Nur ein gesetztes Druckdatum bleibt stehen.
            if (mahnung.gedrucktAm) return;
            const gedruckt = await confirm({
                title: `Wurde die ${stufe} gedruckt?`,
                message: `Bei „Ja, gedruckt“ steht an ${nummer} das heutige Druckdatum. Ab heute läuft dann die Zahlungsfrist. Den Brief verschickst du selbst per Post.`,
                confirmLabel: 'Ja, gedruckt',
                cancelLabel: 'Noch nicht',
                variant: 'info',
                standardFokus: 'abbrechen',
            });
            if (!gedruckt) return;
            await sende(mahnung.id, 'gedruckt', `Das Druckdatum für ${nummer} konnte nicht gespeichert werden.`);
            toast.success(`Druckdatum für ${nummer} gespeichert. Bitte per Post verschicken.`);
        } catch (err) {
            const meldung = fehlerText(err, `${nummer} konnte nicht gedruckt werden.`);
            // Ohne Verbindung scheitert auch das Neuladen und nähme nur die Liste weg.
            listeVeraltet = meldung !== KEINE_VERBINDUNG;
            toast.error(meldung);
        } finally {
            if (listeVeraltet) await neuLaden();
            laeuft.current = false;
            setInArbeit(null);
        }
    }, [confirm, neuLaden, toast]);

    return { inArbeit, drucken };
}

export type MahnungDruck = ReturnType<typeof useMahnungDruck>;
