import { validateDecimalInput } from '../../../lib/numberInput';
import { ZahlFeld } from '../../stundensatz/ZahlFeld';
import { KARTE_BREITE_MAX, KARTE_BREITE_MIN, KARTE_HOEHE_MAX, KARTE_HOEHE_MIN } from '../blatt';
import { massText } from './zahlText';

interface GroessenFelderProps {
  /** null = die Karten sind verschieden groß. */
  breite: number | null;
  hoehe: number | null;
  gesperrt?: boolean;
  onGroesse: (groesse: { breite?: number; hoehe?: number }) => void;
  onUngueltig: (text: string) => void;
}

/** Breite und Höhe in Millimetern. */
export function GroessenFelder({ breite, hoehe, gesperrt, onGroesse, onUngueltig }: GroessenFelderProps) {
  const pruefe = (text: string, min: number, max: number, was: string, setze: (zahl: number) => void) => {
    const zahl = validateDecimalInput(text, { label: `${was} in mm`, required: true, min, max });
    if (!zahl.valid || zahl.value === null) {
      if (!zahl.valid) onUngueltig(zahl.message);
      return false;
    }
    setze(zahl.value);
    return true;
  };
  return (
    <div className="grid grid-cols-2 gap-2">
      <div>
        <span className="mb-1 block text-xs text-slate-500">Breite</span>
        <ZahlFeld
          startWert={breite === null ? '' : massText(breite)} beschriftung="Breite in Millimetern" einheit="mm" disabled={gesperrt} className="w-full"
          onUebernehmen={(t) => pruefe(t, KARTE_BREITE_MIN, KARTE_BREITE_MAX, 'Breite', (zahl) => onGroesse({ breite: zahl }))}
        />
      </div>
      <div>
        <span className="mb-1 block text-xs text-slate-500">Höhe</span>
        <ZahlFeld
          startWert={hoehe === null ? '' : massText(hoehe)} beschriftung="Höhe in Millimetern" einheit="mm" disabled={gesperrt} className="w-full"
          onUebernehmen={(t) => pruefe(t, KARTE_HOEHE_MIN, KARTE_HOEHE_MAX, 'Höhe', (zahl) => onGroesse({ hoehe: zahl }))}
        />
      </div>
    </div>
  );
}
