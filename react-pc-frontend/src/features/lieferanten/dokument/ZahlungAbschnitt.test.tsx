import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ZahlungAbschnitt } from './ZahlungAbschnitt';
import type { DokumentFormular } from './dokumentFormular';
import { testFormular } from './testFormular';

function Rahmen({ start }: { start: DokumentFormular }) {
    const [formular, setFormular] = useState(start);
    return <ZahlungAbschnitt formular={formular} setFormular={setFormular} gesperrt={false} fehler={{}} />;
}

describe('ZahlungAbschnitt', () => {
    it('rechnet aus den Tagen das Zahlungsziel', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular()} />);

        await user.type(screen.getByRole('textbox', { name: 'Zahlbar in Tagen' }), '30');

        expect(screen.getByText('bis 02.10.2026')).toBeInTheDocument();
    });

    it('rechnet Skonto in Euro und die Skonto-Frist', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular({ betragNetto: 30.17, betragBrutto: 35.9 })} />);

        await user.type(screen.getByRole('textbox', { name: 'Skonto in Prozent' }), '2');
        await user.type(screen.getByRole('textbox', { name: 'Skonto-Frist in Tagen' }), '14');

        expect(screen.getByText('0,72 € bis 16.09.2026')).toBeInTheDocument();
    });

    it('sagt, dass ohne Rechnungsdatum kein Zahlungsziel berechnet wird', () => {
        render(<Rahmen start={testFormular({}, { dokumentDatum: '', zahlbarTage: '30' })} />);
        expect(screen.getByText('Rechnungsdatum fehlt')).toBeInTheDocument();
    });

    it('zeigt Fehler am Feld', () => {
        render(<ZahlungAbschnitt formular={testFormular()} setFormular={() => {}} gesperrt={false}
            fehler={{ skontoTage: 'Die Skonto-Frist darf nicht länger sein als das Zahlungsziel.' }} />);
        expect(screen.getByRole('alert')).toHaveTextContent('Die Skonto-Frist darf nicht länger sein als das Zahlungsziel.');
    });

    it('zeigt ein gespeichertes Zahlungsziel auch ohne Rechnungsdatum', () => {
        render(<Rahmen start={testFormular({ dokumentDatum: undefined, zahlungsziel: '2026-09-16' })} />);
        expect(screen.getByText('bis 16.09.2026')).toBeInTheDocument();
    });

    it('weist schon beim Öffnen auf halbes Skonto aus Altdaten hin', () => {
        render(<Rahmen start={testFormular({ skontoProzent: 2 })} />);
        expect(screen.getByText('Skonto-Tage fehlen. Bitte ergänzen oder das Skonto leeren.')).toBeInTheDocument();
    });
});
