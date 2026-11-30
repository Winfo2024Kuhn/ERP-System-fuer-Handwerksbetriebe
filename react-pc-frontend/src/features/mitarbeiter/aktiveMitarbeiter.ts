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
    if (!Array.isArray(liste)) return [];
    return liste
        .filter(m => m.aktiv)
        .sort((a, b) => a.nachname.localeCompare(b.nachname, 'de') || a.vorname.localeCompare(b.vorname, 'de'))
        .map(m => ({ id: m.id, name: `${m.vorname} ${m.nachname}`.trim(), monatslohnAktuell: m.monatslohnAktuell ?? null }));
}

/**
 * Lädt die aktiven Mitarbeiter einmal (ein Betrieb hat wenige; `GET /api/mitarbeiter`
 * liefert alle). Fehler gehen als Toast raus, die Liste bleibt dann leer.
 */
export function useAktiveMitarbeiter() {
    const { error: zeigeFehler } = useToast();
    const [mitarbeiter, setMitarbeiter] = useState<AktiverMitarbeiter[] | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);

    useEffect(() => {
        const abbruch = new AbortController();
        apiJson<MitarbeiterRoh[]>('/api/mitarbeiter', { signal: abbruch.signal }, 'Die Mitarbeiter konnten nicht geladen werden.')
            .then(liste => setMitarbeiter(aktiveMitarbeiterAuswahl(liste)))
            .catch(err => {
                if (abbruch.signal.aborted) return;
                const meldung = fehlerText(err, 'Die Mitarbeiter konnten nicht geladen werden.');
                setFehler(meldung);
                setMitarbeiter([]);
                zeigeFehler(meldung);
            });
        return () => abbruch.abort();
    }, [zeigeFehler]);

    return { mitarbeiter: mitarbeiter ?? [], laedt: mitarbeiter === null, fehler };
}
