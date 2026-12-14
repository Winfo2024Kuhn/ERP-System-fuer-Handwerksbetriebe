import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import { bildeAbwesenheitsBloecke, type KalenderInhalt } from './kalenderModell';
import type { Feiertag, MitarbeiterKurz, TeamAbwesenheit, Termin } from './kalenderTypen';
import { jahreImZeitraum, type Zeitraum } from './kalenderZeit';

/** Mitarbeiter-ID des angemeldeten Benutzers aus der Benutzerauswahl, sonst `null`. */
export function eigeneMitarbeiterId(): number | null {
    try {
        const gespeichert = localStorage.getItem('frontendUserSelection');
        const id = gespeichert ? JSON.parse(gespeichert)?.mitarbeiterId : null;
        return typeof id === 'number' ? id : null;
    } catch {
        return null;
    }
}

const alsListe = <T,>(daten: unknown): T[] => (Array.isArray(daten) ? (daten as T[]) : []);
const LEER: KalenderInhalt = { termine: [], bloecke: [], feiertage: [] };

/**
 * Lädt Termine, Team-Abwesenheiten und Feiertage genau für den sichtbaren
 * Zeitraum. Späte Antworten eines alten Zeitraums werden verworfen. Fehlen nur
 * Abwesenheiten oder Feiertage, bleibt der Kalender mit den Terminen nutzbar;
 * fehlen die Termine, gibt es Fehlertext und Toast.
 */
export function useKalenderDaten({ von, bis }: Zeitraum) {
    const toast = useToast();
    const [inhalt, setInhalt] = useState<KalenderInhalt>(LEER);
    const [laden, setLaden] = useState(true);
    const [fehler, setFehler] = useState<string | null>(null);
    const [zaehler, setZaehler] = useState(0);
    const ladeNummer = useRef(0);

    // Anderer Zeitraum oder „Neu laden“: Ladeanzeige an und alten Fehler weg, bevor der Effekt lädt.
    const [anlass, setAnlass] = useState({ von, bis, zaehler });
    if (anlass.von !== von || anlass.bis !== bis || anlass.zaehler !== zaehler) {
        setAnlass({ von, bis, zaehler });
        setLaden(true);
        setFehler(null);
    }

    useEffect(() => {
        const nummer = ++ladeNummer.current;
        const params = new URLSearchParams({ von, bis });
        const mitarbeiterId = eigeneMitarbeiterId();
        if (mitarbeiterId) params.set('mitarbeiterId', String(mitarbeiterId));
        const zeitraum = `von=${encodeURIComponent(von)}&bis=${encodeURIComponent(bis)}`;
        Promise.all([
            fetch(`/api/kalender?${params.toString()}`),
            fetch(`/api/abwesenheit/team?${zeitraum}`).catch(() => null),
            ...jahreImZeitraum({ von, bis }).map(jahr => fetch(`/api/zeiterfassung/feiertage?jahr=${jahr}`).catch(() => null)),
        ])
            .then(async ([kalenderRes, abwesenheitRes, ...feiertagRes]) => {
                if (!kalenderRes.ok) throw new Error(await leseFehlermeldung(kalenderRes, 'Die Termine konnten nicht geladen werden.'));
                const termine = alsListe<Termin>(await kalenderRes.json());
                const abwesenheiten = abwesenheitRes?.ok ? alsListe<TeamAbwesenheit>(await abwesenheitRes.json().catch(() => [])) : [];
                const feiertage = (await Promise.all(feiertagRes.map(res => (res?.ok ? res.json().catch(() => []) : []))))
                    .flatMap(daten => alsListe<Feiertag>(daten));
                if (nummer !== ladeNummer.current) return; // Inzwischen wurde weitergeblättert.
                setInhalt({ termine, bloecke: bildeAbwesenheitsBloecke(abwesenheiten), feiertage });
            })
            .catch((err: unknown) => {
                if (nummer !== ladeNummer.current) return;
                // fetch wirft TypeError, wenn der Server nicht erreichbar ist.
                const text = err instanceof TypeError || !(err instanceof Error) || !err.message
                    ? 'Die Termine konnten nicht geladen werden. Bitte die Verbindung prüfen.'
                    : err.message;
                setInhalt(LEER);
                setFehler(text);
                toast.error(text);
            })
            .finally(() => {
                if (nummer === ladeNummer.current) setLaden(false);
            });
    }, [von, bis, zaehler, toast]);

    const neuLaden = useCallback(() => setZaehler(z => z + 1), []);
    return { inhalt, laden, fehler, neuLaden };
}

/** Aktive Mitarbeiter für die Teilnehmer-Auswahl, einmal je Seitenaufruf. */
export function useAktiveMitarbeiter(): MitarbeiterKurz[] {
    const toast = useToast();
    const [mitarbeiter, setMitarbeiter] = useState<MitarbeiterKurz[]>([]);
    useEffect(() => {
        fetch('/api/mitarbeiter')
            .then(res => {
                if (!res.ok) throw new Error();
                return res.json();
            })
            .then(daten => setMitarbeiter(alsListe<MitarbeiterKurz>(daten).filter(m => m.aktiv)))
            .catch(() => toast.error('Die Mitarbeiterliste für die Teilnehmer konnte nicht geladen werden.'));
    }, [toast]);
    return mitarbeiter;
}
