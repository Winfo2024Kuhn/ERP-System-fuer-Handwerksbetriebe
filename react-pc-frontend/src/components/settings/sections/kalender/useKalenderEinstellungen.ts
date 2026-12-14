import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../../ui/toast';
import { fehlerText } from '../../../../lib/apiFehler';
import type { KalenderEinstellungen } from './kalenderEinstellungen';
import { kalenderEinstellungenApi } from './kalenderEinstellungenApi';

export interface Abteilung {
    id: number;
    name: string;
}

const LADEFEHLER = 'Die Kalender-Einstellungen konnten nicht geladen werden.';
const SPEICHERFEHLER = 'Die Kalender-Einstellungen konnten nicht gespeichert werden.';

/**
 * Lädt die Kalender-Einstellungen und die Abteilungen und speichert immer den
 * ganzen Stand (`PUT` erwartet Frist und Sichtregeln zusammen). Jede Karte
 * reicht nur ihren Teil herein; der andere bleibt wie gespeichert.
 */
export function useKalenderEinstellungen() {
    const toast = useToast();
    const [gespeichert, setGespeichert] = useState<KalenderEinstellungen | null>(null);
    const [abteilungen, setAbteilungen] = useState<Abteilung[]>([]);
    const [ladeFehler, setLadeFehler] = useState('');
    const [laedt, setLaedt] = useState(true);

    // Ladeanzeige und Fehler setzt `erneutLaden` vorab zurück; beim ersten Laden stimmen die Startwerte.
    const laden = useCallback(() => Promise.all([kalenderEinstellungenApi.laden(), kalenderEinstellungenApi.abteilungen().catch((err: unknown) => {
            // Ohne Abteilungen bleibt die Frist einstellbar; die Chips fehlen dann.
            toast.error(fehlerText(err, 'Die Abteilungen konnten nicht geladen werden.'));
            return [] as Abteilung[];
        })])
            .then(([einstellungen, liste]) => {
                setGespeichert(einstellungen);
                setAbteilungen(Array.isArray(liste) ? liste : []);
            })
            .catch((err: unknown) => {
                const text = fehlerText(err, LADEFEHLER);
                setLadeFehler(text);
                toast.error(text);
            })
            .finally(() => setLaedt(false)), [toast]);

    useEffect(() => { void laden(); }, [laden]);

    const erneutLaden = useCallback(() => {
        setLaedt(true);
        setLadeFehler('');
        void laden();
    }, [laden]);

    /** Speichert den Teil einer Karte; liefert den gespeicherten Stand oder `null` bei Fehler. */
    const speichern = useCallback(async (teil: Partial<KalenderEinstellungen>, erfolg: string): Promise<KalenderEinstellungen | null> => {
        if (!gespeichert) return null;
        try {
            const neu = await kalenderEinstellungenApi.speichern({ ...gespeichert, ...teil });
            setGespeichert(neu);
            toast.success(erfolg);
            return neu;
        } catch (err) {
            toast.error(fehlerText(err, SPEICHERFEHLER));
            return null;
        }
    }, [gespeichert, toast]);

    return { gespeichert, abteilungen, laedt, ladeFehler, erneutLaden, speichern };
}
