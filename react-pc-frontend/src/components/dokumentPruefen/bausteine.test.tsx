import { act, fireEvent, render, screen } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { DateiAuswahl } from './DateiAuswahl';
import { RECHNUNG_DATEI } from './dateiRegel';
import { LeseAnzeige } from './LeseAnzeige';
import { PruefRahmen } from './PruefRahmen';
import { usePruefRahmen } from './usePruefRahmen';
import { Zweispalter } from './Zweispalter';

const pdf = new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' });

describe('DateiAuswahl', () => {
    it('nimmt eine gewählte und eine hineingezogene Datei, falsche nennt sie am Feld', () => {
        const onDatei = vi.fn();
        render(<DateiAuswahl beschriftung="Rechnungsdatei" regel={RECHNUNG_DATEI} erklaerung="Die KI füllt die Angaben aus." onDatei={onDatei} />);
        expect(screen.getByText('PDF, XML, JPG oder PNG, bis 25 MB')).toBeVisible();
        expect(screen.getByRole('button', { name: 'Datei auswählen' })).toBeEnabled();
        fireEvent.change(screen.getByLabelText('Rechnungsdatei'), { target: { files: [new File(['x'], 'brief.docx')] } });
        expect(screen.getByRole('alert')).toHaveTextContent('Diese Datei geht hier nicht.');
        expect(onDatei).not.toHaveBeenCalled();
        fireEvent.drop(document, { dataTransfer: { types: ['Files'], files: [pdf] } });
        expect(onDatei).toHaveBeenCalledWith(pdf);
        expect(screen.queryByRole('alert')).toBeNull();
    });
});

describe('LeseAnzeige', () => {
    it('sagt, was läuft, und lässt das Warten abbrechen', () => {
        const onSelbst = vi.fn();
        const { rerender } = render(<LeseAnzeige text="Analysiere Datei mit KI …" onSelbst={onSelbst} />);
        expect(screen.getByRole('status')).toHaveTextContent('Analysiere Datei mit KI …');
        fireEvent.click(screen.getByRole('button', { name: 'Angaben selbst eintragen' }));
        expect(onSelbst).toHaveBeenCalled();
        rerender(<LeseAnzeige text="Beleg wird hochgeladen …" />);
        expect(screen.queryByRole('button')).toBeNull();
    });
});

it('Zweispalter: schmal lässt sich zwischen Datei und Angaben umschalten', () => {
    render(<Zweispalter name="Rechnung prüfen" ansehen="Datei ansehen" links={<p>Datei</p>} fuss={<p>Fuß</p>}><p>Angaben</p></Zweispalter>);
    const rechts = screen.getByText('Angaben').closest('[data-spalte]')!;
    expect(rechts.className).not.toMatch(/(^| )hidden/);
    fireEvent.click(screen.getByRole('button', { name: 'Datei ansehen' }));
    expect(rechts.className).toMatch(/(^| )hidden/);
    fireEvent.click(screen.getByRole('button', { name: 'Zurück zu den Angaben' }));
    expect(rechts.className).not.toMatch(/(^| )hidden/);
});

describe('PruefRahmen', () => {
    function Fenster({ onClose, gesperrt = false }: { onClose: () => void; gesperrt?: boolean }) {
        const rahmen = usePruefRahmen(onClose);
        return (
            <PruefRahmen titel="Rechnung hochladen" rahmen={rahmen} gesperrt={gesperrt}>
                <button type="button" onClick={() => rahmen.merke(true)}>tippen</button>
                <button type="button" onClick={() => rahmen.merke({ title: 'Rest verwerfen?', message: '2 offen.' })}>Sammel</button>
                <button type="button" onClick={() => rahmen.merke(false)}>gespeichert</button>
            </PruefRahmen>
        );
    }
    const zeige = (onClose: () => void, gesperrt?: boolean) => {
        const router = createMemoryRouter([{ path: '*', element: <ConfirmProvider><Fenster onClose={onClose} gesperrt={gesperrt} /></ConfirmProvider> }]);
        render(<RouterProvider router={router} />);
    };

    it('schließt ohne Eingaben sofort, mit Eingaben erst nach der Rückfrage', async () => {
        const onClose = vi.fn();
        zeige(onClose);
        expect(screen.getByRole('dialog', { name: 'Rechnung hochladen' })).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'tippen' }));
        fireEvent.keyDown(document, { key: 'Escape' });
        const weiter = await screen.findByRole('button', { name: 'Weiter bearbeiten' });
        await act(async () => { fireEvent.click(weiter); });
        expect(onClose).not.toHaveBeenCalled();
        fireEvent.click(screen.getByRole('button', { name: 'Sammel' }));
        await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Fenster schließen' })); });
        expect(await screen.findByText('2 offen.')).toBeVisible();
        await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Verwerfen' })); });
        expect(onClose).toHaveBeenCalledTimes(1);
    });

    it('bleibt beim Speichern zu', () => {
        const onClose = vi.fn();
        zeige(onClose, true);
        fireEvent.keyDown(document, { key: 'Escape' });
        fireEvent.click(screen.getByRole('button', { name: 'Fenster schließen' }));
        expect(onClose).not.toHaveBeenCalled();
    });
});
