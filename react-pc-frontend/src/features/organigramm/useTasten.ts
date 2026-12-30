import { useEffect } from 'react';
import { useEreignis } from './flaeche/useEreignis';

export interface TastenZiele {
  rueckgaengig: () => void;
  wiederhole: () => void;
  kopieren: () => void;
  einfuegen: () => void;
  verdoppeln: () => void;
  allesWaehlen: () => void;
  nichtsWaehlen: () => void;
  loeschen: () => void;
  ruecke: (dx: number, dy: number) => void;
}

const PFEILE: Record<string, [number, number]> = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] };

function tipptGerade(ziel: EventTarget | null): boolean {
  return ziel instanceof HTMLElement && (ziel.isContentEditable || ziel.matches('input, textarea, select, [role="combobox"], [role="listbox"]'));
}

/** Entf und Pfeile gelten nur auf der Zeichenfläche, nicht auf einem Knopf oder Regler daneben. */
function aufDerFlaeche(ziel: EventTarget | null): boolean {
  return ziel === document.body || (ziel instanceof Element && ziel.closest('.org-flaeche') !== null);
}

/** Tastenkürzel des Editors. In Eingabefeldern und offenen Fenstern greift nichts davon; Speichern steht in `useSpeichernTaste`. */
export function useTasten(ziele: TastenZiele, aktiv: boolean) {
  const taste = useEreignis((e: KeyboardEvent) => {
    if (e.defaultPrevented || document.querySelector('[role="dialog"], [role="menu"]')) return;
    const befehl = e.metaKey || e.ctrlKey;
    const buchstabe = e.key.toLowerCase();
    if (tipptGerade(e.target)) return;
    if (befehl && !e.altKey) {
      const wahl: Record<string, () => void> = {
        z: e.shiftKey ? ziele.wiederhole : ziele.rueckgaengig, y: ziele.wiederhole,
        v: ziele.einfuegen, d: ziele.verdoppeln, a: ziele.allesWaehlen,
      };
      // Markierten Text (etwa in einer Meldung) weiterhin normal kopieren lassen.
      if (buchstabe === 'c' && !window.getSelection()?.toString()) wahl.c = ziele.kopieren;
      if (!wahl[buchstabe]) return;
      e.preventDefault();
      wahl[buchstabe]();
      return;
    }
    if (!aufDerFlaeche(e.target)) return;
    if (e.key === 'Escape') ziele.nichtsWaehlen();
    else if (e.key === 'Delete' || e.key === 'Backspace') {
      e.preventDefault();
      ziele.loeschen();
    } else if (PFEILE[e.key]) {
      e.preventDefault();
      const weite = e.shiftKey ? 5 : 1;
      ziele.ruecke(PFEILE[e.key][0] * weite, PFEILE[e.key][1] * weite);
    }
  });
  useEffect(() => {
    if (!aktiv) return;
    window.addEventListener('keydown', taste);
    return () => window.removeEventListener('keydown', taste);
  }, [aktiv, taste]);
}
