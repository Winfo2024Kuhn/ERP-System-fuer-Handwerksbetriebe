import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import type { OffenerPosten } from '../../../types';
import { useKundenzahlung } from './useKundenzahlung';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const rechnung: OffenerPosten = { id: 7, rechnungsnummer: 'RE-2027-001', rechnungsbetrag: 1190, bezahlt: false, mahnung: false };
const zahlung = { bezahltAm: '2027-01-11', gezahltBrutto: 1166.2, restErlassen: false };

const starte = (antwort: Response) => {
    const fetchMock = vi.fn().mockResolvedValue(antwort);
    vi.stubGlobal('fetch', fetchMock);
    const neuLaden = vi.fn().mockResolvedValue(undefined);
    return { fetchMock, neuLaden, ...renderHook(() => useKundenzahlung(neuLaden), { wrapper }) };
};

afterEach(() => vi.unstubAllGlobals());

it('speichert die Zahlung per PUT, meldet sie und lädt neu', async () => {
    const { result, fetchMock, neuLaden } = starte(Response.json({ ...rechnung, bezahlt: true }));
    act(() => result.current.oeffnen(rechnung));
    let ok = false;
    await act(async () => { ok = await result.current.speichern(zahlung); });
    expect(ok).toBe(true);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/projekte/dokumente/7/bezahlt');
    expect(init.method).toBe('PUT');
    expect(JSON.parse(init.body)).toEqual({ bezahlt: true, ...zahlung });
    expect(neuLaden).toHaveBeenCalled();
    expect(screen.getByText(/Rechnung RE-2027-001 als bezahlt markiert \(1\.166,20\s€\)\./)).toBeVisible();
});

it('zeigt die Meldung des Servers, dann bleibt der Dialog offen', async () => {
    const { result, neuLaden } = starte(Response.json({ message: 'Es fehlen noch 23,80 €.' }, { status: 400 }));
    act(() => result.current.oeffnen(rechnung));
    let ok = true;
    await act(async () => { ok = await result.current.speichern(zahlung); });
    expect(ok).toBe(false);
    expect(result.current.offen).toBe(rechnung);
    expect(neuLaden).not.toHaveBeenCalled();
    expect(screen.getByText('Es fehlen noch 23,80 €.')).toBeVisible();
});

it('meldet beim Bearbeiten „gespeichert“', async () => {
    const { result } = starte(Response.json(rechnung));
    act(() => result.current.oeffnen({ ...rechnung, bezahlt: true }));
    await act(async () => { await result.current.speichern(zahlung); });
    expect(screen.getByText(/Zahlung für RE-2027-001 gespeichert \(1\.166,20\s€\)\./)).toBeVisible();
});
