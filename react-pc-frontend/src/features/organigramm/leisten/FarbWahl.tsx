import { Check } from 'lucide-react';
import { useRadioGruppe } from '../../../components/ui/useRadioGruppe';
import { cn } from '../../../lib/utils';
import { KartenBild } from '../blatt/KartenBild';
import type { Karte, KartenStil } from '../typen';

const MUSTER = { breite: 26, hoehe: 14 };

function musterKarte(stil: KartenStil): Karte {
  return {
    id: stil, art: 'FREI', mitarbeiterId: null, abteilungId: null, positionId: null, titel: 'Aa', rolle: null, x: 0, y: 0, ...MUSTER,
    gesperrt: false, stil, stammName: null, stammRolle: null, stammAbteilung: null, offen: false, stammFehlt: false,
  };
}

const FARBEN = ([['KRAEFTIG', 'Firmenfarbe'], ['HELL', 'Hell'], ['SCHLICHT', 'Weiß']] as const).map(([wert, text]) => ({ wert, text, karte: musterKarte(wert) }));

interface FarbWahlProps {
  /** Name der Gruppe für Screenreader. */
  beschriftung: string;
  /** `null` bei gemischten Farben: Dann ist nichts abgehakt. */
  wert: KartenStil | null;
  onChange: (stil: KartenStil) => void;
}

/** Drei kleine Karten zum Anklicken, gezeichnet wie auf dem Blatt. Braucht die Variablen aus `blattFarben` darüber. */
export function FarbWahl({ beschriftung, wert, onChange }: FarbWahlProps) {
  const radio = useRadioGruppe(FARBEN, wert, onChange);
  return (
    <div role="radiogroup" aria-label={beschriftung} className="grid grid-cols-3 gap-1.5">
      {FARBEN.map(({ wert: stil, text, karte }, index) => {
        const gewaehlt = stil === wert;
        return (
          <button
            key={stil} {...radio(index)} aria-label={text}
            className={cn(
              'relative flex flex-col items-center gap-1.5 rounded-lg border px-1.5 pb-1.5 pt-2 text-xs transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-1',
              gewaehlt ? 'border-slate-700 bg-slate-100 font-semibold text-slate-900' : 'border-slate-200 bg-slate-50 text-slate-700 hover:border-slate-400',
            )}
          >
            <svg viewBox={`0 0 ${MUSTER.breite} ${MUSTER.hoehe}`} overflow="visible" aria-hidden="true" className="block w-[64px]">
              <KartenBild karte={karte} schriftPt={14} f={1} />
            </svg>
            <span>{text}</span>
            {gewaehlt && (
              <span className="absolute -right-1.5 -top-1.5 grid h-[18px] w-[18px] place-items-center rounded-full bg-slate-700 text-white">
                <Check className="h-3 w-3" strokeWidth={3} aria-hidden="true" />
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}
