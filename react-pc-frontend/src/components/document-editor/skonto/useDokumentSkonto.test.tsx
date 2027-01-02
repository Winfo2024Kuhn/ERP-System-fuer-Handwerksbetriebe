import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import type { SkontoVorgabe } from '../../../lib/skonto';
import { useDokumentSkonto } from './useDokumentSkonto';

const ZWEI_IN_ZEHN = { prozent: 2, tage: 10 };
const DREI_IN_ACHT = { prozent: 3, tage: 8 };

let vorgabe: SkontoVorgabe;
let kunde: { prozent: number | null; tage: number | null };
let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    vorgabe = { modus: 'JE_KUNDE', prozent: 2, tage: 10 };
    kunde = { prozent: 2, tage: 10 };
    fetchMock = vi.fn((url: string) => Promise.resolve(new Response(
        JSON.stringify(url === '/api/firma/skonto' ? vorgabe : kunde), { headers: { 'Content-Type': 'application/json' } })));
    global.fetch = fetchMock as unknown as typeof fetch;
});

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
type Eingabe = Parameters<typeof useDokumentSkonto>[0];
const starte = (eingabe: Partial<Eingabe> = {}) => renderHook(useDokumentSkonto, {
    wrapper: huelle, initialProps: { dokumentTyp: 'RECHNUNG', kundeId: 7, neu: true, festgeschrieben: false, ...eingabe },
});
const urls = () => fetchMock.mock.calls.map(([url]) => url);

describe('neue Rechnung', () => {
    it('übernimmt das Skonto des Kunden, ohne als geändert zu gelten', async () => {
        const { result } = starte();
        expect(result.current.felder()).toEqual({});
        await waitFor(() => expect(result.current.skonto).toEqual(ZWEI_IN_ZEHN));
        expect(urls()).toContain('/api/kunden/7/skonto');
        expect(result.current.geaendert).toBe(false);
        expect(result.current.felder()).toEqual({ skontoAktiv: true, skontoProzent: 2, skontoTage: 10 });
    });

    it('überschreibt nicht, was vorher schon eingetragen wurde', async () => {
        const { result } = starte();
        act(() => result.current.setze(DREI_IN_ACHT));
        await waitFor(() => expect(urls()).toContain('/api/kunden/7/skonto'));
        await act(async () => { await Promise.resolve(); });
        expect(result.current.skonto).toEqual(DREI_IN_ACHT);
        expect(result.current.geaendert).toBe(true);
    });

    it('nimmt nach dem Anlegen den Stand vom Server, wenn das Skonto noch nicht bekannt war', () => {
        const { result } = starte({ kundeId: undefined });
        act(() => result.current.merkeGespeichert(undefined, { skontoProzent: 3, skontoTage: 8 }));
        expect(result.current.skonto).toEqual(DREI_IN_ACHT);
        expect(result.current.geaendert).toBe(false);
    });
});

describe('gespeicherte Rechnung', () => {
    it('ohne Skonto bleibt ohne Skonto, auch wenn der Kunde eines hat', async () => {
        const { result } = starte({ neu: false });
        act(() => result.current.setzeGeladen({ skontoProzent: null, skontoTage: null }));
        await waitFor(() => expect(result.current.modus).toBe('JE_KUNDE'));
        expect(urls()).toEqual(['/api/firma/skonto']);
        expect(result.current.skonto).toBeNull();
        expect(result.current.felder()).toEqual({ skontoAktiv: false, skontoProzent: null, skontoTage: null });
    });

    it('vergleicht mit dem gespeicherten Stand: hin und zurück ist keine Änderung', () => {
        const { result } = starte({ neu: false });
        act(() => result.current.setzeGeladen({ skontoProzent: 2, skontoTage: 10 }));
        act(() => result.current.setze(null));
        expect(result.current.geaendert).toBe(true);
        act(() => result.current.setze({ ...ZWEI_IN_ZEHN }));
        expect(result.current.geaendert).toBe(false);
    });

    it('was während des Speicherns geändert wurde, gilt weiter als ungespeichert', () => {
        const { result } = starte({ neu: false });
        act(() => result.current.setzeGeladen({ skontoProzent: null, skontoTage: null }));
        act(() => result.current.setze(ZWEI_IN_ZEHN));
        act(() => result.current.setze(DREI_IN_ACHT));
        act(() => result.current.merkeGespeichert(ZWEI_IN_ZEHN, { skontoProzent: 2, skontoTage: 10 }));
        expect(result.current.skonto).toEqual(DREI_IN_ACHT);
        expect(result.current.geaendert).toBe(true);
    });
});

