import { useId } from 'react';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import { cn } from '../../../lib/utils';
import { MAX_TEXT } from './signaturDaten';

interface TextFeldProps {
    label: string;
    wert: string;
    onChange: (wert: string) => void;
    platzhalter?: string;
    typ?: 'text' | 'tel' | 'email' | 'url';
    hinweis?: string;
    className?: string;
    /** Ohne Wert wird nicht gespeichert: Stern am Feld und, solange es leer ist, dieser Satz darunter. */
    pflicht?: string;
}

/** Beschriftetes Textfeld der Signatur-Formulare. */
export function TextFeld({ label, wert, onChange, platzhalter, typ = 'text', hinweis, className, pflicht }: TextFeldProps) {
    const id = useId();
    const fehlt = pflicht !== undefined && !wert.trim();
    const satz = fehlt ? pflicht : hinweis;
    return (
        <div className={cn('min-w-0 space-y-1', className)}>
            <Label htmlFor={id}>{label}{pflicht && <span aria-hidden="true" className="text-rose-600"> *</span>}</Label>
            {/* Nicht type="url"/"email": Der Browser würde Kurzformen wie „www.example.com“ anmeckern. */}
            <Input id={id} type={typ === 'tel' ? 'tel' : 'text'} inputMode={typ} value={wert} maxLength={MAX_TEXT} placeholder={platzhalter}
                required={pflicht !== undefined} aria-invalid={fehlt || undefined} aria-describedby={satz ? `${id}-hinweis` : undefined} onChange={(e) => onChange(e.target.value)} />
            {satz && <p id={`${id}-hinweis`} className={cn('text-xs', fehlt ? 'text-red-600' : 'text-slate-600')}>{satz}</p>}
        </div>
    );
}
