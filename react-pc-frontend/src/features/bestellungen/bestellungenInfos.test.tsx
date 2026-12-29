import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AblegenInfo, VergangeneInfo } from './bestellungenInfos';

describe('Erklärungen der Bestellungen-Seite', () => {
    it('„Vergangene“: bezahlt allein reicht nicht', async () => {
        render(<VergangeneInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Vergangene' }));
        expect(await screen.findByText(/Eine bezahlte Rechnung ohne Zuordnung bleibt vorne stehen\./)).toBeInTheDocument();
    });

    it('„Ablegen“: eine neue Rechnung holt die Bestellung von selbst nach vorne', async () => {
        render(<AblegenInfo />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ablegen' }));
        expect(await screen.findByText(/Kommt eine neue Rechnung dazu, steht die Bestellung von selbst wieder vorne\./)).toBeInTheDocument();
    });
});
