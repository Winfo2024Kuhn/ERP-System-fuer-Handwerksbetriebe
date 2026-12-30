import { useGemerkterWert } from '../../hooks/useGemerkterWert';

/** Wie Bestellungen gezeigt werden. Gilt für alle Reiter und die Suche. */
export type Ansicht = 'karten' | 'liste';

const istAnsicht = (wert: unknown): wert is Ansicht => wert === 'karten' || wert === 'liste';

/** Die Wahl bleibt im Browser gemerkt. Einmal auf der Seite rufen: Ist der Speicher gesperrt, hält sie dort trotzdem über alle Reiter. */
export const useAnsicht = () => useGemerkterWert<Ansicht>('bestellungen-ansicht', 'karten', istAnsicht);
