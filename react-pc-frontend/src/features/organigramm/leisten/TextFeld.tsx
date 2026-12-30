import { useState } from 'react';
import { Input } from '../../../components/ui/input';

interface TextFeldProps {
  id?: string;
  beschriftung: string;
  startWert: string;
  platzhalter?: string;
  maxLaenge: number;
  onUebernehmen: (text: string) => void;
}

/** Textfeld, das erst bei Enter oder beim Verlassen gilt; Escape stellt den alten Text wieder her. */
export function TextFeld({ id, beschriftung, startWert, platzhalter, maxLaenge, onUebernehmen }: TextFeldProps) {
  const [entwurf, setEntwurf] = useState<string | null>(null);
  const abschliessen = () => {
    if (entwurf !== null && entwurf.trim() !== startWert) onUebernehmen(entwurf);
    setEntwurf(null);
  };
  return (
    <Input
      id={id} aria-label={beschriftung} value={entwurf ?? startWert} placeholder={platzhalter} maxLength={maxLaenge} className="h-9"
      onChange={(e) => setEntwurf(e.target.value)} onBlur={abschliessen}
      onKeyDown={(e) => {
        if (e.key === 'Enter') e.currentTarget.blur();
        if (e.key === 'Escape') { e.stopPropagation(); setEntwurf(null); }
      }}
    />
  );
}
