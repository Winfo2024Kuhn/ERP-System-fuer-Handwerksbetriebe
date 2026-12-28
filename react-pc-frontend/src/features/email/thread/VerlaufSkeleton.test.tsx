import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { VerlaufSkeleton } from './VerlaufSkeleton';

describe('VerlaufSkeleton', () => {
    it('sagt Vorleseprogrammen, dass die E-Mail lädt, und versteckt alles Dekorative', () => {
        render(<VerlaufSkeleton />);
        const platzhalter = screen.getByTestId('verlauf-laedt');
        expect(platzhalter).toHaveAttribute('aria-busy', 'true');
        // Neben dem beschäftigten Bereich: Was in aria-busy steht, halten Vorleseprogramme zurück.
        const meldung = screen.getByRole('status');
        expect(meldung).toHaveTextContent(/^E-Mail wird geladen$/);
        expect(meldung.closest('[aria-busy]')).toBeNull();
        const pulsierend = platzhalter.querySelectorAll('.motion-safe\\:animate-pulse');
        expect(pulsierend.length).toBeGreaterThan(0);
        pulsierend.forEach(teil => expect(teil.closest('[aria-hidden="true"]')).not.toBeNull());
    });
});
