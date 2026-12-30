import { useState } from 'react';
import { Select } from '../../../components/ui/select-custom';
import { anzeigeRolle, TEXT_MAX, type RollenWahl } from '../karten';
import type { Karte, NameMitId } from '../typen';
import { Gruppe } from './Gruppe';
import { TextFeld } from './TextFeld';

interface RollenFeldProps {
  karte: Karte;
  positionen: readonly NameMitId[];
  onRolle: (wahl: RollenWahl) => void;
}

/** Rolle einer Karte: aus den Stammdaten, eine Position oder eigener Text. Gilt nur im Organigramm. */
export function RollenFeld({ karte, positionen, onRolle }: RollenFeldProps) {
  const [eigenerText, setEigenerText] = useState(karte.rolle !== null);
  if (karte.art === 'ABTEILUNG' || karte.art === 'FREI') {
    return (
      <Gruppe titel="Zusatz" htmlFor="org-rolle">
        <TextFeld id="org-rolle" beschriftung="Zusatz" startWert={karte.rolle ?? ''} platzhalter="Zum Beispiel ein Ort" maxLaenge={TEXT_MAX} onUebernehmen={(text) => onRolle({ text })} />
      </Gruppe>
    );
  }
  const mitStammdaten = karte.art === 'MITARBEITER' && !karte.offen;
  const zeigtText = eigenerText || karte.rolle !== null;
  const wert = zeigtText ? 'text' : karte.positionId !== null ? `p-${karte.positionId}` : 'stamm';
  const optionen = [
    ...(mitStammdaten ? [{ value: 'stamm', label: karte.positionId === null && karte.stammRolle ? `Aus den Stammdaten: ${karte.stammRolle}` : 'Aus den Stammdaten' }] : []),
    ...positionen.map((p) => ({ value: `p-${p.id}`, label: p.name })),
    // Gelöschte Position: der zuletzt gespeicherte Name bleibt wählbar.
    ...(karte.positionId !== null && !positionen.some((p) => p.id === karte.positionId) ? [{ value: `p-${karte.positionId}`, label: karte.stammRolle ?? 'Gelöschte Position' }] : []),
    { value: 'text', label: 'Eigener Text' },
  ];
  const waehle = (neu: string) => {
    setEigenerText(neu === 'text');
    if (neu === 'text') onRolle({ text: anzeigeRolle(karte) ?? '' });
    else onRolle(neu === 'stamm' ? { stammdaten: true } : { positionId: Number(neu.slice(2)) });
  };
  return (
    <Gruppe titel="Rolle" htmlFor="org-rolle">
      <Select id="org-rolle" aria-label="Rolle" options={optionen} value={wert} onChange={waehle} placeholder="Rolle wählen" />
      {zeigtText && (
        <TextFeld beschriftung="Eigener Text für die Rolle" startWert={karte.rolle ?? ''} platzhalter="Zum Beispiel Vertretung" maxLaenge={TEXT_MAX} onUebernehmen={(text) => onRolle({ text })} />
      )}
    </Gruppe>
  );
}
