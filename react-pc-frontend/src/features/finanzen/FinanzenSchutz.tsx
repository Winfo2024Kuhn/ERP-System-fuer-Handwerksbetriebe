import type { ReactNode } from 'react';
import { BereichSchutz } from '../../components/layout/BereichSchutz';
import { istFinanzenPfad } from '../../components/layout/navigation';
import { useFinanzenSichtbarkeit } from './useFinanzenSichtbarkeit';

/**
 * Schützt alle Seiten von „Finanzen & Controlling“ (aus dem Menü abgeleitet,
 * {@link istFinanzenPfad}), auch beim direkten Aufruf per Adresse.
 */
export function FinanzenSchutz({ children }: { children: ReactNode }) {
    return (
        <BereichSchutz
            gehoertDazu={istFinanzenPfad}
            darf={useFinanzenSichtbarkeit()}
            titel="Finanzen & Controlling ist für Ihren Zugang ausgeblendet."
            text="Fragen Sie Ihren Administrator, wenn Sie den Bereich brauchen."
        >
            {children}
        </BereichSchutz>
    );
}
