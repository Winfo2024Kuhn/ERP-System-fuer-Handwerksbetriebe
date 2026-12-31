import { Building2, Check, PanelLeftClose, Search, Square, User, UserPlus, type LucideIcon } from 'lucide-react';
import { memo, useMemo, useState } from 'react';
import { Input } from '../../../components/ui/input';
import { cn } from '../../../lib/utils';
import { bausteinListe, type BausteinAbschnitt, type BausteinEintrag } from '../bausteine';
import { beginneAblage } from '../flaeche/ablage';
import type { OrganigrammAenderungen, OrganigrammBausteine, OrganigrammInhalt } from '../typen';
import { LeistenAbschnitt } from './LeistenAbschnitt';
import { useAbschnitte } from './useAbschnitte';

const SYMBOLE: Record<BausteinEintrag['baustein']['art'], LucideIcon> = {
  MITARBEITER: User, ABTEILUNG: Building2, POSITION: UserPlus, FREI: Square,
};

/** Die langen Abschnitte scrollen, ihre Köpfe bleiben dabei beide sichtbar. */
const KLEBT: Partial<Record<BausteinAbschnitt['titel'], string>> = { Mitarbeiter: 'sticky top-0 z-10', Abteilungen: 'sticky bottom-0 top-8 z-10 border-t border-slate-200' };

interface BausteinLeisteProps {
  bausteine: OrganigrammBausteine;
  karten: OrganigrammInhalt['karten'];
  aenderungen: OrganigrammAenderungen;
  onEinsetzen: (eintrag: BausteinEintrag) => void;
  onZuklappen: () => void;
}

/** Links: was sich aufs Blatt setzen lässt. Ziehen, anklicken oder mit Enter einsetzen. */
export const BausteinLeiste = memo(function BausteinLeiste({ bausteine, karten, aenderungen, onEinsetzen, onZuklappen }: BausteinLeisteProps) {
  const [suche, setSuche] = useState('');
  // Treffer sind immer zuerst zu sehen; Zuklappen während der Suche gilt nur für diese Suche.
  const [beiSucheZu, setBeiSucheZu] = useState<BausteinAbschnitt['titel'][]>([]);
  const { zu, wechsle } = useAbschnitte();
  const abschnitte = useMemo(() => bausteinListe(bausteine, { karten }, aenderungen, suche), [bausteine, karten, aenderungen, suche]);
  const kurze = abschnitte.filter((a) => !(a.titel in KLEBT));
  const lange = abschnitte.filter((a) => a.titel in KLEBT);
  const sucht = suche.trim() !== '';

  const abschnitt = (a: BausteinAbschnitt) => (
    <LeistenAbschnitt
      key={a.titel} titel={a.titel} anzahl={a.eintraege.length} hatNeues={a.eintraege.some((e) => e.neu)} klebt={KLEBT[a.titel]}
      offen={sucht ? !beiSucheZu.includes(a.titel) : !zu.includes(a.titel)}
      onWechsle={() => (sucht ? setBeiSucheZu((alt) => (alt.includes(a.titel) ? alt.filter((t) => t !== a.titel) : [...alt, a.titel])) : wechsle(a.titel))}
    >
      {a.eintraege.length === 0 && (
        <p className="px-2 py-1 text-sm text-slate-500">{a.titel === 'Abteilungen' ? 'Noch keine Abteilungen.' : 'Noch keine Mitarbeiter.'}</p>
      )}
      <ul className="pb-2">
        {a.eintraege.map((e) => <li key={e.schluessel}><Zeile eintrag={e} onEinsetzen={onEinsetzen} /></li>)}
      </ul>
    </LeistenAbschnitt>
  );

  return (
    <aside aria-label="Bausteine" className="flex w-64 shrink-0 flex-col border-r border-slate-200 bg-white">
      <div className="flex items-center justify-between gap-2 px-4 pb-2 pt-3">
        <h2 className="text-sm font-semibold text-slate-900">Bausteine</h2>
        <button type="button" onClick={onZuklappen} aria-label="Bausteine einklappen" title="Einklappen" className="rounded p-1 text-slate-500 transition-colors hover:bg-slate-100 hover:text-slate-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
          <PanelLeftClose className="h-4 w-4" aria-hidden="true" />
        </button>
      </div>
      <div className="relative px-4 pb-2">
        <Search className="pointer-events-none absolute left-7 top-2.5 max-sm:top-3.5 h-4 w-4 text-slate-400" aria-hidden="true" />
        <Input type="search" value={suche} onChange={(e) => { setSuche(e.target.value); setBeiSucheZu([]); }} placeholder="Suchen" aria-label="Bausteine suchen" className="h-9 pl-9" />
      </div>
      <p className="px-4 pb-2 text-xs text-slate-500">Aufs Blatt ziehen oder anklicken.</p>
      {kurze.length > 0 && <div className="max-h-[40%] shrink-0 overflow-y-auto border-b border-slate-200 px-2">{kurze.map(abschnitt)}</div>}
      <div data-rollbereich className="min-h-0 flex-1 overflow-y-auto px-2">
        {abschnitte.length === 0 && <p className="px-2 py-4 text-sm text-slate-500">Nichts gefunden zu „{suche.trim()}“.</p>}
        {lange.map(abschnitt)}
      </div>
    </aside>
  );
});

function Zeile({ eintrag, onEinsetzen }: { eintrag: BausteinEintrag; onEinsetzen: (eintrag: BausteinEintrag) => void }) {
  const Symbol = SYMBOLE[eintrag.baustein.art];
  return (
    <button
      type="button" draggable onDragStart={(e) => beginneAblage(e, eintrag)} onClick={() => onEinsetzen(eintrag)}
      title={`${eintrag.name} einsetzen`}
      className="flex w-full cursor-grab items-center gap-2.5 rounded-lg px-2 py-1.5 text-left transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 active:cursor-grabbing"
    >
      <Symbol className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
      <span className="min-w-0 flex-1">
        <span data-kuerzung-erlaubt className={cn('block truncate text-sm', eintrag.verwendet ? 'text-slate-500' : 'text-slate-900')}>{eintrag.name}</span>
        {eintrag.zusatz && <span data-kuerzung-erlaubt className="block truncate text-xs text-slate-500">{eintrag.zusatz}</span>}
      </span>
      {eintrag.neu && <span className="shrink-0 rounded-full bg-rose-50 px-2 py-0.5 text-xs font-medium text-rose-700">Neu</span>}
      {eintrag.verwendet && <Check className="h-4 w-4 shrink-0 text-emerald-600" aria-label="auf dem Blatt" />}
    </button>
  );
}