describe('wo das Skonto erscheint', () => {
    it('ausgeschaltet im Betrieb: gar nicht', async () => {
        vorgabe = { modus: 'AUS', prozent: null, tage: null };
        kunde = { prozent: null, tage: null };
        const { result } = starte();
        await waitFor(() => expect(result.current.skonto).toBeNull());
        await waitFor(() => expect(result.current.modus).toBe('AUS'));
        expect(result.current.sichtbar).toBe(false);
    });

    it('ausgeschaltet, aber der Entwurf trägt noch eines: bis zum Speichern sichtbar', async () => {
        vorgabe = { modus: 'AUS', prozent: null, tage: null };
        const { result } = starte({ neu: false });
        act(() => result.current.setzeGeladen({ skontoProzent: 2, skontoTage: 10 }));
        await waitFor(() => expect(result.current.modus).toBe('AUS'));
        expect(result.current.sichtbar).toBe(true);
        act(() => result.current.setze(null));
        expect(result.current.sichtbar).toBe(true);
        act(() => result.current.merkeGespeichert(null, { skontoProzent: null, skontoTage: null }));
        expect(result.current.sichtbar).toBe(false);
    });

    describe('ausgeschaltet: Rückgängig holt kein gesperrtes Skonto zurück', () => {
        const GESPERRT = /Skonto ist in den Einstellungen ausgeschaltet, deshalb kommt es nicht zurück/;
        const ZUSAGE = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', ...DREI_IN_ACHT };
        const aus = async (eingabe: Partial<Eingabe> = {}) => {
            vorgabe = { modus: 'AUS', prozent: null, tage: null };
            const { result } = starte({ neu: false, ...eingabe });
            act(() => result.current.setzeGeladen({ skontoProzent: 2, skontoTage: 10 }));
            await waitFor(() => expect(result.current.modus).toBe('AUS'));
            return result;
        };
        const hole = (result: Awaited<ReturnType<typeof aus>>, skonto: typeof ZWEI_IN_ZEHN | null) => {
            let uebrig: object = {};
            act(() => { uebrig = result.current.ohneGesperrtes({ globalRabatt: 5, skonto }); });
            return uebrig;
        };

        it('bis zum Speichern geht der gespeicherte Stand, danach nicht mehr; der Rest bleibt', async () => {
            const result = await aus();
            act(() => result.current.setze(null));
            expect(hole(result, ZWEI_IN_ZEHN)).toEqual({ globalRabatt: 5, skonto: ZWEI_IN_ZEHN });
            act(() => result.current.merkeGespeichert(null, { skontoProzent: null, skontoTage: null }));
            expect(screen.queryByText(GESPERRT)).not.toBeInTheDocument();
            expect(hole(result, ZWEI_IN_ZEHN)).toEqual({ globalRabatt: 5 });
            expect(screen.getByText(GESPERRT)).toBeInTheDocument();
            expect(hole(result, null)).toEqual({ globalRabatt: 5, skonto: null });
        });

        it('die Zusage geht immer', async () => {
            const result = await aus({ zusage: ZUSAGE });
            expect(hole(result, DREI_IN_ACHT)).toEqual({ globalRabatt: 5, skonto: DREI_IN_ACHT });
        });

        it('zurückgeholt, während noch gespeichert wurde: fällt nach dem Speichern wieder weg', async () => {
            const result = await aus();
            act(() => result.current.setze(ZWEI_IN_ZEHN));
            act(() => result.current.merkeGespeichert(null, { skontoProzent: null, skontoTage: null }));
            expect(result.current.skonto).toBeNull();
            expect(result.current.geaendert).toBe(false);
            expect(screen.getByText(GESPERRT)).toBeInTheDocument();
        });

        it('eingeschaltet kommt alles zurück', async () => {
            const { result } = starte({ neu: false });
            act(() => result.current.setzeGeladen({}));
            await waitFor(() => expect(result.current.modus).toBe('JE_KUNDE'));
            expect(hole(result, DREI_IN_ACHT)).toEqual({ globalRabatt: 5, skonto: DREI_IN_ACHT });
        });
    });

    it('gebuchte Rechnung: nur mit Skonto, die Einstellung zählt dort nicht', () => {
        const { result } = starte({ neu: false, festgeschrieben: true });
        act(() => result.current.setzeGeladen({ skontoProzent: 2, skontoTage: 10 }));
        expect(result.current.sichtbar).toBe(true);
        act(() => result.current.setzeGeladen({ skontoProzent: null, skontoTage: null }));
        expect(result.current.sichtbar).toBe(false);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('ein neues Angebot bekommt das Skonto des Kunden sofort', async () => {
        const { result } = starte({ dokumentTyp: 'ANGEBOT' });
        await waitFor(() => expect(result.current.skonto).toEqual(ZWEI_IN_ZEHN));
        expect(result.current.sichtbar).toBe(true);
    });

    it.each(['GUTSCHRIFT', 'STORNO'])('%s kennt kein Skonto', (dokumentTyp) => {
        const { result } = starte({ dokumentTyp });
        expect(result.current.sichtbar).toBe(false);
        expect(result.current.felder()).toEqual({});
        expect(fetchMock).not.toHaveBeenCalled();
    });
});
