import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { BezahltAbschnitt } from './BezahltAbschnitt';
import type { DokumentFormular } from './dokumentFormular';
import { testFormular } from './testFormular';
import { heuteIso, formatDatum } from '../../../lib/datum';

function Rahmen({ start, automatisch = false, gespeicherteArt = null }: { start: DokumentFormular; automatisch?: boolean; gespeicherteArt?: string | null }) {
    const [formular, setFormular] = useState(start);
    return <BezahltAbschnitt formular={formular} setFormular={setFormular} gesperrt={false} fehler={{}}
        automatischErkannt={automatisch} gespeicherteZahlungsart={gespeicherteArt} />;
}

describe('BezahltAbschnitt', () => {
    it('belegt beim Haken „Bezahlt am“ mit heute vor und zeigt den gezahlten Betrag', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular({ betragNetto: 30.17, betragBrutto: 35.9 })} />);

        expect(screen.queryByRole('button', { name: 'Bezahlt am' })).not.toBeInTheDocument();
        await user.click(screen.getByRole('checkbox', { name: 'Bereits bezahlt' }));

        expect(screen.getByRole('button', { name: 'Bezahlt am' })).toHaveTextContent(formatDatum(heuteIso()));
        expect(screen.getByText('Gezahlt: 35,90 €')).toBeInTheDocument();
    });

    it('zeigt „Mit Skonto bezahlt“ nur, wenn Skonto eingetragen ist, und zieht ihn ab', async () => {
        const user = userEvent.setup();
        const { unmount } = render(<Rahmen start={testFormular({ betragNetto: 30.17, betragBrutto: 35.9, bezahlt: true })} />);
        expect(screen.queryByRole('checkbox', { name: 'Mit Skonto bezahlt' })).not.toBeInTheDocument();
        unmount();

        render(<Rahmen start={testFormular({ betragNetto: 30.17, betragBrutto: 35.9, bezahlt: true, skontoProzent: 2, skontoTage: 14 })} />);
        await user.click(screen.getByRole('checkbox', { name: 'Mit Skonto bezahlt' }));
        expect(screen.getByText('Gezahlt: 35,18 €')).toBeInTheDocument();
    });

    it('gibt erst über „Betrag weicht ab“ ein eigenes Feld frei', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular({ betragNetto: 30.17, betragBrutto: 35.9, bezahlt: true })} />);

        expect(screen.queryByRole('textbox', { name: 'Gezahlter Betrag' })).not.toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Betrag weicht ab' }));
        await user.type(screen.getByRole('textbox', { name: 'Gezahlter Betrag' }), '30');
        await user.click(screen.getByRole('button', { name: 'Wieder berechnen' }));

        expect(screen.queryByRole('textbox', { name: 'Gezahlter Betrag' })).not.toBeInTheDocument();
        expect(screen.getByText('Gezahlt: 35,90 €')).toBeInTheDocument();
    });

    it('bietet die Zahlungsarten zur Auswahl und behält unbekannten Text', async () => {
        const user = userEvent.setup();
        render(<Rahmen start={testFormular({ bezahlt: true, zahlungsart: 'Lastschrift Hausbank' })} gespeicherteArt="Lastschrift Hausbank" />);

        const auswahl = screen.getByRole('combobox', { name: 'Zahlungsart' });
        expect(auswahl).toHaveTextContent('Lastschrift Hausbank');
        await user.click(auswahl);
        expect(screen.getByRole('option', { name: 'PayPal' })).toBeInTheDocument();
        expect(screen.getByRole('option', { name: 'Lastschrift Hausbank' })).toBeInTheDocument();
    });

    it('nennt die automatisch erkannte Zahlungsart', () => {
        render(<Rahmen start={testFormular({ bezahlt: true, zahlungsart: 'PAYPAL' })} automatisch gespeicherteArt="PAYPAL" />);
        expect(screen.getByText('Beim Eingang als bezahlt markiert (Zahlungsart: PayPal)')).toBeInTheDocument();
    });

    it('sagt bei leerem „Bezahlt am“, dass dann heute gilt', () => {
        render(<Rahmen start={testFormular({ bezahlt: true })} />);
        expect(screen.getByText('Leer lassen = heute')).toBeInTheDocument();
    });
});
