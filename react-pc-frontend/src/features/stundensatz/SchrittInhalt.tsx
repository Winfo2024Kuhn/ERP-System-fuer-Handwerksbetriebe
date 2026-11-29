import { SchrittErgebnis } from './SchrittErgebnis';
import { SchrittGewinn } from './SchrittGewinn';
import { SchrittKosten } from './SchrittKosten';
import { SchrittLeute } from './SchrittLeute';
import { SchrittStunden } from './SchrittStunden';
import type { SchrittId } from './schritte';
import type { StundensatzErgebnis } from './stundensatzTypen';
import { useEinstellungen } from './useEinstellungen';
import type { Speichere } from './useStundensatzDaten';

interface SchrittInhaltProps {
    schritt: SchrittId;
    ergebnis: StundensatzErgebnis;
    speichere: Speichere;
    neuLaden: () => void;
}

/** Zeigt den Inhalt des gewählten Schritts. */
export function SchrittInhalt({ schritt, ergebnis, speichere, neuLaden }: SchrittInhaltProps) {
    const einstellungen = useEinstellungen(ergebnis, speichere);
    switch (schritt) {
        case 'leute': return <SchrittLeute ergebnis={ergebnis} />;
        case 'kosten': return <SchrittKosten ergebnis={ergebnis} speichere={speichere} neuLaden={neuLaden} />;
        case 'stunden': return <SchrittStunden ergebnis={ergebnis} einstellungen={einstellungen} />;
        case 'gewinn': return <SchrittGewinn ergebnis={ergebnis} einstellungen={einstellungen} />;
        case 'ergebnis': return <SchrittErgebnis ergebnis={ergebnis} />;
    }
}
