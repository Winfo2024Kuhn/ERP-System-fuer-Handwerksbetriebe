import { useEffect, useState } from 'react';
import type { MouseEvent } from 'react';
import { useToast } from '../../components/ui/toast';
import type { AbwesenheitTyp, KalenderTag } from './kalenderTypen';
import { menuePosition } from './menuePosition';
import { useAbwesenheitBuchen } from './useAbwesenheitBuchen';
import type { TageAuswahl } from './useTageAuswahl';

interface Optionen {
    mitarbeiterId: number | null;
    auswahl: TageAuswahl;
    istAdmin: boolean;
    onGebucht: () => void;
}

/** Rechtsklick-Menü im Monatsraster: öffnen, schließen (auch mit Escape) und Abwesenheiten buchen. */
export function useRechtsklickMenue({ mitarbeiterId, auswahl, istAdmin, onGebucht }: Optionen) {
    const toast = useToast();
    const [offen, setOffen] = useState<{ x: number; y: number; tag: KalenderTag } | null>(null);
    const { laeuft, buchen } = useAbwesenheitBuchen(mitarbeiterId);

    useEffect(() => {
        if (!offen) return;
        const beiTaste = (e: KeyboardEvent) => { if (e.key === 'Escape') setOffen(null); };
        window.addEventListener('keydown', beiTaste);
        return () => window.removeEventListener('keydown', beiTaste);
    }, [offen]);

    const oeffnen = (e: MouseEvent, tag: KalenderTag) => {
        // Liegt der angeklickte Tag außerhalb der Markierung, gilt ab jetzt nur dieser Tag –
        // sonst würde die alte Markierung (z. B. der vorher angeklickte 9.) gebucht statt des 14.
        if (!auswahl.istMarkiert(tag.datum)) auswahl.nurDiesenTag(tag.datum);
        setOffen({ ...menuePosition(e.clientX, e.clientY, window.innerWidth, window.innerHeight, istAdmin), tag });
    };

    const schliessen = () => {
        setOffen(null);
        auswahl.aufheben();
    };

    const abwesenheitBuchen = async (typ: AbwesenheitTyp, halberTag: boolean) => {
        if (auswahl.arbeitstage.length === 0) {
            toast.info('Im markierten Zeitraum liegt kein Arbeitstag.');
            setOffen(null);
            return;
        }
        await buchen(typ, halberTag, auswahl.arbeitstage, () => {
            schliessen();
            onGebucht();
        });
    };

    return { offen, laeuft, oeffnen, schliessen, abwesenheitBuchen };
}
