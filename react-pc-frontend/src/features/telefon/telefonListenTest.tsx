import { render } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';

/** Rendert eine Telefon-Liste mit Router, Rückfrage und Meldungen (nur für Tests); `rerender` behält die Hülle. */
export function zeigeTelefonListe(element: ReactElement, adresse = '/') {
    const Huelle = ({ children }: { children: ReactNode }) => (
        <MemoryRouter initialEntries={[adresse]}>
            <ConfirmProvider><ToastProvider>{children}</ToastProvider></ConfirmProvider>
        </MemoryRouter>
    );
    return render(element, { wrapper: Huelle });
}

/** Parameter der n-ten Abfrage an `pfad` (Standard: die letzte). */
export function abfrageParameter(mock: { mock: { calls: unknown[][] } }, pfad: string, index = -1): URLSearchParams {
    const passende = mock.mock.calls
        .map(([eingabe]) => new URL(String(eingabe), 'http://localhost'))
        .filter((url) => url.pathname === pfad);
    return passende.at(index)!.searchParams;
}
