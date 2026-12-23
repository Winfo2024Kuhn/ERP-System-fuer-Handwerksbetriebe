import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { UmsatzVerlaufInfo } from './erfolgsInfos';

describe('UmsatzVerlaufInfo', () => {
    it('erklärt, dass gestellte Rechnungen netto nach Rechnungsdatum zählen, wie in der Rechnungsübersicht', async () => {
        render(<UmsatzVerlaufInfo />);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Wie wird der Umsatz gezählt?' }));
        expect(await screen.findByText(/alle Kundenrechnungen, die gebucht oder verschickt sind\. Jede zählt mit ihrem Nettobetrag im Monat des Rechnungsdatums, auch wenn sie noch nicht bezahlt ist\./)).toBeVisible();
        expect(screen.getByText(/zieht die Stornorechnung den Betrag im Monat des Stornos wieder ab\./)).toBeVisible();
        expect(screen.getByText(/unter „Offene Posten“/)).toBeVisible();
        expect(screen.queryByText(/ – /)).toBeNull();
        expect(screen.getByText(/dieselbe wie in der Rechnungsübersicht \(netto\)/)).toBeVisible();
        expect(screen.getByText(/Als Kleinunternehmer berechnest du keine, dann zählt der volle Rechnungsbetrag\./)).toBeVisible();
    });
});
