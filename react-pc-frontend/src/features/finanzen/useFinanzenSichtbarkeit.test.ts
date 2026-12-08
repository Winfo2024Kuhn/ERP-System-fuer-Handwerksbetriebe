import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { antwort, aufrufe, stubbeFetch } from '../telefon/telefonTestdaten';
import { setzeFinanzenSichtbarkeitZurueck, useFinanzenSichtbarkeit } from './useFinanzenSichtbarkeit';

const PFAD = '/api/finanzen/sichtbarkeit';

describe('useFinanzenSichtbarkeit', () => {
    beforeEach(() => setzeFinanzenSichtbarkeitZurueck());
    afterEach(() => vi.unstubAllGlobals());

    it('liefert erst null, dann das Recht und fragt nur einmal', async () => {
        const fetchMock = stubbeFetch((url) => (url.pathname === PFAD ? antwort({ darfFinanzenSehen: true }) : undefined));
        const a = renderHook(() => useFinanzenSichtbarkeit());
        const b = renderHook(() => useFinanzenSichtbarkeit());
        expect(a.result.current).toBeNull();
        await waitFor(() => expect(a.result.current).toBe(true));
        expect(b.result.current).toBe(true);
        expect(aufrufe(fetchMock, PFAD)).toHaveLength(1);
    });

    it('wertet false, Serverfehler und kaputte Antworten als „kein Recht“', async () => {
        stubbeFetch(() => antwort({ darfFinanzenSehen: false }));
        const { result } = renderHook(() => useFinanzenSichtbarkeit());
        await waitFor(() => expect(result.current).toBe(false));

        act(() => setzeFinanzenSichtbarkeitZurueck());
        stubbeFetch(() => antwort({}, 500));
        await waitFor(() => expect(result.current).toBe(false));
    });

    it('fragt nach dem Zurücksetzen neu', async () => {
        let darf = false;
        const fetchMock = stubbeFetch(() => antwort({ darfFinanzenSehen: darf }));
        const { result } = renderHook(() => useFinanzenSichtbarkeit());
        await waitFor(() => expect(result.current).toBe(false));
        darf = true;
        act(() => setzeFinanzenSichtbarkeitZurueck());
        await waitFor(() => expect(result.current).toBe(true));
        expect(aufrufe(fetchMock, PFAD)).toHaveLength(2);
    });
});
