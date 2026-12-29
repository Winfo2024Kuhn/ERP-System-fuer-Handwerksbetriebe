import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { ToastProvider } from '../../../ui/toast';
import { MitEinstellung } from '../../testHilfen';
import { ZugangVonUnterwegsKarte } from './ZugangVonUnterwegsKarte';
import { zeiterfassungApi } from './zeiterfassungApi';

interface Stand {
    funnelFreigegeben: boolean;
    letzteFunnelAnfrage: string | null;
    letzteFunnelAnfrageAbgewiesen: boolean;
}

function stubFetch(stand: Stand) {
    const fetchMock = vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        const body = init?.method === 'PUT'
            ? { ...stand, ...JSON.parse(String(init.body)) }
            : stand;
        return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function renderKarte() {
    return render(
        <ToastProvider>
            <Karte />
        </ToastProvider>,
    );
}

/** Karte mit ihrem Ladeweg, wie sie der Reiter zusammensetzt. */
const Karte = (props: { onSaved?: () => void }) => (
    <MitEinstellung lade={zeiterfassungApi.ladeZugang}>{(einstellung) => <ZugangVonUnterwegsKarte einstellung={einstellung} {...props} />}</MitEinstellung>
);

describe('ZugangVonUnterwegsKarte', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt ohne Freigabe die Tailscale-App als gewählt', async () => {
        stubFetch({ funnelFreigegeben: false, letzteFunnelAnfrage: null, letzteFunnelAnfrageAbgewiesen: false });
        renderKarte();

        expect(await screen.findByRole('radio', { name: /Tailscale-App/ })).toBeChecked();
        expect(screen.getByRole('radio', { name: /Funnel freigeben/ })).not.toBeChecked();
        expect(screen.getByText(/keine seit dem Start/)).toBeInTheDocument();
        // Nichts geändert – nichts zu speichern.
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    });

    it('gibt den Funnel frei und zeigt die Schritte am Server', async () => {
        const fetchMock = stubFetch({ funnelFreigegeben: false, letzteFunnelAnfrage: null, letzteFunnelAnfrageAbgewiesen: false });
        renderKarte();

        fireEvent.click(await screen.findByRole('radio', { name: /Funnel freigeben/ }));
        expect(screen.getByText('tailscale funnel --bg 8080')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(
            '/api/settings/zeiterfassung-zugang',
            expect.objectContaining({ method: 'PUT', body: JSON.stringify({ funnelFreigegeben: true }) }),
        ));
        await waitFor(() =>
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled());
    });

    it('warnt, wenn am Server ein nicht freigegebener Funnel läuft', async () => {
        stubFetch({
            funnelFreigegeben: false,
            letzteFunnelAnfrage: '2026-10-10T20:15:00Z',
            letzteFunnelAnfrageAbgewiesen: true,
        });
        renderKarte();

        expect(await screen.findByText(/Am Server läuft ein Funnel, der hier nicht freigegeben ist/)).toBeInTheDocument();
        expect(screen.getByText(/abgewiesen/)).toBeInTheDocument();
    });

    it('führt mit Funnel in der richtigen Reihenfolge vom Abgleich der Handys bis zum neuen QR-Code', async () => {
        stubFetch({ funnelFreigegeben: true, letzteFunnelAnfrage: null, letzteFunnelAnfrageAbgewiesen: false });
        renderKarte();

        const schritte = within(await screen.findByRole('list')).getAllByRole('listitem').map((li) => li.textContent);
        expect(schritte).toEqual([
            expect.stringMatching(/Zuerst alle Handys abgleichen.*alten Adresse/),
            expect.stringMatching(/Tailscale am Server installieren.*DNS.*MagicDNS.*HTTPS Certificates/),
            expect.stringMatching(/tailscale funnel --bg 8080.*APP_PORT.*tailscale funnel status/),
            // Vor der .env: Danach erreichen andere Büro-PCs diese Seite ohne Tailscale nicht mehr.
            expect.stringMatching(/Funnel freigeben.*speichern/),
            expect.stringMatching(/\.env im ERP-Ordner.*APP_ADRESSE=127\.0\.0\.1.*LOKALER_PROXY=ja.*ZEITERFASSUNG_URL=https:\/\/<rechnername>\.<tailnet>\.ts\.net.*docker compose up -d app.*Büro-PCs.*nur noch über Tailscale.*Ohne Docker.*zeiterfassung\.base-url/),
            expect.stringMatching(/ohne WLAN und ohne Tailscale.*QR-Code neu scannen/),
        ]);
        // Im Büro ist die Adresse des Browsers oft localhost, am Handy führt sie ins Leere.
        expect(screen.queryByText(new RegExp(window.location.origin))).not.toBeInTheDocument();
        expect(screen.getByText('tailscale serve --bg 8080').closest('li')).toBeNull();
    });

    it('empfiehlt keine Wege mehr, die den Server ungeschützt ins Internet stellen', async () => {
        stubFetch({ funnelFreigegeben: false, letzteFunnelAnfrage: null, letzteFunnelAnfrageAbgewiesen: false });
        renderKarte();

        expect(await screen.findByText(`${window.location.origin}/zeiterfassung`)).toBeInTheDocument();
        expect(screen.queryByText(/Andere Wege/)).not.toBeInTheDocument();
    });
});
