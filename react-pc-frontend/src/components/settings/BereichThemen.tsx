import type { ReactNode } from 'react';
import { ThemenRahmen } from '../themen/ThemenRahmen';
import { loeseThemaAuf, type ThemenGruppe } from '../themen/themen';
import { adresseVon } from './useReiterInAdresse';

/** Was jeder Reiter der System-Einstellungen vom Rahmen bekommt. */
export interface BereichProps {
    /** Gewünschtes Thema aus der Adresse, noch ungeprüft. */
    thema?: string;
    onThema: (thema: string) => void;
    onSaved?: () => void;
}

interface BereichThemenProps extends Pick<BereichProps, 'thema' | 'onThema'> {
    /** Kennung des Reiters in der Adresse, z. B. `zeiterfassung`. */
    reiter: string;
    ariaLabel: string;
    gruppen: ThemenGruppe[];
    /** Baut die Karte des offenen Themas. */
    children: (thema: string) => ReactNode;
}

/** Verzeichnis und offenes Thema eines Reiters. Unbekanntes in der Adresse führt zum ersten Thema. */
export function BereichThemen({ reiter, ariaLabel, gruppen, thema, onThema, children }: BereichThemenProps) {
    const offen = loeseThemaAuf(gruppen, thema);
    return (
        <ThemenRahmen gruppen={gruppen} aktiv={offen} onWechsel={onThema} hrefFuer={(id) => adresseVon(reiter, id)} ariaLabel={ariaLabel}>
            {children(offen)}
        </ThemenRahmen>
    );
}
