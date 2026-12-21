import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { NeueRechnungMenueEintrag, StornierenMenueEintrag } from './StornoMenueEintraege';

// Nur Dummy-Daten: Belegnummern, keine Personen.

const RECHNUNG = {
    id: 14, dokumentNummer: 'RE-2026-014', typ: 'RECHNUNG', datum: '2026-11-30',
    gebucht: true, storniert: false, bearbeitbar: false,
} as AusgangsGeschaeftsDokument;
const STORNIERT = { ...RECHNUNG, storniert: true };

function zeigeNeueRechnung(dok: AusgangsGeschaeftsDokument, laeuft = false) {
    const onAnlegen = vi.fn();
    const onOeffnen = vi.fn();
    render(<NeueRechnungMenueEintrag dok={dok} laeuft={laeuft} onAnlegen={onAnlegen} onOeffnen={onOeffnen} />);
    return { onAnlegen, onOeffnen };
}

describe('NeueRechnungMenueEintrag', () => {
    it('bietet an einer stornierten Rechnung „Neue Rechnung daraus erstellen“ an', async () => {
        const { onAnlegen } = zeigeNeueRechnung(STORNIERT);

        await userEvent.click(screen.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }));

        expect(onAnlegen).toHaveBeenCalledWith(STORNIERT);
    });

    it('fehlt an nicht stornierten Rechnungen, Gutschriften und Stornobelegen', () => {
        for (const dok of [
            RECHNUNG,
            { ...STORNIERT, typ: 'GUTSCHRIFT' as const },
            { ...STORNIERT, typ: 'STORNO' as const },
        ]) {
            const { unmount } = render(<NeueRechnungMenueEintrag dok={dok} laeuft={false} onAnlegen={vi.fn()} onOeffnen={vi.fn()} />);
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
            unmount();
        }
    });

    it('öffnet den vorhandenen Ersatz statt einen zweiten anzulegen', async () => {
        const { onAnlegen, onOeffnen } = zeigeNeueRechnung({ ...STORNIERT, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' });

        expect(screen.queryByRole('button', { name: 'Neue Rechnung daraus erstellen' })).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Ersatz öffnen (RE-2026-020)' }));

        expect(onOeffnen).toHaveBeenCalledWith(20);
        expect(onAnlegen).not.toHaveBeenCalled();
    });

    it('steht auch an der Stornorechnung einer Rechnung und schickt deren ID', async () => {
        const storno = { ...RECHNUNG, id: 15, dokumentNummer: 'ST-2026-001', typ: 'STORNO' as const, vorgaengerId: 14 };
        const onAnlegen = vi.fn();
        const { rerender } = render(<NeueRechnungMenueEintrag dok={storno} vorgaengerTyp="RECHNUNG" laeuft={false} onAnlegen={onAnlegen} onOeffnen={vi.fn()} />);

        await userEvent.click(screen.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }));
        expect(onAnlegen).toHaveBeenCalledWith(storno);

        rerender(<NeueRechnungMenueEintrag dok={{ ...storno, ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' }} vorgaengerTyp="RECHNUNG" laeuft={false} onAnlegen={onAnlegen} onOeffnen={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Ersatz öffnen (RE-2026-020)' })).toBeInTheDocument();

        rerender(<NeueRechnungMenueEintrag dok={storno} vorgaengerTyp="GUTSCHRIFT" laeuft={false} onAnlegen={onAnlegen} onOeffnen={vi.fn()} />);
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it('ist gesperrt und zeigt den Ladezustand, solange die neue Rechnung angelegt wird', () => {
        zeigeNeueRechnung(STORNIERT, true);

        const knopf = screen.getByRole('button', { name: /neue Rechnung wird erstellt/ });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('aria-busy', 'true');
    });
});

describe('StornierenMenueEintrag', () => {
    it('ruft das Stornieren für gebuchte Rechnungen auf', async () => {
        const onStornieren = vi.fn();
        render(<StornierenMenueEintrag dok={RECHNUNG} onStornieren={onStornieren} />);

        await userEvent.click(screen.getByRole('button', { name: 'Stornieren' }));

        expect(onStornieren).toHaveBeenCalledWith(RECHNUNG);
    });

    it('fehlt an Entwürfen und schon stornierten Belegen', () => {
        const { rerender } = render(<StornierenMenueEintrag dok={{ ...RECHNUNG, gebucht: false }} onStornieren={vi.fn()} />);
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        rerender(<StornierenMenueEintrag dok={STORNIERT} onStornieren={vi.fn()} />);
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
});
