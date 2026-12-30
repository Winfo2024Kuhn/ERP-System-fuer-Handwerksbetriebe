import { Keyboard } from 'lucide-react';
import { useState } from 'react';
import { SeitenPanel } from '../../../components/ui/seiten-panel';

const MAC = typeof navigator !== 'undefined' && /mac/i.test(navigator.userAgent);
const STRG = MAC ? 'Cmd' : 'Strg';
const ALT = MAC ? 'Wahl (Alt)' : 'Alt';

const GRUPPEN: { titel: string; zeilen: [string, string][] }[] = [
  {
    titel: 'Karten',
    zeilen: [
      ['Mehrere wählen', 'Umschalt + Klick oder Rahmen ziehen'], ['Alle wählen', `${STRG} + A`], ['Verschieben um 1 mm', 'Pfeiltasten'],
      ['Verschieben um 5 mm', 'Umschalt + Pfeiltasten'], ['Umbenennen', 'Doppelklick oder Enter'], ['Löschen', 'Entf oder Rücktaste'],
      ['Kopieren und einfügen', `${STRG} + C, ${STRG} + V`], ['Verdoppeln', `${STRG} + D`], ['Auswahl aufheben', 'Escape'],
    ],
  },
  {
    titel: 'Beim Ziehen',
    zeilen: [['Untergebene mitnehmen', 'Umschalt'], ['Kurz ohne Einrasten', ALT]],
  },
  {
    titel: 'Blatt',
    zeilen: [
      ['Blatt verschieben', 'Leertaste oder mittlere Maustaste halten und ziehen'], ['Zoomen', `${STRG} + Mausrad oder zwei Finger`],
      ['Rückgängig', `${STRG} + Z`], ['Wiederholen', `Umschalt + ${STRG} + Z`], ['Speichern', `${STRG} + S`],
    ],
  },
];

/** Knopf „Hilfe“ mit allen Tasten in einem Seitenpanel. */
export function TastenHilfe() {
  const [offen, setOffen] = useState(false);
  return (
    <>
      <button type="button" onClick={() => setOffen(true)} className="inline-flex h-8 items-center gap-1.5 rounded-lg px-2.5 text-sm text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
        <Keyboard className="h-4 w-4" aria-hidden="true" />Hilfe
      </button>
      <SeitenPanel offen={offen} onOffenChange={setOffen} titel="Bedienung und Tasten">
        <div className="space-y-6">
          <p className="text-sm text-slate-700">Zieh Bausteine von links aufs Blatt. Fahr über eine Karte und zieh von einem Punkt am Rand zu einer anderen Karte, um beide zu verbinden.</p>
          {GRUPPEN.map((g) => (
            <section key={g.titel}>
              <h3 className="text-sm font-semibold text-slate-900">{g.titel}</h3>
              <dl className="mt-2 divide-y divide-slate-100">
                {g.zeilen.map(([was, taste]) => (
                  <div key={was} className="grid grid-cols-2 gap-3 py-2 text-sm">
                    <dt className="text-slate-700">{was}</dt>
                    <dd className="text-slate-500">{taste}</dd>
                  </div>
                ))}
              </dl>
            </section>
          ))}
        </div>
      </SeitenPanel>
    </>
  );
}
