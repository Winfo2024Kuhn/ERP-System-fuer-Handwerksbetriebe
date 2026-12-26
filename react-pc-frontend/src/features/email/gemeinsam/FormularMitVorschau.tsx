import type { ReactNode } from 'react';
import { cn } from '../../../lib/utils';

interface FormularMitVorschauProps {
    vorschau: ReactNode;
    children: ReactNode;
    /** Auf schmalen Breiten erst das Formular, dann die Vorschau. Standard: Vorschau oben. */
    vorschauUnten?: boolean;
}

/** Links das Formular, rechts die Vorschau, die beim Scrollen sichtbar bleibt. */
export function FormularMitVorschau({ vorschau, children, vorschauUnten = false }: FormularMitVorschauProps) {
    return (
        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
            <div className="min-w-0 lg:order-1">{children}</div>
            <div className={cn('min-w-0 lg:sticky lg:top-0 lg:order-2', !vorschauUnten && 'order-first')}>{vorschau}</div>
        </div>
    );
}
