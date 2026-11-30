import { useEffect, useRef } from 'react';
import { DecimalInput } from '../../components/ui/decimal-input';
import { Label } from '../../components/ui/label';
import { ProduktiveStundenInfo } from './lohnInfos';

/** id des Feldes; der Link aus dem Stundensatz-Rechner springt hierher. */
export const PRODUKTIVE_STUNDEN_FELD_ID = 'produktiveStundenProWoche';

interface ProduktiveStundenFeldProps {
    /** Feldtext („30“, „37,5“, leer = keine Angabe). */
    wert: string;
    onChange: (wert: string) => void;
    /** Beim Öffnen über einen Link: Fokus setzen und hinscrollen. */
    fokus?: boolean;
    /** Nach dem Fokussieren, damit ein späteres Öffnen nicht wieder springt. */
    onFokusGesetzt?: () => void;
}

/** Feld „Produktive Stunden pro Woche“ beim Geschäftsführer, neben dem Wunschlohn. */
export function ProduktiveStundenFeld({ wert, onChange, fokus, onFokusGesetzt }: ProduktiveStundenFeldProps) {
    const ref = useRef<HTMLDivElement>(null);
    const erledigtRef = useRef(onFokusGesetzt);
    useEffect(() => { erledigtRef.current = onFokusGesetzt; }, [onFokusGesetzt]);
    useEffect(() => {
        if (!fokus) return;
        const feld = ref.current?.querySelector('input');
        feld?.scrollIntoView?.({ block: 'center' });
        feld?.focus({ preventScroll: true });
        erledigtRef.current?.();
    }, [fokus]);

    return (
        <div ref={ref} className="space-y-1">
            <div className="flex items-center gap-1">
                <Label htmlFor={PRODUKTIVE_STUNDEN_FELD_ID} className="text-xs">Produktive Stunden pro Woche (Std.)</Label>
                <ProduktiveStundenInfo />
            </div>
            <DecimalInput
                id={PRODUKTIVE_STUNDEN_FELD_ID}
                min={0}
                max={80}
                value={wert}
                onChange={onChange}
                placeholder="30"
            />
            <p className="text-xs text-slate-500">
                Nur Stunden auf Baustelle und in der Werkstatt. Leer lassen: Der Stundensatz-Rechner nimmt 8&nbsp;Std. pro Werktag.
            </p>
        </div>
    );
}
