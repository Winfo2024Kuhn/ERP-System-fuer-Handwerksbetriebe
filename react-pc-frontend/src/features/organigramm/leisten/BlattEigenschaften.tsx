import { validateDecimalInput } from '../../../lib/numberInput';
import { ZahlFeld } from '../../stundensatz/ZahlFeld';
import { setzeGroesseAlle } from '../bearbeiten';
import { SCHRIFT_MAX, SCHRIFT_MIN } from '../blatt';
import { TEXT_MAX } from '../karten';
import { gemeinsamerStil, GRUPPEN_NAME, kartenDerGruppe, setzeStilDerGruppe, type KartenGruppe } from '../stil';
import type { OrganigrammInhalt } from '../typen';
import { FarbWahl } from './FarbWahl';
import { GroessenFelder } from './GroessenFelder';
import { Gruppe } from './Gruppe';
import { TextFeld } from './TextFeld';
import { massText } from './zahlText';

const gleich = (werte: number[]) => (werte.length > 0 && werte.every((w) => Math.abs(w - werte[0]) < 0.05) ? werte[0] : null);

const GRUPPEN = Object.keys(GRUPPEN_NAME) as KartenGruppe[];

interface BlattEigenschaftenProps {
  inhalt: OrganigrammInhalt;
  onAendere: (bezeichnung: string, aenderung: (alt: OrganigrammInhalt) => OrganigrammInhalt) => void;
  onUngueltig: (text: string) => void;
}

/** Nichts gewählt: Einstellungen fürs ganze Blatt. */
export function BlattEigenschaften({ inhalt, onAendere, onUngueltig }: BlattEigenschaftenProps) {
  const schrift = (text: string) => {
    const zahl = validateDecimalInput(text, { label: 'Schriftgröße in pt', required: true, min: SCHRIFT_MIN, max: SCHRIFT_MAX });
    if (!zahl.valid || zahl.value === null) {
      if (!zahl.valid) onUngueltig(zahl.message);
      return false;
    }
    const schriftPt = zahl.value;
    onAendere('Schriftgröße geändert', (alt) => ({ ...alt, schriftPt }));
    return true;
  };
  return (
    <div className="space-y-5">
      {GRUPPEN.map((gruppe) => {
        const karten = kartenDerGruppe(inhalt.karten, gruppe);
        if (karten.length === 0) return null;
        const titel = `Farbe der ${GRUPPEN_NAME[gruppe]}`;
        return (
          <Gruppe key={gruppe} titel={titel}>
            <FarbWahl beschriftung={titel} wert={gemeinsamerStil(karten)} onChange={(stil) => onAendere(`${titel} geändert`, (alt) => setzeStilDerGruppe(alt, gruppe, stil))} />
          </Gruppe>
        );
      })}
      <Gruppe titel="Titel" htmlFor="org-titel">
        <TextFeld
          id="org-titel" beschriftung="Titel" startWert={inhalt.titel} maxLaenge={TEXT_MAX}
          onUebernehmen={(text) => onAendere('Titel geändert', (alt) => ({ ...alt, titel: text.trim() || 'Organigramm' }))}
        />
      </Gruppe>
      <Gruppe titel="Schriftgröße">
        <ZahlFeld startWert={massText(inhalt.schriftPt)} beschriftung="Schriftgröße in Punkt" einheit="pt" onUebernehmen={schrift} />
      </Gruppe>
      {inhalt.karten.length > 0 && (
        <Gruppe titel="Größe für alle Karten">
          <GroessenFelder
            breite={gleich(inhalt.karten.map((k) => k.breite))} hoehe={gleich(inhalt.karten.map((k) => k.hoehe))} onUngueltig={onUngueltig}
            onGroesse={(groesse) => onAendere('Kartengröße geändert', (alt) => setzeGroesseAlle(alt, groesse))}
          />
          <p className="text-xs text-slate-500">Festgesetzte Karten behalten ihre Größe.</p>
        </Gruppe>
      )}
      <p className="border-t border-slate-200 pt-4 text-sm text-slate-500">Klick eine Karte oder Linie an, um sie zu bearbeiten.</p>
    </div>
  );
}
