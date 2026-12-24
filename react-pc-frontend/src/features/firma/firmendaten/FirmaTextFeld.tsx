import { useId, type ReactNode } from 'react';
import { Input } from '../../../components/ui/input';
import { Label } from '../../../components/ui/label';
import type { FirmaAendern, FirmenEntwurf } from '../firmaTypen';

type TextFeldName = {
    [K in keyof FirmenEntwurf]-?: FirmenEntwurf[K] extends string ? K : never
}[keyof FirmenEntwurf];

interface Props {
    label: string;
    feld: TextFeldName;
    firma: FirmenEntwurf;
    aendern: FirmaAendern;
    type?: 'email' | 'url';
    placeholder?: string;
    className?: string;
    /** Hinweis unter dem Feld. */
    children?: ReactNode;
}

/** Beschriftetes Textfeld der Firmendaten (leere Werte als ''). */
export function FirmaTextFeld({ label, feld, firma, aendern, type, placeholder, className, children }: Props) {
    const id = useId();
    return (
        <div className={className}>
            <Label htmlFor={id}>{label}</Label>
            <Input
                id={id}
                aria-describedby={children ? `${id}-hinweis` : undefined}
                type={type}
                value={firma[feld] || ''}
                onChange={e => aendern({ [feld]: e.target.value })}
                placeholder={placeholder}
            />
            {children && <p id={`${id}-hinweis`} className="mt-1 text-xs text-slate-600">{children}</p>}
        </div>
    );
}
