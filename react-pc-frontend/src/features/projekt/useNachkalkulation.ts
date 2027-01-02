import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { apiJson } from '../../lib/apiFehler';

/** Nachkalkulation eines Projekts, fertig gerechnet vom Server (auch Kundenakte und Erfolgsanalyse nehmen diese Rechnung). */
export interface Nachkalkulation {
    netto: number;
    arbeitskosten: number;
    /** `null`: Der Benutzer darf keine Rechnungen sehen. */
    material: number | null;
    /** Skonto und Nachlässe der Kunden, netto; in `ergebnis` schon abgezogen. */
    kundenabzuege: number;
    /** `null`: Der Benutzer darf keine Rechnungen sehen. */
    ergebnis: number | null;
}

export interface NachkalkulationStand {
    /** `null` beim ersten Laden und nach einem Fehler (dann `laedt = false`). */
    daten: Nachkalkulation | null;
    laedt: boolean;
}

const LADE_FEHLER = 'Arbeitskosten, Material und Ergebnis konnten nicht geladen werden. Lade die Seite neu.';

/**
 * Lädt die Nachkalkulation und lädt sie neu, sobald `projekt` ein neues Objekt ist: Die Projektseite
 * holt das Projekt nach jeder Änderung an Preis, Zeiten, Material und Rechnungszuordnung frisch.
 * Späte Antworten alter Abfragen verwirft {@link useGeladeneDaten}.
 */
export function useNachkalkulation(projekt: { id: number }): NachkalkulationStand {
    const toast = useToast();
    const [stand, setStand] = useState({ projekt, fassung: 0 });
    if (stand.projekt !== projekt) setStand({ projekt, fassung: stand.fassung + 1 });

    const { daten, laedt, fehler } = useGeladeneDaten(
        `${projekt.id}:${stand.fassung}`,
        async (signal) => ({
            projektId: projekt.id,
            zahlen: await apiJson<Nachkalkulation>(`/api/projekte/${projekt.id}/nachkalkulation`, { signal }, LADE_FEHLER),
        }),
        toast.error,
        LADE_FEHLER,
    );
    const passt = !fehler && daten?.projektId === projekt.id;
    return { daten: passt ? daten.zahlen : null, laedt };
}
