import type { ReactNode } from 'react';

/** Links das Formular, rechts die Vorschau, die beim Scrollen sichtbar bleibt. Schmal steht die Vorschau oben. */
export function FormularMitVorschau({ vorschau, children }: { vorschau: ReactNode; children: ReactNode }) {
    return (
        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
            <div className="min-w-0 lg:order-1">{children}</div>
            <div className="order-first min-w-0 lg:sticky lg:top-0 lg:order-2">{vorschau}</div>
        </div>
    );
}
