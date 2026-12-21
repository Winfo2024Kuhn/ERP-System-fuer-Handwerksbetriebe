import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { DokumentAktionsMenue, type DokumentAktionsMenueProps } from './DokumentAktionsMenue';

// Nur Dummy-Daten: Belegnummern, keine Personen.

const RECHNUNG = {
    id: 14, dokumentNummer: 'RE-2026-014', typ: 'RECHNUNG', datum: '2026-11-30',
    gebucht: true, storniert: false, bearbeitbar: false,
} as AusgangsGeschaeftsDokument;

function zeige(teil: Partial<DokumentAktionsMenueProps> = {}) {
    const props: DokumentAktionsMenueProps = {
        dok: RECHNUNG,
        onSchliessen: vi.fn(),
        onOeffnen: vi.fn(),
        onGutschrift: vi.fn(),
        neueRechnung: { laeuft: false, onAnlegen: vi.fn(async () => {}), onOeffnen: vi.fn() },
        onVerlauf: vi.fn(),
        loeschbar: false,
        onLoeschen: vi.fn(),
        ...teil,
    };
    render(<DokumentAktionsMenue {...props} />);
    return props;
}

const knopfNamen = () => screen.getAllByRole('button').map(b => b.textContent);

describe('DokumentAktionsMenue', () => {
    it('zeigt an einer gebuchten Rechnung Öffnen, Gutschrift, Stornieren und Verlauf in fester Reihenfolge', () => {
        zeige({ onStornieren: vi.fn() });

        expect(knopfNamen()).toEqual(['Öffnen (neuer Tab)', 'Gutschrift erstellen', 'Stornieren', 'Verlauf anzeigen']);
    });

    it('lässt Stornieren weg, wenn der Ort es nicht anbietet (Anfrage)', () => {
        zeige();

        expect(knopfNamen()).toEqual(['Öffnen (neuer Tab)', 'Gutschrift erstellen', 'Verlauf anzeigen']);
    });

    it('setzt den Abschnitt für Folgedokumente direkt nach „Öffnen“', () => {
        zeige({ folgedokumente: <button type="button">→ Rechnung erstellen</button> });

        expect(knopfNamen().slice(0, 2)).toEqual(['Öffnen (neuer Tab)', '→ Rechnung erstellen']);
    });

    it('schließt das Menü bei jeder Aktion und gibt das Dokument weiter', async () => {
        const entwurf = { ...RECHNUNG, gebucht: false } as AusgangsGeschaeftsDokument;
        const p = zeige({ dok: entwurf, loeschbar: true });

        await userEvent.click(screen.getByRole('button', { name: 'Öffnen (neuer Tab)' }));
        await userEvent.click(screen.getByRole('button', { name: 'Verlauf anzeigen' }));
        await userEvent.click(screen.getByRole('button', { name: 'Löschen' }));

        expect(p.onOeffnen).toHaveBeenCalledTimes(1);
        expect(p.onVerlauf).toHaveBeenCalledWith(entwurf);
        expect(p.onLoeschen).toHaveBeenCalledWith(entwurf);
        expect(p.onSchliessen).toHaveBeenCalledTimes(3);
    });

    it('ruft Gutschrift und Stornieren mit der Rechnung auf', async () => {
        const onStornieren = vi.fn();
        const p = zeige({ onStornieren });

        await userEvent.click(screen.getByRole('button', { name: 'Gutschrift erstellen' }));
        await userEvent.click(screen.getByRole('button', { name: 'Stornieren' }));

        expect(p.onGutschrift).toHaveBeenCalledWith(RECHNUNG);
        expect(onStornieren).toHaveBeenCalledWith(RECHNUNG);
        expect(p.onSchliessen).toHaveBeenCalledTimes(2);
    });

    it('bietet an einer stornierten Rechnung die neue Rechnung an und schließt erst nach dem Anlegen', async () => {
        const storniert = { ...RECHNUNG, storniert: true };
        let fertig: () => void = () => {};
        const onAnlegen = vi.fn(() => new Promise<void>(r => { fertig = r; }));
        const p = zeige({ dok: storniert, neueRechnung: { laeuft: false, onAnlegen, onOeffnen: vi.fn() } });

        expect(screen.queryByRole('button', { name: 'Gutschrift erstellen' })).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }));
        expect(onAnlegen).toHaveBeenCalledWith(storniert);
        expect(p.onSchliessen).not.toHaveBeenCalled();

        fertig();
        await vi.waitFor(() => expect(p.onSchliessen).toHaveBeenCalledTimes(1));
    });

    it('fängt Klicks ab, damit die Karte darunter ihr Menü nicht umschaltet', async () => {
        const karte = vi.fn();
        render(
            <div onClick={karte}>
                <DokumentAktionsMenue
                    dok={RECHNUNG} onSchliessen={vi.fn()} onOeffnen={vi.fn()} onGutschrift={vi.fn()}
                    neueRechnung={{ laeuft: false, onAnlegen: vi.fn(), onOeffnen: vi.fn() }}
                    onVerlauf={vi.fn()} loeschbar={false} onLoeschen={vi.fn()}
                />
            </div>,
        );

        await userEvent.click(screen.getByRole('button', { name: 'Verlauf anzeigen' }));

        expect(karte).not.toHaveBeenCalled();
    });
});
