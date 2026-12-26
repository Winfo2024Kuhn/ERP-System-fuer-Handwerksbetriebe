import { useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { refreshNotifications } from '../../../lib/notificationRefresh';
import { RUECKGAENGIG_MS } from '../../../lib/rueckgaengig';
import type { Abwesenheit } from './abwesenheitApi';

const meldungsSchluessel = (id: number) => `abwesenheit-schalter-${id}`;

/**
 * Schalter an der Statuskarte: springt sofort um, speichert und bietet „Rückgängig“ an.
 * Klappt das Speichern nicht, steht er wieder wie vorher.
 */
export function useAntwortSchalter<T extends Abwesenheit>(speichere: (eintrag: T) => Promise<T>, uebernimm: (neu: T) => void) {
    const toast = useToast();
    const [wunsch, setWunsch] = useState<ReadonlyMap<number, boolean>>(() => new Map());
    const laufend = useRef(new Set<number>());

    const schalte = async (eintrag: T, an: boolean) => {
        if (laufend.current.has(eintrag.id)) return;
        laufend.current.add(eintrag.id);
        toast.schliessen(meldungsSchluessel(eintrag.id));
        setWunsch((alt) => new Map(alt).set(eintrag.id, an));
        try {
            const neu = await speichere({ ...eintrag, aktiv: an });
            uebernimm(neu);
            refreshNotifications();
            toast.success(`Automatische Antwort ${an ? 'eingeschaltet' : 'ausgeschaltet'}.`, {
                aktion: { label: 'Rückgängig', onClick: () => void schalte(neu, !an) },
                dauerMs: RUECKGAENGIG_MS,
                schluessel: meldungsSchluessel(eintrag.id),
            });
        } catch (err) {
            toast.error(fehlerText(err, 'Abwesenheit konnte nicht gespeichert werden.'));
        } finally {
            laufend.current.delete(eintrag.id);
            setWunsch((alt) => {
                const neu = new Map(alt);
                neu.delete(eintrag.id);
                return neu;
            });
        }
    };

    return {
        istAn: (eintrag: T) => wunsch.get(eintrag.id) ?? eintrag.aktiv,
        laeuft: (eintrag: T) => wunsch.has(eintrag.id),
        schalte,
        /** Vor dem Bearbeiten oder Löschen: Ein altes „Rückgängig“ würde sonst den neuen Stand überschreiben. */
        vergissRueckgaengig: (id: number) => toast.schliessen(meldungsSchluessel(id)),
    };
}

export type AntwortSchalter<T extends Abwesenheit> = ReturnType<typeof useAntwortSchalter<T>>;
