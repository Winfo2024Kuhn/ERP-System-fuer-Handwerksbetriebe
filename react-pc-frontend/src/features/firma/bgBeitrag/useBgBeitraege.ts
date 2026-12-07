import { useCallback, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { ladeBgJahre, ladeBgSatz } from './bgBeitragApi';
import { BG_SEITEN_GROESSE } from './bgBeitragTypen';

/**
 * Lädt „Satz für die Kalkulation“ (`/api/firma/bg-satz`) und eine Seite „Beiträge je Jahr“ nebeneinander.
 * Beim Seitenwechsel bleiben die bisherigen Zeilen stehen, späte Antworten werden verworfen.
 * `neuLaden` holt beides neu (nach Speichern oder Korrigieren eines Bescheids und nach dem Speichern der Firma).
 */
export function useBgBeitraege() {
    const zeigeFehler = useToast().error;
    const [seite, setSeite] = useState(0);
    const satz = useGeladeneDaten('bg-satz', ladeBgSatz, zeigeFehler, 'Der Satz für die Kalkulation konnte nicht geladen werden.');
    const jahrLader = useCallback((signal: AbortSignal) => ladeBgJahre(seite, BG_SEITEN_GROESSE, signal), [seite]);
    const jahre = useGeladeneDaten(`bg-beitraege-${seite}`, jahrLader, zeigeFehler, 'Die Beiträge je Jahr konnten nicht geladen werden.');
    const satzNeu = satz.neuLaden;
    const jahreNeu = jahre.neuLaden;
    const neuLaden = useCallback(() => { satzNeu(); jahreNeu(); }, [satzNeu, jahreNeu]);
    return { satz, jahre, seite, setSeite, neuLaden };
}

export type BgBeitraege = ReturnType<typeof useBgBeitraege>;
