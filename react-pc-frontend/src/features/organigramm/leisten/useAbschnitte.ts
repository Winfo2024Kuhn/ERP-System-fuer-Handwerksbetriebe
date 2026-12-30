import { useCallback } from 'react';
import { useGemerkterWert } from '../../../hooks/useGemerkterWert';
import type { BausteinAbschnitt } from '../bausteine';

type Titel = BausteinAbschnitt['titel'];

const KEINE: Titel[] = [];
const istListe = (wert: unknown): wert is Titel[] => Array.isArray(wert) && wert.every((w) => typeof w === 'string');

/** Welche Abschnitte der Bausteinleiste zugeklappt sind; der Browser merkt es sich. */
export function useAbschnitte() {
  const [zu, setZu] = useGemerkterWert<Titel[]>('organigramm-bausteine-zu', KEINE, istListe);
  const klappeAuf = useCallback((...titel: Titel[]) => setZu(zu.filter((t) => !titel.includes(t))), [zu, setZu]);
  const wechsle = useCallback((titel: Titel) => setZu(zu.includes(titel) ? zu.filter((t) => t !== titel) : [...zu, titel]), [zu, setZu]);
  return { zu, klappeAuf, wechsle };
}
