import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { ToastProvider } from '../../ui/toast';
import { DOKUMENT_MIT_STEUER, REGEL } from '../steuer/steuerTestHilfe';
import { useMailfenster } from './useMailfenster';
import type { VersandKontext } from './versandTypen';

/** Mailfenster mit veraltetem PDF und nicht vermerktem Versand. Nur Dummy-Daten (DSGVO). */

const RECHNUNG = {
    id: 1, typ: 'RECHNUNG', dokumentNummer: 'RE-2026-0001', datum: '2026-12-01', betragNetto: 1000, betragBrutto: 1190,
    ...DOKUMENT_MIT_STEUER, gebucht: false, storniert: false,
} as unknown as AusgangsGeschaeftsDokument;

const bucheDokument = vi.fn();

function kontext(dokument: AusgangsGeschaeftsDokument): VersandKontext {
    return {
        dokument, setDokument: vi.fn(), dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-0001', betreff: 'Geländer',
        kontextDaten: {}, zahlbetragNetto: 1000, leseSteuer: () => REGEL, lage: 'gespeichert', istRechnung: true,
        sichern: () => Promise.resolve({ ok: true, dokument }),
        leseDatum: () => '2026-12-01', handleSave: () => Promise.resolve(dokument),
        createPdfRequest: () => Promise.resolve({ layoutBlocks: [], backgroundImagePage1: null, backgroundImagePage2: null }),
        bucheDokument, verlaufLeeren: vi.fn(), versandDatum: { uebernehmen: vi.fn() } as unknown as VersandKontext['versandDatum'],
    };
}

const MAIL = { format: 'pdf', gueltigkeitTage: null, mitFreigabe: false, entwurf: false } as const;
const Huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

async function vorbereitet(start = RECHNUNG, abweichung: Partial<VersandKontext> = {}) {
    const hook = renderHook(({ dokument }) => useMailfenster({ ...kontext(dokument), ...abweichung }), {
        initialProps: { dokument: start },
        wrapper: Huelle,
    });
    await act(() => hook.result.current.vorbereiten(MAIL));
    expect(hook.result.current.offen).toBe(true);
    return hook;
}

beforeEach(() => {
    bucheDokument.mockReset();
    vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(
        url.endsWith('/email-versendet') ? new Response(JSON.stringify({ message: 'Stell die Umsatzsteuer erst um.' }), { status: 400 })
            : url.startsWith('/api/dokument-generator/') ? new Response('%PDF-1.4')
                : new Response(JSON.stringify({ subject: 'Betreff', body: '<p>Hallo</p>' })),
    )));
});

describe('useMailfenster', () => {
    it('zeigt nach dem Senden den Hinweis des Servers', async () => {
        const hinweis = 'Die Rechnung RE-2026-014 ist mit 50,00 € Nachlass bezahlt. Prüf sie in den Offenen Posten.';
        const { result } = await vorbereitet();
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(Response.json({ ...RECHNUNG, hinweis }))));
        await act(() => result.current.gesendet());
        expect(screen.getByRole('alert')).toHaveTextContent(hinweis);
    });

    it('bucht nicht einmal, wenn die Umsatzsteuer seit dem Erzeugen des PDFs umgestellt wurde', async () => {
        const { result, rerender } = await vorbereitet();
        rerender({ dokument: { ...RECHNUNG, steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, betragBrutto: 1000 } });

        await act(async () => { expect(await result.current.vorDemSenden()).toEqual({ weiter: false }); });

        expect(bucheDokument).not.toHaveBeenCalled();
        expect(await screen.findByText(/^Die Umsatzsteuer der Rechnung wurde inzwischen geändert\. Die E-Mail wurde nicht gesendet:/)).toBeInTheDocument();
        expect(result.current.offen).toBe(true);
    });

    it('sagt Bescheid, wenn der Versand nicht am Dokument vermerkt werden konnte', async () => {
        const { result } = await vorbereitet();
        await act(() => result.current.gesendet());

        expect(await screen.findByText(/Die E-Mail ist verschickt, .*Stell die Umsatzsteuer erst um\./)).toBeInTheDocument();
    });

    describe('Angebot: vergleicht vor dem Senden mit dem Stand auf dem Server', () => {
        const ANGEBOT = { ...RECHNUNG, typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0001' } as AusgangsGeschaeftsDokument;

        async function sende(server: () => Response) {
            const { result } = await vorbereitet(ANGEBOT, { istRechnung: false, dokumentTyp: 'ANGEBOT' });
            vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(server())));
            let ergebnis: unknown;
            await act(async () => { ergebnis = await result.current.vorDemSenden(); });
            expect(bucheDokument).not.toHaveBeenCalled();
            return ergebnis;
        }

        it('sendet, wenn alles passt', async () => {
            expect(await sende(() => new Response(JSON.stringify(ANGEBOT)))).toEqual({ weiter: true });
        });

        it('sendet nicht, wenn das Angebot in einem anderen Tab umgestellt wurde', async () => {
            const umgestellt = { ...ANGEBOT, steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, betragBrutto: 1000 };
            expect(await sende(() => new Response(JSON.stringify(umgestellt)))).toEqual({ weiter: false });
            expect(await screen.findByText(/^Die Umsatzsteuer des Dokuments wurde inzwischen geändert\. Die E-Mail wurde nicht gesendet:/)).toBeInTheDocument();
        });

        it('sendet nicht, wenn sich der Stand nicht laden lässt, und sagt es', async () => {
            expect(await sende(() => new Response('', { status: 500 }))).toEqual({ weiter: false });
            expect(await screen.findByText(/^Die E-Mail wurde nicht gesendet: Es ließ sich nicht prüfen/)).toBeInTheDocument();
        });
    });

    it.each<[string, Partial<VersandKontext>, boolean, RegExp]>([
        ['Angebot', { dokumentTyp: 'ANGEBOT', istRechnung: false }, false, /Eine E-Rechnung gibt es nur für Rechnungen/],
        ['Entwurf einer Rechnung', {}, true, /Aus einem Entwurf lässt sich keine E-Rechnung erstellen/],
    ])('%s: fordert keine E-Rechnung an, auch wenn das Format hereingereicht wird', async (_name, abweichung, entwurf, meldung) => {
        const { result } = renderHook(() => useMailfenster({ ...kontext(RECHNUNG), ...abweichung }), { wrapper: Huelle });
        await act(async () => { expect(await result.current.vorbereiten({ ...MAIL, format: 'zugferd', entwurf })).toBe(false); });

        expect(fetch).not.toHaveBeenCalled();
        expect(await screen.findByText(meldung)).toBeInTheDocument();
        expect(result.current.offen).toBe(false);
    });

    it('öffnet das Mailfenster nicht, wenn offene Änderungen nicht gespeichert werden konnten', async () => {
        const { result } = renderHook(() => useMailfenster({ ...kontext(RECHNUNG), sichern: () => Promise.resolve({ ok: false }) }), { wrapper: Huelle });
        await act(async () => { expect(await result.current.vorbereiten(MAIL)).toBe(false); });
        expect(result.current.offen).toBe(false);
    });
});
