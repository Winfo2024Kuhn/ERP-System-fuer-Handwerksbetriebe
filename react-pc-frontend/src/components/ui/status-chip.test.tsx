import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Plane } from 'lucide-react';
import { StatusChip } from './status-chip';

describe('StatusChip', () => {
    it('trägt die Aussage als Text, das Symbol ist nur Beiwerk', () => {
        render(<StatusChip art="gut" symbol={Plane}>Genehmigt</StatusChip>);
        const chip = screen.getByText('Genehmigt');
        expect(chip.className).toContain('emerald');
        expect(chip.querySelector('svg')).toHaveAttribute('aria-hidden', 'true');
    });
});
