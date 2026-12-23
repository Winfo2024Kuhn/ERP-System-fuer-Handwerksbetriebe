import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { LeistungFrage, LeistungHinweis } from './LeistungFrage';
import { LEISTUNG_WAHL_START } from './leistungFrageRegeln';

function Huelle({ rechnungsdatum = '2026-12-23' }: { rechnungsdatum?: string }) {
    const [wahl, setWahl] = useState(LEISTUNG_WAHL_START);
    return <LeistungFrage rechnungsdatum={rechnungsdatum} wert={wahl} onChange={setWahl} />;
}

describe('LeistungFrage', () => {
    it('schlägt das Rechnungsdatum vor und folgt dem Datum im selben Dialog', () => {
        const { rerender } = render(<Huelle />);
        expect(screen.getByRole('radiogroup', { name: 'Wann wurde die Arbeit ausgeführt?' })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Rechnungsdatum nehmen (23.12.2026)' })).toHaveAttribute('aria-checked', 'true');
        rerender(<Huelle rechnungsdatum="2026-12-01" />);
        expect(screen.getByRole('radio', { name: 'Rechnungsdatum nehmen (01.12.2026)' })).toBeInTheDocument();
    });

    it('nennt kein leeres Datum, solange oben noch keins gewählt ist', () => {
        render(<Huelle rechnungsdatum="" />);
        expect(screen.getByRole('radio', { name: 'Rechnungsdatum nehmen' })).toBeInTheDocument();
    });

    it('„Datum eintragen“ öffnet Tag und Zeitraum und sagt, was noch fehlt', async () => {
        const user = userEvent.setup();
        render(<Huelle />);
        expect(screen.queryByRole('radio', { name: 'Ein Tag' })).not.toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: 'Datum eintragen' }));
        expect(screen.getByRole('button', { name: 'Tag der Arbeit' })).toBeInTheDocument();
        expect(screen.getByText('Bitte ein Datum auswählen.')).toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        expect(screen.getByRole('button', { name: 'Beginn der Arbeiten' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Ende der Arbeiten' })).toBeInTheDocument();
    });

    it('erklärt sich über den Info-Button', async () => {
        const user = userEvent.setup();
        render(<Huelle />);
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Leistungsdatum' }));
        expect(screen.getByText(/Eine Stornorechnung übernimmt es\./)).toBeInTheDocument();
    });
});

it('LeistungHinweis nennt den Platzhalter für das PDF', () => {
    render(<LeistungHinweis />);
    expect(screen.getByText('Das Leistungsdatum steht nur in der E-Rechnung. Für das PDF den Platzhalter {{LEISTUNGSDATUM}} in den Textbaustein setzen.')).toBeInTheDocument();
});
