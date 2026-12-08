import type { ReactNode } from 'react';
import { BereichSchutz } from '../../components/layout/BereichSchutz';
import { istZeiterfassungPfad } from '../../components/layout/navigation';
import { useZeiterfassungSichtbarkeit } from './useZeiterfassungSichtbarkeit';

/**
 * Schützt alle Seiten des Menü-Bereichs „Zeiterfassung“ – auch den direkten
 * Aufruf per Adresse oder gespeichertem Link. Welche Seiten dazugehören, kommt
 * aus dem Menü selbst ({@link istZeiterfassungPfad}).
 */
export function ZeiterfassungSchutz({ children }: { children: ReactNode }) {
    return (
        <BereichSchutz
            gehoertDazu={istZeiterfassungPfad}
            darf={useZeiterfassungSichtbarkeit()}
            titel="Die Zeiterfassung ist für Ihren Zugang ausgeblendet."
            text="Fragen Sie im Büro nach, wenn Sie sie brauchen."
        >
            {children}
        </BereichSchutz>
    );
}
