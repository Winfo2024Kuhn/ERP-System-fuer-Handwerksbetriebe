import { useState } from 'react';
import { useToast } from '../../../ui/toast';
import { useConfirm } from '../../../ui/confirm-dialog';
import { speichereNummernRegel } from './nummernApi';
import { entwurfAus, istGeaendert, regelFuerServer } from './nummernEntwurf';
import { BEREICH_NAMEN, type NummernRegel } from './nummernTypen';

interface NummernEntwurfOptionen {
    regel: NummernRegel;
    /** Der Server hat gespeichert; `neu` ist der neue Stand. */
    onGespeichert: (neu: NummernRegel) => void;
    /** Jemand anderes war schneller (409): Regeln neu laden. */
    onVeraltet: () => void;
}

/** Entwurf eines Bereichs mit Rückfrage vor dem Speichern. Ein neuer Stand vom Server beginnt ihn neu. */
export function useNummernEntwurf({ regel, onGespeichert, onVeraltet }: NummernEntwurfOptionen) {
    const toast = useToast();
    const confirm = useConfirm();
    const [stand, setEntwurf] = useState(() => entwurfAus(regel));
    const [speichert, setSpeichert] = useState(false);
    const veraltet = stand.gespeichert !== regel;
    if (veraltet) setEntwurf(entwurfAus(regel));
    const entwurf = veraltet ? entwurfAus(regel) : stand;
    const name = BEREICH_NAMEN[regel.bereich];

    const speichern = async () => {
        const ja = await confirm({
            title: `Nummern für ${name} speichern?`,
            message: 'Gilt nur für neue Belege. Bestehende bleiben unverändert.',
            confirmLabel: 'Speichern', variant: 'info',
        });
        if (!ja) return;
        setSpeichert(true);
        const ergebnis = await speichereNummernRegel(regelFuerServer(entwurf));
        setSpeichert(false);
        if ('regel' in ergebnis) {
            toast.success(`Nummern für ${name} gespeichert.`);
            onGespeichert(ergebnis.regel);
            return;
        }
        toast.error(ergebnis.fehler);
        if (ergebnis.veraltet) onVeraltet();
    };

    return { entwurf, setEntwurf, geaendert: istGeaendert(entwurf), speichert, speichern };
}
