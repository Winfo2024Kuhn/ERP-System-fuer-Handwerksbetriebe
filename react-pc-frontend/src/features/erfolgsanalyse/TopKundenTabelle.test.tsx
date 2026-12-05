import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { TopKundenTabelle } from './TopKundenTabelle';
import type { TopKundeDto } from './erfolgsanalyseTypen';

const kunden: TopKundeDto[] = [
    { kundenId: 1, kundenName: 'Max Mustermann', umsatzBrutto: 11_900, umsatzNetto: 10_000, projektAnzahl: 2, ergebnisNachkalkulation: -500 },
    { kundenId: null, kundenName: 'Erika Musterfrau', umsatzBrutto: 5_950, umsatzNetto: 5_000, projektAnzahl: 1, ergebnisNachkalkulation: 1_200 },
];

const namenInReihenfolge = () => within(screen.getByRole('table')).getAllByRole('row').slice(1)
    .map(z => within(z).getAllByRole('cell')[1].textContent);

describe('TopKundenTabelle', () => {
    it('nennt die Spalte „Ergebnis laut Nachkalkulation“ statt „Gewinn“', () => {
        render(<TopKundenTabelle kunden={kunden} zeitraum="2026" />);

        expect(screen.getByRole('columnheader', { name: /Ergebnis laut Nachkalkulation/ })).toBeVisible();
        expect(screen.queryByRole('columnheader', { name: /^Gewinn/ })).toBeNull();
        expect(screen.getByRole('row', { name: /Max Mustermann/ })).toHaveTextContent('-500,00 €');
        expect(screen.getByRole('button', { name: 'Mehr zu: Ergebnis laut Nachkalkulation' })).toBeVisible();
    });

    it('sortiert per Knopf nach dem Ergebnis laut Nachkalkulation', async () => {
        render(<TopKundenTabelle kunden={kunden} zeitraum="2026" />);
        expect(namenInReihenfolge()).toEqual(['Max Mustermann', 'Erika Musterfrau']);

        await userEvent.click(screen.getByRole('button', { name: /Nach Ergebnis laut Nachkalkulation sortieren/ }));

        expect(namenInReihenfolge()).toEqual(['Erika Musterfrau', 'Max Mustermann']);
        expect(screen.getByRole('columnheader', { name: /Ergebnis laut Nachkalkulation/ })).toHaveAttribute('aria-sort', 'descending');
    });

    it('zeigt ohne Kunden nichts', () => {
        const { container } = render(<TopKundenTabelle kunden={[]} zeitraum="2026" />);
        expect(container).toBeEmptyDOMElement();
    });
});
