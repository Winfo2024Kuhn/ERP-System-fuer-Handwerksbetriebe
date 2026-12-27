import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import { bildeAbwesenheitsBloecke, type KalenderInhalt } from './kalenderModell';
import type { Feiertag, Geburtstag, MitarbeiterKurz, TeamAbwesenheit, Termin } from './kalenderTypen';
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
const LEER: KalenderInhalt = { termine: [], bloecke: [], feiertage: [], geburtstage: [] };

/** Liste aus einer Antwort, die fehlschlagen darf; `null`, wenn sie nicht geladen werden konnte. */
async function nebenListe<T>(res: Response | null): Promise<T[] | null> {
    if (!res?.ok) return null;
    const daten: unknown = await res.json().catch(() => null);
    return Array.isArray(daten) ? (daten as T[]) : null;
}

/** „Geburtstage und Abwesenheiten konnten nicht geladen werden.“; `null`, wenn nichts fehlt. */
export function nebenlistenHinweis(fehlend: string[]): string | null {
    if (fehlend.length === 0) return null;
    const aufzaehlung = fehlend.length === 1
        ? fehlend[0]
        : `${fehlend.slice(0, -1).join(', ')} und ${fehlend[fehlend.length - 1]}`;
    return `${aufzaehlung} konnten nicht geladen werden.`;
}

const GEBURTSTAG_ARTEN: readonly string[] = ['MITARBEITER', 'KUNDE', 'KUNDE_ANSPRECHPARTNER', 'LIEFERANT_ANSPRECHPARTNER'];

/** Nur Einträge mit Datum, Name und bekannter Art; alles andere würde als Chip ohne Sinn erscheinen. */
export function istGeburtstag(wert: unknown): wert is Geburtstag {
    const g = wert as Partial<Geburtstag> | null;
    return !!g && typeof g.datum === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(g.datum)
        && typeof g.name === 'string' && g.name.trim() !== '' && GEBURTSTAG_ARTEN.includes(String(g.art));
}

/**
 * Lädt Termine (auch Rückmelde-Termine zu Website-Anfragen), Team-Abwesenheiten,
 * Geburtstage und Feiertage genau für den sichtbaren Zeitraum (höchstens sechs
 * Wochen, die Geburtstage erlauben bis 100 Tage). Späte Antworten eines alten
 * Zeitraums werden verworfen. Fehlen nur Abwesenheiten, Geburtstage oder Feiertage,
 * bleibt der Kalender mit den Terminen nutzbar und ein gesammelter Toast nennt, was fehlt;
 * derselbe Hinweis kommt beim Blättern nicht erneut, erst nachdem einmal alles geladen war.
 * Fehlen die Termine, gibt es Fehlertext und Toast.
 */
export function useKalenderDaten({ von, bis }: Zeitraum) {
    const toast = useToast();
    const [inhalt, setInhalt] = useState<KalenderInhalt>(LEER);
    const [laden, setLaden] = useState(true);
    const [fehler, setFehler] = useState<string | null>(null);
    const [zaehler, setZaehler] = useState(0);
    const ladeNummer = useRef(0);
    const letzterHinweis = useRef<string | null>(null);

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
            fetch(`/api/kalender/geburtstage?${zeitraum}`).catch(() => null),
            ...jahreImZeitraum({ von, bis }).map(jahr => fetch(`/api/zeiterfassung/feiertage?jahr=${jahr}`).catch(() => null)),
        ])
            .then(async ([kalenderRes, abwesenheitRes, geburtstagRes, ...feiertagRes]) => {
                if (!kalenderRes.ok) throw new Error(await leseFehlermeldung(kalenderRes, 'Die Termine konnten nicht geladen werden.'));
                const termine = alsListe<Termin>(await kalenderRes.json());
                const abwesenheiten = await nebenListe<TeamAbwesenheit>(abwesenheitRes);
                const geburtstage = await nebenListe<unknown>(geburtstagRes);
                const feiertageJeJahr = await Promise.all(feiertagRes.map(res => nebenListe<Feiertag>(res)));
                if (nummer !== ladeNummer.current) return; // Inzwischen wurde weitergeblättert.
                const fehlend = [
                    geburtstage === null && 'Geburtstage',
                    abwesenheiten === null && 'Abwesenheiten',
                    feiertageJeJahr.includes(null) && 'Feiertage',
                ].filter((name): name is string => typeof name === 'string');
                const hinweis = nebenlistenHinweis(fehlend);
                if (hinweis && hinweis !== letzterHinweis.current) toast.error(hinweis);
                letzterHinweis.current = hinweis;
                setInhalt({
                    termine,
                    bloecke: bildeAbwesenheitsBloecke(abwesenheiten ?? []),
                    feiertage: feiertageJeJahr.flatMap(liste => liste ?? []),
                    geburtstage: (geburtstage ?? []).filter(istGeburtstag),
                });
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
