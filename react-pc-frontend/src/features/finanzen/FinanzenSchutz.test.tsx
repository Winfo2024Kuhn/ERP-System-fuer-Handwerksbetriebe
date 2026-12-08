import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { antwort, stubbeFetch } from '../telefon/telefonTestdaten';
import { FinanzenSchutz } from './FinanzenSchutz';
import { setzeFinanzenSichtbarkeitZurueck } from './useFinanzenSichtbarkeit';
import { FINANZEN_PFADE } from '../../components/layout/navigation';

function stubbe(darf: boolean | 'haengt') {
    stubbeFetch((url) => {
        if (url.pathname !== '/api/finanzen/sichtbarkeit') return undefined;
        return darf === 'haengt' ? new Promise<Response>(() => undefined) as unknown as Response : antwort({ darfFinanzenSehen: darf });
    });
}

function zeige(pfad: string) {
    return render(
        <MemoryRouter initialEntries={[pfad]}>
            <FinanzenSchutz><p>Seiteninhalt</p></FinanzenSchutz>
        </MemoryRouter>,
    );
}

describe('FinanzenSchutz', () => {
    beforeEach(() => setzeFinanzenSichtbarkeitZurueck());
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt mit Recht die Seite', async () => {
        stubbe(true);
        zeige('/analyse');
        expect(await screen.findByText('Seiteninhalt')).toBeInTheDocument();
    });

    it('sperrt ohne Recht jede Seite des Bereichs, auch Unterseiten', async () => {
        stubbe(false);
        for (const pfad of [...FINANZEN_PFADE, '/kostenstellen/3']) {
            const { unmount } = zeige(pfad);
            expect(await screen.findByText('Finanzen & Controlling ist für Ihren Zugang ausgeblendet.')).toBeInTheDocument();
            expect(screen.getByText('Fragen Sie Ihren Administrator, wenn Sie den Bereich brauchen.')).toBeInTheDocument();
            expect(screen.queryByText('Seiteninhalt')).toBeNull();
            unmount();
        }
    });

    it('zeigt beim Prüfen weder Seite noch Hinweis', async () => {
        stubbe('haengt');
        zeige('/offeneposten');
        expect(await screen.findByRole('status')).toHaveTextContent('Zugang wird geprüft');
        expect(screen.queryByText('Seiteninhalt')).toBeNull();
    });

    it('lässt andere Seiten ohne Recht durch', async () => {
        stubbe(false);
        zeige('/stundensatz-rechner');
        expect(screen.getByText('Seiteninhalt')).toBeInTheDocument();
        await waitFor(() => expect(screen.queryByRole('status')).toBeNull());
    });
});
