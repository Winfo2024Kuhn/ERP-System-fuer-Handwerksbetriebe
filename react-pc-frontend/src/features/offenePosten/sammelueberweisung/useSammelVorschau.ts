import { useCallback, useMemo, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useEntprellterWert } from '../../../hooks/useEntprellterWert';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { ladeVorschau } from './sammelApi';
import { entwuerfeNachVorschau, pruefeSammel, type BetragEntwuerfe, type SammelVorschau } from './sammelRechnung';

/** Wartezeit nach einer Datumsänderung, bevor die Übersicht neu geladen wird. */
const ENTPRELLUNG_MS = 300;

/**
 * Übersicht der Sammelüberweisung zu einem Ausführungsdatum. Ein neues Datum lädt entprellt neu,
 * späte Antworten werden verworfen. Beträge stehen als Text im Feld; unberührte folgen der neuen
 * Übersicht (Skonto ja/nein), selbst geänderte bleiben stehen.
 */
export function useSammelVorschau(ids: readonly number[], startDatum: string, canApprove: boolean) {
    const toast = useToast();
    const [datum, setDatum] = useState(startDatum);
    const entprellt = useEntprellterWert(datum, ENTPRELLUNG_MS);
    const schluessel = `${ids.join(',')}|${entprellt}`;
    const lader = useCallback((signal: AbortSignal) => ladeVorschau(ids, entprellt, signal), [ids, entprellt]);
    const geladen = useGeladeneDaten<SammelVorschau>(schluessel, lader, toast.error,
        'Die Übersicht der Sammelüberweisung konnte nicht geladen werden.');

    const [entwuerfe, setEntwuerfe] = useState<BetragEntwuerfe>({});
    const [abgeglichen, setAbgeglichen] = useState<SammelVorschau | null>(null);
    // Neue Übersicht: Beträge im selben Render nachziehen (kein Effekt, kein Flackern alter Werte).
    if (geladen.daten && geladen.daten !== abgeglichen) {
        setAbgeglichen(geladen.daten);
        setEntwuerfe(entwuerfeNachVorschau(geladen.daten.posten, entwuerfe));
    }

    const setzeBetrag = useCallback((id: number, text: string) => {
        setEntwuerfe(vorher => ({ ...vorher, [id]: { text, eigen: true } }));
    }, []);

    const posten = geladen.daten?.posten;
    const pruefung = useMemo(() => pruefeSammel(posten ?? [], entwuerfe, canApprove), [posten, entwuerfe, canApprove]);

    return {
        datum,
        setzeDatum: setDatum,
        vorschau: geladen.daten,
        /** Lädt gerade (erstes Mal oder neues Datum). */
        laedt: geladen.laedt || datum !== entprellt,
        /** Die angezeigte Übersicht gehört noch zu einem anderen Datum. */
        veraltet: geladen.veraltet || datum !== entprellt,
        fehler: geladen.fehler,
        neuLaden: geladen.neuLaden,
        entwuerfe,
        setzeBetrag,
        pruefung,
    };
}
