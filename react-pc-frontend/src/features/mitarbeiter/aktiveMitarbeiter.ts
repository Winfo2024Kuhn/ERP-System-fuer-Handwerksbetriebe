import { useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';

/** Ein aktiver Mitarbeiter für Auswahllisten, mit seinem Monatslohn im laufenden Monat. */
export interface AktiverMitarbeiter {
    id: number;
    name: string;
    monatslohnAktuell: number | null;
}

interface MitarbeiterRoh {
    id: number;
    vorname: string;
    nachname: string;
    aktiv: boolean;
    monatslohnAktuell?: number | null;
}

/** Nur aktive, nach Nachname sortiert, Name als „Vorname Nachname“. */
export function aktiveMitarbeiterAuswahl(liste: MitarbeiterRoh[] | null | undefined): AktiverMitarbeiter[] {
    return auswahl(liste, true);
}

/** Ausgeschiedene (nicht mehr aktive), sortiert wie die aktiven; z. B. für die letzte Abrechnung nach dem Austritt. */
export function ausgeschiedeneMitarbeiterAuswahl(liste: MitarbeiterRoh[] | null | undefined): AktiverMitarbeiter[] {
    return auswahl(liste, false);
}

function auswahl(liste: MitarbeiterRoh[] | null | undefined, aktiv: boolean): AktiverMitarbeiter[] {
    if (!Array.isArray(liste)) return [];
    return liste
        .filter(m => m.aktiv === aktiv)
        .sort((a, b) => a.nachname.localeCompare(b.nachname, 'de') || a.vorname.localeCompare(b.vorname, 'de'))
        .map(m => ({ id: m.id, name: `${m.vorname} ${m.nachname}`.trim(), monatslohnAktuell: m.monatslohnAktuell ?? null }));
}

/**
 * Lädt die Mitarbeiter einmal (ein Betrieb hat wenige; `GET /api/mitarbeiter` liefert alle) und teilt sie
 * in aktive (`mitarbeiter`) und `ausgeschiedene`. Fehler gehen als Toast raus, die Listen bleiben dann leer.
 */
export function useAktiveMitarbeiter() {
    const { error: zeigeFehler } = useToast();
    const [listen, setListen] = useState<{ aktive: AktiverMitarbeiter[]; ausgeschiedene: AktiverMitarbeiter[] } | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);

    useEffect(() => {
        const abbruch = new AbortController();
        apiJson<MitarbeiterRoh[]>('/api/mitarbeiter', { signal: abbruch.signal }, 'Die Mitarbeiter konnten nicht geladen werden.')
            .then(liste => setListen({ aktive: aktiveMitarbeiterAuswahl(liste), ausgeschiedene: ausgeschiedeneMitarbeiterAuswahl(liste) }))
            .catch(err => {
                if (abbruch.signal.aborted) return;
                const meldung = fehlerText(err, 'Die Mitarbeiter konnten nicht geladen werden.');
                setFehler(meldung);
                setListen({ aktive: [], ausgeschiedene: [] });
                zeigeFehler(meldung);
            });
        return () => abbruch.abort();
    }, [zeigeFehler]);

    return { mitarbeiter: listen?.aktive ?? [], ausgeschiedene: listen?.ausgeschiedene ?? [], laedt: listen === null, fehler };
}
