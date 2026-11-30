import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { StundensatzZusammenfassung } from './StundensatzZusammenfassung';
import { testErgebnis } from './stundensatzTestdaten';

describe('StundensatzZusammenfassung', () => {
    it('weist auf zu niedrige Sätze hin und springt zum Ergebnis', async () => {
        const onSaetzeAnsehen = vi.fn();
        render(<StundensatzZusammenfassung ergebnis={testErgebnis({ anzahlZuNiedrig: 3 })} rechnet={false} onSaetzeAnsehen={onSaetzeAnsehen} />);
        expect(screen.getByText('3 Sätze zu niedrig')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Sätze ansehen' }));
        expect(onSaetzeAnsehen).toHaveBeenCalledTimes(1);
    });

    it('nennt einen einzelnen Satz in Einzahl', () => {
        render(<StundensatzZusammenfassung ergebnis={testErgebnis({ anzahlZuNiedrig: 1 })} rechnet={false} onSaetzeAnsehen={vi.fn()} />);
        expect(screen.getByText('1 Satz zu niedrig')).toBeVisible();
    });

    it('zeigt keinen Hinweis, wenn alles passt oder man schon beim Ergebnis ist', () => {
        const { rerender } = render(<StundensatzZusammenfassung ergebnis={testErgebnis({ anzahlZuNiedrig: 0 })} rechnet={false} onSaetzeAnsehen={vi.fn()} />);
        expect(screen.queryByText(/zu niedrig/)).toBeNull();
        rerender(<StundensatzZusammenfassung ergebnis={testErgebnis({ anzahlZuNiedrig: 2 })} rechnet={false} />);
        expect(screen.queryByText(/zu niedrig/)).toBeNull();
    });
});
