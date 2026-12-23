import { useId, useState } from 'react';
import { Button } from '../../ui/button';
import { AnkerPopover } from '../chip/AnkerPopover';
import type { Anker } from '../chip/ankerLage';
import { LeistungInfo } from './LeistungInfo';
import { LeistungszeitFelder } from './LeistungszeitFelder';
import { KEINE_LEISTUNGSZEIT, entwurfAus, pruefeEntwurf, type LeistungEntwurf, type Leistungszeit } from './leistungszeit';

interface LeistungsdatumPopoverProps {
    anker: Anker;
    leistung: Leistungszeit;
    onAendern: (leistung: Leistungszeit) => void;
    onSchliessen: () => void;
}

const gleich = (a: Leistungszeit, b: Leistungszeit) => a.von === b.von && a.bis === b.bis;

/**
 * Leistungsdatum eintragen (Chip im Text oder Summenzeile). Fertige Eingaben
 * gelten sofort, halbe oder falsche bleiben nur im Feld stehen.
 */
export function LeistungsdatumPopover({ anker, leistung, onAendern, onSchliessen }: LeistungsdatumPopoverProps) {
    const feldId = useId();
    const [entwurf, setEntwurf] = useState(() => entwurfAus(leistung));

    // Von außen geändert (Rückgängig bei offenem Popover): Felder nachziehen.
    const [bekannt, setBekannt] = useState(leistung);
    if (leistung !== bekannt) {
        setBekannt(leistung);
        if (!gleich(leistung, pruefeEntwurf(entwurf).wert ?? KEINE_LEISTUNGSZEIT)) setEntwurf(entwurfAus(leistung));
    }

    const aendere = (neu: LeistungEntwurf) => {
        setEntwurf(neu);
        const leer = !neu.von && (neu.art === 'tag' || !neu.bis);
        const wert = leer ? KEINE_LEISTUNGSZEIT : pruefeEntwurf(neu).wert;
        if (wert && !gleich(wert, leistung)) onAendern(wert);
    };

    const leeren = () => {
        aendere({ ...entwurf, von: '', bis: '' });
        // Der Knopf verschwindet gleich; ohne das fiele der Fokus aus dem Fenster.
        document.getElementById(feldId)?.focus();
    };

    return (
        <AnkerPopover anker={anker} titel="Leistungsdatum" breite={352} onSchliessen={onSchliessen} info={<LeistungInfo />}>
            <LeistungszeitFelder feldId={feldId} entwurf={entwurf} onChange={aendere} />
            {leistung.von && (
                <Button variant="outline" size="sm" className="mt-3" onClick={leeren}>
                    Datum leeren
                </Button>
            )}
        </AnkerPopover>
    );
}
