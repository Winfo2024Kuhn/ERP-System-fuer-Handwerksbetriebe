import { useCallback, useEffect, useRef, useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { apiAnfrage, apiJson, fehlerText } from '../../lib/apiFehler';
import type { AnsprechpartnerBereich } from './ansprechpartnerBereich';
import { anzeigeName, zuAnfrage, type AnsprechpartnerEntwurf, type Ansprechpartner } from './ansprechpartnerEntwurf';

const LADEN_FEHLER = 'Ansprechpartner konnten nicht geladen werden.';

/** Laufender Vorgang an einer Person. */
export interface AnsprechpartnerVorgang {
    id: number;
    art: 'loeschen' | 'haupt';
}

/** Wie der Server: Hauptperson zuerst, dann nach Nachname und Vorname. */
function sortiert(liste: Ansprechpartner[]): Ansprechpartner[] {
    const schluessel = (a: Ansprechpartner) => `${a.nachname}\u0000${a.vorname ?? ''}`;
    return [...liste].sort((a, b) => Number(b.hauptansprechpartner === true) - Number(a.hauptansprechpartner === true)
        || schluessel(a).localeCompare(schluessel(b), 'de', { sensitivity: 'base' }));
}

/**
 * Ansprechpartner eines Lieferanten oder Kunden: lädt beim Einbinden (also erst,
 * wenn der Reiter offen ist), legt an, ändert, löscht und legt beim Kunden die
 * Hauptperson fest. `liste === undefined` heißt „lädt noch“, `fehler` heißt „Laden
 * ist gescheitert“. `onHauptGeaendert` meldet jede Änderung an der Hauptperson.
 */
export function useAnsprechpartner(bereich: AnsprechpartnerBereich, besitzerId: number, onHauptGeaendert?: () => void) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [liste, setListe] = useState<Ansprechpartner[] | undefined>(undefined);
    const [fehler, setFehler] = useState(false);
    const [ladeRunde, setLadeRunde] = useState(0);
    const [speichert, setSpeichert] = useState(false);
    const [laufend, setLaufend] = useState<AnsprechpartnerVorgang | null>(null);
    // Sperrt einen zweiten Klick sofort, noch bevor React neu gezeichnet hat.
    const beschaeftigtRef = useRef(false);
    const basis = `/api/${bereich.pfad}/${besitzerId}/ansprechpartner`;

    useEffect(() => {
        const abbruch = new AbortController();
        apiJson<Ansprechpartner[]>(basis, { signal: abbruch.signal }, LADEN_FEHLER)
            .then((daten) => {
                setListe(Array.isArray(daten) ? daten : []);
                setFehler(false);
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                setFehler(true);
                toast.error(fehlerText(err, LADEN_FEHLER));
            });
        return () => abbruch.abort();
    }, [basis, ladeRunde, toast]);

    /** Nach einem Ladefehler: noch einmal versuchen. */
    const neuLaden = useCallback(() => {
        setFehler(false);
        setListe(undefined);
        setLadeRunde(r => r + 1);
    }, []);

    /** Legt an (`id === null`) oder ändert. Liefert true, wenn gespeichert wurde. */
    const speichern = async (entwurf: AnsprechpartnerEntwurf, id: number | null): Promise<boolean> => {
        if (beschaeftigtRef.current) return false;
        beschaeftigtRef.current = true;
        setSpeichert(true);
        try {
            const gespeichert = await apiJson<Ansprechpartner>(id === null ? basis : `${basis}/${id}`, {
                method: id === null ? 'POST' : 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(zuAnfrage(entwurf)),
            }, 'Ansprechpartner konnte nicht gespeichert werden.');
            setListe(vorher => sortiert([...(vorher ?? []).filter(a => a.id !== gespeichert.id), gespeichert]));
            if (gespeichert.hauptansprechpartner) onHauptGeaendert?.();
            return true;
        } catch (err) {
            toast.error(fehlerText(err, 'Ansprechpartner konnte nicht gespeichert werden.'));
            return false;
        } finally {
            beschaeftigtRef.current = false;
            setSpeichert(false);
        }
    };

    const loeschen = async (ap: Ansprechpartner): Promise<void> => {
        if (beschaeftigtRef.current) return;
        const name = anzeigeName({ ...ap, anrede: null });
        const folge = ap.hauptansprechpartner ? ' Neue Dokumente und E-Mails verwenden danach den Kundennamen.' : '';
        const bestaetigt = await confirmDialog({
            title: 'Ansprechpartner löschen',
            message: `${name} löschen? Die Person verschwindet auch aus der Anruferkennung und dem FRITZ!Box-Telefonbuch.${folge} Das lässt sich nicht rückgängig machen.`,
            variant: 'danger',
            confirmLabel: 'Ansprechpartner löschen',
        });
        if (!bestaetigt) return;
        beschaeftigtRef.current = true;
        setLaufend({ id: ap.id, art: 'loeschen' });
        try {
            await apiAnfrage(`${basis}/${ap.id}`, { method: 'DELETE' }, `${name} konnte nicht gelöscht werden.`);
            setListe(vorher => (vorher ?? []).filter(a => a.id !== ap.id));
            if (ap.hauptansprechpartner) onHauptGeaendert?.();
        } catch (err) {
            toast.error(fehlerText(err, `${name} konnte nicht gelöscht werden.`));
        } finally {
            beschaeftigtRef.current = false;
            setLaufend(null);
        }
    };

    /** Macht die Person zur Hauptperson; der Server liefert die ganze Liste neu sortiert. */
    const alsHauptFestlegen = async (ap: Ansprechpartner): Promise<void> => {
        if (beschaeftigtRef.current) return;
        const name = anzeigeName({ ...ap, anrede: null });
        const meldung = `${name} konnte nicht als Hauptansprechpartner festgelegt werden.`;
        beschaeftigtRef.current = true;
        setLaufend({ id: ap.id, art: 'haupt' });
        try {
            setListe(await apiJson<Ansprechpartner[]>(`${basis}/${ap.id}/haupt`, { method: 'PUT' }, meldung));
            toast.success(`${name} ist jetzt Hauptansprechpartner.`);
            onHauptGeaendert?.();
        } catch (err) {
            toast.error(fehlerText(err, meldung));
        } finally {
            beschaeftigtRef.current = false;
            setLaufend(null);
        }
    };

    return { liste, fehler, neuLaden, speichern, speichert, loeschen, alsHauptFestlegen, laufend };
}
