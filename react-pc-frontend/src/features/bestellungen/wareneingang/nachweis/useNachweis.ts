import { useToast } from '../../../../components/ui/toast';
import { useGeladeneDaten } from '../../../../hooks/useGeladeneDaten';
import { fehlerText } from '../../../../lib/apiFehler';
import { freigegeben } from '../ergebnis';
import { istVeraltet, wareneingangApi } from '../wareneingangApi';
import type { KlaerungErgebnis, LieferungsZeile, Nachweis, PositionsBerichtigung } from '../wareneingangTypen';

/** Speichert und meldet einen Fehler als Text zurück; `null` heißt gespeichert. */
export type Speichern<T> = (daten: T) => Promise<string | null>;
export interface Klaerung { ergebnis: KlaerungErgebnis; bemerkung: string | null }
export interface Berichtigung { grund: string; positionen: PositionsBerichtigung[] }

/** Eine Lieferung mit allem, was dazugehört, samt Klären und Berichtigen. */
export function useNachweis(id: number, projektId: number | undefined, onGeaendert: (lieferung: LieferungsZeile) => void) {
    const toast = useToast();
    const { daten: nachweis, laedt, veraltet, fehler, neuLaden, ersetze } = useGeladeneDaten(
        `${id}/${projektId ?? ''}`, signal => wareneingangApi.nachweis(id, projektId, signal), toast.error,
    );

    const speichere = async (anfrage: () => Promise<Nachweis>, erfolg: string, ersatz: string): Promise<string | null> => {
        try {
            const neu = await anfrage();
            // Die Antwort zeigt immer die ganze Lieferung. Im Projekt gilt der Ausschnitt, den gibt es nur beim Laden
            if (projektId === undefined) ersetze(neu);
            else neuLaden();
            toast.success([erfolg, nachweis && freigegeben(nachweis.dokumente, neu.dokumente)].filter(Boolean).join(' '));
            const { stand } = neu.lieferung;
            if (stand) onGeaendert({ ...neu.lieferung, stand });
            return null;
        } catch (err) {
            if (istVeraltet(err)) neuLaden();
            const text = fehlerText(err, ersatz);
            toast.error(text);
            return text;
        }
    };
    const version = nachweis?.kontrolle?.version ?? 0;
    const klaere: Speichern<Klaerung> = daten =>
        speichere(() => wareneingangApi.klaere(id, { version, ...daten }), 'Klärung gespeichert.', 'Die Klärung konnte nicht gespeichert werden.');
    const berichtige: Speichern<Berichtigung> = daten =>
        speichere(() => wareneingangApi.berichtige(id, { version, ...daten }), 'Berichtigung gespeichert.', 'Die Berichtigung konnte nicht gespeichert werden.');

    return { nachweis: veraltet ? null : nachweis, laedt, fehler, neuLaden, klaere, berichtige };
}
