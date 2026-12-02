import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { BetragAbschnitt } from './BetragAbschnitt';
import type { DokumentFormular } from './dokumentFormular';
import { testFormular } from './testFormular';

function Rahmen({ start }: { start: DokumentFormular }) {
    const [formular, setFormular] = useState(start);
    return <BetragAbschnitt formular={formular} setFormular={setFormular} gesperrt={false} fehler={{}} />;
}

describe('BetragAbschnitt', () => {
    it('zeigt bei festem Satz ein Betragsfeld und rechnet Netto und MwSt aus', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular()} />);

        expect(screen.getByRole('radio', { name: '19 %' })).toBeChecked();
        await user.type(screen.getByRole('textbox', { name: 'Betrag brutto' }), '35,90');

        expect(screen.getByText('= 30,17 € netto · 5,73 € MwSt')).toBeInTheDocument();
        expect(screen.queryByRole('textbox', { name: 'Netto' })).not.toBeInTheDocument();
    });

    it('rechnet beim Umschalten auf Netto-Eingabe den Betrag um', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular({ betragNetto: 100, betragBrutto: 119 })} />);

        await user.click(screen.getByRole('radio', { name: 'Netto' }));

        expect(screen.getByRole('textbox', { name: 'Betrag netto' })).toHaveValue('100');
        expect(screen.getByText('= 119,00 € brutto · 19,00 € MwSt')).toBeInTheDocument();
    });

    it('zeigt bei „Gemischt“ Netto und Brutto und rechnet nur die MwSt', () => {
        render(<Rahmen start={testFormular({ betragNetto: 29.51, betragBrutto: 35.9 })} />);

        expect(screen.getByRole('radio', { name: 'Gemischt' })).toBeChecked();
        expect(screen.getByRole('textbox', { name: 'Netto' })).toHaveValue('29,51');
        expect(screen.getByRole('textbox', { name: 'Brutto' })).toHaveValue('35,9');
        expect(screen.getByText('= 6,39 € MwSt')).toBeInTheDocument();
    });

    it('erklärt die Satz-Wahl im Info-Knopf', () => {
        render(<Rahmen start={testFormular()} />);
        expect(screen.getByRole('button', { name: 'Mehr zu: MwSt-Satz' })).toBeInTheDocument();
    });

    it('sperrt alles, solange nicht bearbeitet wird', () => {
        render(<BetragAbschnitt formular={testFormular()} setFormular={() => {}} gesperrt fehler={{}} />);
        expect(screen.getByRole('textbox', { name: 'Betrag brutto' })).toBeDisabled();
        expect(screen.getByRole('radio', { name: '7 %' })).toHaveAttribute('aria-disabled', 'true');
    });
});
