import type { PruefRahmenStand } from '../../../components/dokumentPruefen/usePruefRahmen';
import { useToast } from '../../../components/ui/toast';
import type { Beleg } from '../../../types';
import { useKassenstand } from '../../kasse/useKassenstand';
import { PruefBeleg, type PruefStammdaten } from './PruefBeleg';
import { speicherMeldung } from './speicherMeldung';
import { zeigeMeldung } from './zeigeMeldung';

interface Props {
    beleg: Beleg;
    stammdaten: PruefStammdaten;
    rahmen: PruefRahmenStand;
    /** Gespeichert oder verworfen: Das Fenster hat seine Arbeit getan. */
    onFertig: () => void;
    onGeaendert: () => void;
    onSpringe?: (pfad: string) => void;
}

/** Ein einzelner Beleg ohne Stapel: nach dem Hochladen oder beim Bearbeiten. */
export function EinzelBeleg({ beleg, stammdaten, rahmen, onFertig, onGeaendert, onSpringe }: Props) {
    const toast = useToast();
    const { stand, neuLaden: standNeu } = useKassenstand();
    return (
        <PruefBeleg key={beleg.id} beleg={beleg} stammdaten={stammdaten} stand={stand} onStandNeu={() => { standNeu(); onGeaendert(); }} weitere={null} onUeberspringen={onFertig}
            onUngespeichert={rahmen.merke}
            onGespeichert={(ergebnis) => { zeigeMeldung(toast, speicherMeldung(ergebnis.beleg, ergebnis), onSpringe ?? null); onGeaendert(); onFertig(); }}
            onVerworfen={() => { toast.success('Beleg verworfen.'); onGeaendert(); onFertig(); }} />
    );
}
