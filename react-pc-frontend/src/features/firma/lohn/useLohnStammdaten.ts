import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { apiJson } from '../../../lib/apiFehler';
import type { FirmaThemen } from '../firmaThemen';
import type { Gewerk, Krankenkasse, SvSatz } from './lohnStammdatenTypen';

export interface StammdatenListe<T> {
    daten: T[] | null;
    laedt: boolean;
    fehler: string | null;
    neuLaden: () => void;
}

export const LOHN_PFAD = '/api/lohn-stammdaten';

function useListe<T>(aktiv: boolean, pfad: string, name: string): StammdatenListe<T> {
    const text = `${name} konnten nicht geladen werden.`;
    return useGeladeneDaten<T[]>(aktiv ? pfad : null, signal => apiJson<T[]>(`${LOHN_PFAD}/${pfad}`, { signal }, text), useToast().error, text);
}

const anzahlText = (liste: unknown[] | null, einzahl: string, mehrzahl: string): string | undefined => {
    if (!liste) return undefined;
    if (liste.length === 0) return `Noch keine ${mehrzahl}`;
    return `${liste.length} ${liste.length === 1 ? einzahl : mehrzahl}`;
};

/**
 * Lädt Krankenkassen, SV-Sätze und Gewerke zusammen, sobald der Reiter offen ist: Es sind je
 * weniger als 50 Zeilen, dafür ist der Themenwechsel sofort da und das Verzeichnis kennt die Anzahl.
 */
export function useLohnStammdaten(aktiv: boolean) {
    const krankenkassen = useListe<Krankenkasse>(aktiv, 'krankenkassen', 'Krankenkassen');
    const svSaetze = useListe<SvSatz>(aktiv, 'sv-saetze', 'SV-Sätze');
    const gewerke = useListe<Gewerk>(aktiv, 'gewerke', 'Gewerke');
    /** Stand-Zeilen fürs Inhaltsverzeichnis; die Minijob-Grenze lädt erst mit ihrem Thema. */
    const stand: Partial<Record<FirmaThemen['lohn-stammdaten'], string>> = {
        krankenkassen: anzahlText(krankenkassen.daten, 'Kasse', 'Kassen'),
        'sv-saetze': anzahlText(svSaetze.daten, 'Satz', 'Sätze'),
        gewerke: anzahlText(gewerke.daten, 'Gewerk', 'Gewerke'),
    };
    return { krankenkassen, svSaetze, gewerke, stand };
}

export type LohnStammdaten = ReturnType<typeof useLohnStammdaten>;
