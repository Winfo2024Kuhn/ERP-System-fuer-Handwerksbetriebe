import { ChevronDown, ChevronRight } from 'lucide-react';
import { useId, useRef, type ReactNode } from 'react';
import { cn } from '../../../lib/utils';
import type { BausteinAbschnitt } from '../bausteine';

interface LeistenAbschnittProps {
  titel: BausteinAbschnitt['titel'];
  anzahl: number;
  hatNeues: boolean;
  offen: boolean;
  onWechsle: () => void;
  /** Klebt der Kopf beim Scrollen am Rand, steht hier wo (Tailwind-Klassen). */
  klebt?: string;
  children: ReactNode;
}

/** Auf- und zuklappbarer Abschnitt der Bausteinleiste. */
export function LeistenAbschnitt({ titel, anzahl, hatNeues, offen, onWechsle, klebt, children }: LeistenAbschnittProps) {
  const id = useId();
  const inhalt = useRef<HTMLDivElement>(null);
  const Pfeil = offen ? ChevronDown : ChevronRight;

  /** Klebt der Kopf unten und sein Inhalt liegt noch darunter, führt der Klick dorthin, statt Unsichtbares zuzuklappen. */
  const klick = () => {
    const rolle = inhalt.current?.closest<HTMLElement>('[data-rollbereich]');
    const verborgen = () => !!rolle && !!inhalt.current && inhalt.current.getBoundingClientRect().top >= rolle.getBoundingClientRect().bottom - 1 && rolle.clientHeight > 0;
    const zeige = () => inhalt.current?.scrollIntoView({ block: 'nearest' });
    if (offen && verborgen()) {
      zeige();
      return;
    }
    onWechsle();
    if (!offen) requestAnimationFrame(() => { if (verborgen()) zeige(); });
  };

  return (
    // `contents`: So kleben die Köpfe im ganzen Rollbereich und nicht nur im eigenen Abschnitt.
    <section aria-label={titel} className="contents">
      <h3 className={cn('shrink-0 bg-white', klebt)}>
        <button
          type="button" onClick={klick} aria-expanded={offen} aria-controls={id} aria-label={`${titel}, ${anzahl}${hatNeues ? ', Neues dabei' : ''}`}
          className="flex h-8 w-full items-center gap-1.5 rounded-lg px-2 text-left text-xs font-semibold text-slate-600 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
        >
          <Pfeil className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
          <span className="flex-1">{titel}</span>
          {hatNeues && !offen && <span className="rounded-full bg-rose-50 px-2 py-0.5 text-xs font-medium text-rose-700">Neu</span>}
          <span className="font-normal tabular-nums text-slate-500">{anzahl}</span>
        </button>
      </h3>
      <div id={id} ref={inhalt} className={klebt ? 'scroll-mb-8 scroll-mt-8' : undefined}>{offen && children}</div>
    </section>
  );
}
