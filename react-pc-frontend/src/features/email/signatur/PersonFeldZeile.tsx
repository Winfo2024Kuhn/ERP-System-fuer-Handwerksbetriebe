import { useId, useRef } from 'react';
import { RotateCcw } from 'lucide-react';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import { cn } from '../../../lib/utils';
import { anzeigeWert, herkunft, mitWert, type EigenePerson, type PersonFeld, type PersonSignatur } from './personSignatur';
import { MAX_TEXT } from './signaturDaten';

interface PersonFeldZeileProps {
    feld: PersonFeld;
    label: string;
    person: PersonSignatur;
    eigene: EigenePerson;
    onChange: (eigene: EigenePerson) => void;
    platzhalter?: string;
    typ?: 'text' | 'tel' | 'email';
}

/** Eine persönliche Angabe. Darunter steht, woher der Wert kommt; Eigenes lässt sich mit einem Klick zurücksetzen. */
export function PersonFeldZeile({ feld, label, person, eigene, onChange, platzhalter, typ = 'text' }: PersonFeldZeileProps) {
    const id = useId();
    const ref = useRef<HTMLInputElement>(null);
    const { vorgabe, mitarbeiterZugewiesen } = person;
    const quelle = herkunft(eigene, vorgabe, feld, mitarbeiterZugewiesen);
    const zuruecksetzen = () => {
        onChange(mitWert(eigene, vorgabe, feld, null));
        // Der Knopf verschwindet, der Fokus soll nicht verloren gehen.
        ref.current?.focus();
    };
    return (
        <div className="min-w-0 space-y-1">
            <Label htmlFor={id}>{label}</Label>
            <Input ref={ref} id={id} type={typ === 'tel' ? 'tel' : 'text'} inputMode={typ} maxLength={MAX_TEXT} placeholder={platzhalter} value={anzeigeWert(eigene, vorgabe, feld)}
                aria-describedby={quelle ? `${id}-quelle` : undefined} onChange={(e) => onChange(mitWert(eigene, vorgabe, feld, e.target.value))} />
            {quelle && (
                <div className="flex min-h-6 flex-wrap items-center gap-x-2 text-xs">
                    <span id={`${id}-quelle`} className={cn(quelle.art === 'eigen' ? 'font-medium text-slate-900' : 'text-slate-600')}>{quelle.text}</span>
                    {quelle.art === 'eigen' && (
                        <button type="button" onClick={zuruecksetzen} aria-label={`${label}: automatischen Wert nehmen`} title={`Wieder „${vorgabe[feld]}“ verwenden`}
                            className="inline-flex items-center gap-1 rounded font-medium text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                            <RotateCcw aria-hidden="true" className="h-3.5 w-3.5" /> Automatischen Wert nehmen
                        </button>
                    )}
                </div>
            )}
        </div>
    );
}
