import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useUebersicht } from './useUebersicht';

const HEUTE = new Date(2026, 9, 5);
const liste = (...ids: string[]) => ({
    offeneAnfragen: [], abgeschlossen: [],
    laufendeBestellungen: ids.map(id => ({ id, lieferantName: `Lieferant ${id}`, dokumente: [{ id: Number(id), typ: 'LIEFERSCHEIN', dokumentDatum: '2026-10-01' }], verbindungen: [] })),
    gesamt: { offeneAnfragen: 0, offeneAnfragenAktuell: 0, laufendeBestellungen: ids.length, laufendeBestellungenAktuell: ids.length, abgeschlossen: 0 },
});

describe('useUebersicht', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zwei überlappende Ablege-Vorgänge: keine abgelegte Karte taucht wieder auf', async () => {
        let antwort = liste('1', '2', '3');
        vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, json: async () => antwort }) as Response));
        const { result } = renderHook(() => useUebersicht('', HEUTE, vi.fn()));
        const ids = () => result.current.daten?.laufendeBestellungen.map(k => k.id);
        await waitFor(() => expect(ids()).toEqual(['1', '2', '3']));

        // Beide Klicks fallen auf denselben Ladestand; ihre Funktionen stammen von damals
        const beimKlick = result.current;
        act(() => { beimKlick.verstecke(['1']); beimKlick.verstecke(['2']); });
        expect(ids()).toEqual(['3']);

        // Nr. 1 ist fertig; die frische Liste kennt Nr. 2 noch
        antwort = liste('2', '3');
        await act(async () => { beimKlick.bestaetige(['1']); beimKlick.neuLaden(); });
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(ids()).toEqual(['3']);

        // Nr. 2 ist fertig, die nächste Liste ist noch unterwegs
        act(() => beimKlick.bestaetige(['2']));
        expect(ids()).toEqual(['3']);
        expect(result.current.daten?.gesamt?.laufendeBestellungen).toBe(1);

        // Kommt eine Karte später von selbst zurück, bleibt sie nicht versteckt
        antwort = liste('1', '3');
        await act(async () => { result.current.neuLaden(); });
        await waitFor(() => expect(ids()).toEqual(['1', '3']));
    });
});
