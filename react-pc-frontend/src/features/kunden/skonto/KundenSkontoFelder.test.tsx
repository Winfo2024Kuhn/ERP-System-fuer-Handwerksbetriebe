import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useOptionalAuth } from '../../../auth/AuthContext';
import { ToastProvider } from '../../../components/ui/toast';
import type { KundenSkonto, SkontoVorgabe } from '../../../lib/skonto';
import { KundenSkontoFelder } from './KundenSkontoFelder';
import { useKundenSkonto } from './useKundenSkonto';

vi.mock('../../../auth/AuthContext', async (original) => ({
    ...await original<typeof import('../../../auth/AuthContext')>(),
    useOptionalAuth: vi.fn(() => null),
}));

let anfrage: ReturnType<ReturnType<typeof useKundenSkonto>['baueFelder']>;

function Probe({ kunde }: { kunde: KundenSkonto }) {
    const skonto = useKundenSkonto(kunde);
    return <><KundenSkontoFelder skonto={skonto} /><button onClick={() => { anfrage = skonto.baueFelder(); }}>Prüfen</button></>;
}

function zeige(vorgabe: SkontoVorgabe | null, kunde: KundenSkonto = {}) {
    vi.stubGlobal('fetch', vi.fn(async () => (vorgabe ? Response.json(vorgabe) : Response.json({ message: 'Gerade nicht erreichbar.' }, { status: 500 }))));
    return render(<ToastProvider><MemoryRouter><Probe kunde={kunde} /></MemoryRouter></ToastProvider>);
}

const pruefe = () => { fireEvent.click(screen.getByRole('button', { name: 'Prüfen' })); return anfrage; };
const waehle = (name: RegExp) => {
    fireEvent.click(screen.getByRole('combobox', { name: 'Skonto' }));
    fireEvent.click(screen.getByRole('option', { name }));
};

afterEach(() => { vi.unstubAllGlobals(); vi.mocked(useOptionalAuth).mockReturnValue(null); });

describe('KundenSkontoFelder', () => {
    it('zeigt bei „Je Kunde“, was die Einstellungen vorgeben', async () => {
        zeige({ modus: 'JE_KUNDE', prozent: 2, tage: 10 });
        expect(await screen.findByRole('combobox', { name: 'Skonto' })).toHaveTextContent(/Wie in den Einstellungen \(2\s% in 10\sTagen\)/);
        expect(pruefe()).toEqual({ felder: { skontoRegel: 'STANDARD', skontoProzent: null, skontoTage: null } });
    });

    it('nimmt eigene Werte und meldet fehlende', async () => {
        zeige({ modus: 'JE_KUNDE', prozent: null, tage: null });
        expect(await screen.findByRole('combobox', { name: 'Skonto' })).toHaveTextContent('Wie in den Einstellungen (kein Skonto)');
        waehle(/Eigenes Skonto/);
        expect(pruefe()).toEqual({ fehler: 'Trag beim Skonto Prozent und Tage ein.' });
        expect(screen.getByText('Trag ganze Tage von 1 bis 365 ein.')).toBeInTheDocument();
        fireEvent.change(screen.getByLabelText('Skonto in Prozent'), { target: { value: '3' } });
        fireEvent.change(screen.getByLabelText('Tage für Skonto'), { target: { value: '7' } });
        expect(pruefe()).toEqual({ felder: { skontoRegel: 'EIGENES', skontoProzent: 3, skontoTage: 7 } });
        waehle(/^Kein Skonto$/);
        expect(screen.queryByLabelText('Skonto in Prozent')).not.toBeInTheDocument();
        expect(pruefe()).toEqual({ felder: { skontoRegel: 'KEIN', skontoProzent: null, skontoTage: null } });
    });

    it.each([['100', '10'], ['35', '10'], ['2', '366']])('nimmt von %s %% und %s Tagen keinen Teil der Eingabe', async (prozent, tage) => {
        zeige({ modus: 'JE_KUNDE', prozent: null, tage: null });
        await screen.findByRole('combobox', { name: 'Skonto' });
        waehle(/Eigenes Skonto/);
        await userEvent.type(screen.getByLabelText('Skonto in Prozent'), prozent);
        await userEvent.type(screen.getByLabelText('Tage für Skonto'), tage);
        expect(pruefe()).toEqual({ fehler: 'Trag beim Skonto Prozent und Tage ein.' });
    });

    it('ist bei „Für alle gleich“ gesperrt und schickt nichts mit', async () => {
        zeige({ modus: 'FUER_ALLE', prozent: 2, tage: 10 }, { skontoRegel: 'EIGENES', skontoProzent: 5, skontoTage: 5 });
        expect(await screen.findByText(/2\s% in 10\sTagen/)).toBeInTheDocument();
        expect(screen.getByText('Für alle Kunden gleich festgelegt. Ändern kann das nur ein Admin in den Einstellungen.')).toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
        expect(pruefe()).toEqual({ felder: {} });
    });

    it('zeigt Admins den Weg zur Einstellung', async () => {
        vi.mocked(useOptionalAuth).mockReturnValue({ isAdmin: true } as ReturnType<typeof useOptionalAuth>);
        zeige({ modus: 'FUER_ALLE', prozent: 2, tage: 10 });
        expect(await screen.findByRole('link', { name: /Skonto in den Einstellungen/ })).toHaveAttribute('href', '/einstellungen#nummern/skonto');
    });

    it('zeigt ausgeschaltet nichts und schickt nichts mit', async () => {
        zeige({ modus: 'AUS', prozent: null, tage: null });
        await vi.waitFor(() => expect(fetch).toHaveBeenCalled());
        await Promise.resolve();
        expect(screen.queryByText('Skonto')).not.toBeInTheDocument();
        expect(pruefe()).toEqual({ felder: {} });
    });

    it('meldet einen Ladefehler und lässt das gespeicherte Skonto in Ruhe', async () => {
        zeige(null, { skontoRegel: 'KEIN' });
        expect(await screen.findByText('Gerade nicht erreichbar.')).toBeInTheDocument();
        expect(pruefe()).toEqual({ felder: {} });
    });
});
