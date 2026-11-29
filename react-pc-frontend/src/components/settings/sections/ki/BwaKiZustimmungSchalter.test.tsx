import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { BwaKiZustimmungSchalter } from './BwaKiZustimmungSchalter';
import { bwaFunktion, kiEinstellungen } from '../../../../features/ki/kiTestdaten';
import type { KiEinstellungen } from '../../../../features/ki/kiEinstellungenApi';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body), text: () => Promise.resolve(JSON.stringify(body)) } as Response;
}

function zeichne(zugestimmt: boolean) {
    const einstellungen: KiEinstellungen = kiEinstellungen({ anbieter: 'MISTRAL' });
    const onAenderung = vi.fn();
    render(<ToastProvider><ConfirmProvider>
        <BwaKiZustimmungSchalter funktion={bwaFunktion({ zugestimmt })} einstellungen={einstellungen} onAenderung={onAenderung} />
    </ConfirmProvider></ToastProvider>);
    return { onAenderung, einstellungen };
}

afterEach(() => vi.unstubAllGlobals());

describe('BwaKiZustimmungSchalter', () => {
    it('fragt vor dem Einschalten mit dem Namen des Anbieters nach und speichert erst nach Ja', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        const { onAenderung } = zeichne(false);
        const schalter = screen.getByRole('switch', { name: 'Einschalten' });
        expect(schalter).toHaveAttribute('aria-checked', 'false');
        await userEvent.click(schalter);
        expect(await screen.findByText('Die BWA geht dann als ganze PDF an Mistral. Darin stehen auch die Lohnkonten und oft Kunden und Lieferanten mit Namen und Beträgen. Das passiert nur, wenn sie auf dem eigenen Server nicht lesbar ist.')).toBeVisible();
        expect(fetchMock).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/BWA_AUSLESEN/zustimmung', expect.objectContaining({ method: 'PUT', body: JSON.stringify({ zugestimmt: true }) }));
        expect(onAenderung).toHaveBeenCalled();
    });

    it('sendet nichts, wenn die Rückfrage abgebrochen wird', async () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        zeichne(false);
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        await userEvent.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('schaltet ohne Rückfrage aus', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(true);
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ zugestimmt: false });
        expect(await screen.findByText('Die BWA geht jetzt an keine KI mehr.')).toBeVisible();
    });

    it('erklärt per Info-Knopf, was rausgeht', async () => {
        zeichne(false);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: BWA an die KI schicken' }));
        expect(await screen.findByText(/auch Lohn- und Gehaltskonten und oft Kunden und Lieferanten mit Namen und Beträgen/)).toBeVisible();
        expect(screen.getByText(/Die Zustimmung gilt nur für Mistral\. Wählen Sie später einen anderen KI-Anbieter, ist der Schalter wieder aus\./)).toBeVisible();
    });
});
