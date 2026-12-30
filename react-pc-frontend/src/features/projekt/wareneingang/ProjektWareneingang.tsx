import { useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { LieferungFenster } from '../../bestellungen/wareneingang/nachweis/LieferungFenster';
import { useLieferungen, useWareneingangStand } from '../../bestellungen/wareneingang/useLieferungen';
import { useOffeneLieferung } from '../../bestellungen/wareneingang/useOffeneLieferung';
import type { LieferungsFilter } from '../../bestellungen/wareneingang/wareneingangApi';
import { WareneingangReiter } from '../../bestellungen/wareneingang/WareneingangReiter';

/** Reiter „Wareneingang“ im Projekt: welche Ware kam, wer sie geprüft hat. Der Nachweis für den Prüfer am Bildschirm. */
export function ProjektWareneingang({ projektId }: { projektId: number }) {
    const toast = useToast();
    const [filter, setFilter] = useState<LieferungsFilter>({ stand: '', suche: '', projektId });
    const stand = useWareneingangStand(toast.error);
    const liste = useLieferungen(stand.geprueft && !stand.keinRecht, filter, toast.error);
    const lieferung = useOffeneLieferung();
    return (
        <>
            <WareneingangReiter liste={liste} stand={stand} filter={filter} onFilter={setFilter} onOeffnen={lieferung.oeffne} />
            {lieferung.offen !== null && (
                <LieferungFenster key={lieferung.offen} id={lieferung.offen} projektId={projektId} onGeaendert={liste.ersetze} onSchliessen={lieferung.schliesse} />
            )}
        </>
    );
}
