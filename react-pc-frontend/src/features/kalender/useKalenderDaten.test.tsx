import { renderHook, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useKalenderDaten } from './useKalenderDaten';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../components/ui/toast', () => ({ useToast: () => toast }));

/** Dummy-Daten (DSGVO): nur Mustermann-Namen. */
const GEBURTSTAG = { datum: '2026-12-17', art: 'KUNDE', name: 'Max Mustermann', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null };

const antwort = (daten: unknown, ok = true) => ({ ok, json: async () => daten });

function stubbe(geburtstage: () => Promise<unknown>) {
    const fetchMock = vi.fn((url: string) => {
        if (url.startsWith('/api/kalender/geburtstage')) return geburtstage();
        return Promise.resolve(antwort([]));
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
});

describe('useKalenderDaten: Geburtstage', () => {
    it('lädt die Geburtstage genau für den sichtbaren Zeitraum', async () => {
        const fetchMock = stubbe(() => Promise.resolve(antwort([GEBURTSTAG])));
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-11-30', bis: '2027-01-10' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(fetchMock).toHaveBeenCalledWith('/api/kalender/geburtstage?von=2026-11-30&bis=2027-01-10');
        expect(result.current.inhalt.geburtstage).toEqual([GEBURTSTAG]);
        expect(toast.error).not.toHaveBeenCalled();
    });

    it('nimmt auch Geburtstage der Kunden-Ansprechpartner auf', async () => {
        const person = { ...GEBURTSTAG, art: 'KUNDE_ANSPRECHPARTNER', name: 'Erika Musterfrau' };
        stubbe(() => Promise.resolve(antwort([person])));
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-11-30', bis: '2027-01-10' }));
        await waitFor(() => expect(result.current.inhalt.geburtstage).toEqual([person]));
    });

    it('fehlen nur die Geburtstage, bleibt der Kalender mit den Terminen nutzbar', async () => {
        stubbe(() => Promise.resolve(antwort({ message: 'Fehler' }, false)));
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-12-14', bis: '2026-12-20' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(result.current.inhalt.geburtstage).toEqual([]);
        expect(result.current.fehler).toBeNull();
    });

    it('übernimmt nur Einträge, die wie Geburtstage aussehen (Datum, Name, bekannte Art)', async () => {
        const fremd = { id: 1, titel: 'Montage', datum: '2026-12-17' };
        stubbe(() => Promise.resolve(antwort([GEBURTSTAG, fremd, { ...GEBURTSTAG, art: 'UNBEKANNT' }, { ...GEBURTSTAG, name: '' }])));
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-12-14', bis: '2026-12-20' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(result.current.inhalt.geburtstage).toEqual([GEBURTSTAG]);
    });

    it('übersteht auch einen Netzwerkfehler bei den Geburtstagen', async () => {
        stubbe(() => Promise.reject(new TypeError('offline')));
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-12-14', bis: '2026-12-20' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(result.current.inhalt.geburtstage).toEqual([]);
        expect(result.current.fehler).toBeNull();
    });
});

describe('useKalenderDaten: Hinweis bei fehlenden Nebenlisten', () => {
    function stubbeNeben(fehlt: { geburtstage?: boolean; abwesenheiten?: boolean }) {
        vi.stubGlobal('fetch', vi.fn((url: string) => {
            if (url.startsWith('/api/kalender/geburtstage')) {
                return fehlt.geburtstage ? Promise.resolve(antwort({}, false)) : Promise.resolve(antwort([]));
            }
            if (url.startsWith('/api/abwesenheit/team')) {
                return fehlt.abwesenheiten ? Promise.reject(new TypeError('offline')) : Promise.resolve(antwort([]));
            }
            return Promise.resolve(antwort([]));
        }));
    }

    it('meldet fehlende Geburtstage einmal per Toast', async () => {
        stubbeNeben({ geburtstage: true });
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-12-14', bis: '2026-12-20' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(toast.error).toHaveBeenCalledTimes(1);
        expect(toast.error).toHaveBeenCalledWith('Geburtstage konnten nicht geladen werden.');
    });

    it('fasst mehrere fehlende Listen in einem Toast zusammen', async () => {
        stubbeNeben({ geburtstage: true, abwesenheiten: true });
        const { result } = renderHook(() => useKalenderDaten({ von: '2026-12-14', bis: '2026-12-20' }));
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(toast.error).toHaveBeenCalledTimes(1);
        expect(toast.error).toHaveBeenCalledWith('Geburtstage und Abwesenheiten konnten nicht geladen werden.');
    });

    it('wiederholt denselben Hinweis beim Blättern nicht, meldet ihn aber nach einer erfolgreichen Ladung erneut', async () => {
        stubbeNeben({ geburtstage: true });
        const { result, rerender } = renderHook(({ von, bis }) => useKalenderDaten({ von, bis }), {
            initialProps: { von: '2026-12-14', bis: '2026-12-20' },
        });
        await waitFor(() => expect(result.current.laden).toBe(false));
        rerender({ von: '2026-12-21', bis: '2026-12-27' });
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(toast.error).toHaveBeenCalledTimes(1);

        stubbeNeben({});
        rerender({ von: '2026-12-28', bis: '2027-01-03' });
        await waitFor(() => expect(result.current.laden).toBe(false));
        stubbeNeben({ geburtstage: true });
        rerender({ von: '2027-01-04', bis: '2027-01-10' });
        await waitFor(() => expect(result.current.laden).toBe(false));
        expect(toast.error).toHaveBeenCalledTimes(2);
    });
});
