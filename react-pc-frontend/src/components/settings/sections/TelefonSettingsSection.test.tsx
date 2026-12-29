import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { BereichProbe } from '../testHilfen';
import { TelefonSettingsSection } from './TelefonSettingsSection';
import { antwort, aufrufe, stubbeFetch } from '../../../features/telefon/telefonTestdaten';
import type { TelefonEinstellungen } from '../../../features/telefon/types';

const GESPEICHERT: TelefonEinstellungen = {
    aktiv: true,
    host: 'fritz.box',
    benutzer: 'erp',
    passwortGesetzt: true,
    verschluesselungEingerichtet: true,
    geschaeftsnummern: [],
    anrufbeantworter: [],
    aufbewahrungAnrufeMonate: 12,
    aufbewahrungSprachnachrichtenMonate: 12,
    landesvorwahl: '49',
    ortsvorwahl: '931',
    letzteAbholung: '2026-09-29T11:59:00',
    letzterFehler: null,
    anrufmonitorVerbunden: true,
};

function stubbe(stand: Partial<TelefonEinstellungen> = {}) {
    let aktuell: TelefonEinstellungen = { ...GESPEICHERT, ...stand };
    return stubbeFetch(
        (url, init) => {
            if (url.pathname !== '/api/telefon/einstellungen') return undefined;
            if (init?.method === 'PUT') {
                const body = JSON.parse(String(init.body));
                aktuell = { ...aktuell, ...body, passwortGesetzt: aktuell.passwortGesetzt || !!body.passwort };
            }
            return antwort(aktuell);
        },
        (url) => (url.pathname === '/api/telefon/einstellungen/test'
            ? antwort({
                erfolgreich: true,
                meldung: 'Verbindung zur FRITZ!Box steht.',
                eigeneNummern: ['0931 7654321', '0931 1111111'],
                anrufbeantworter: [{ index: 0, name: 'AB Tag' }, { index: 1, name: 'AB Nacht' }],
                landesvorwahl: '49',
                ortsvorwahl: '931',
            })
            : undefined),
        (url) => (url.pathname === '/api/telefon/einstellungen/telefonbuch'
            ? antwort({ aktiv: false, telefonAnbindungAktiv: true, telefonbuchName: 'ERP-Kontakte', zuletztAbgeglichen: null, anzahlEintraege: 0, letzterFehler: null, loeschungOffen: false, laeuftGerade: false, letztesErgebnis: null })
            : undefined),
        (url) => (url.pathname === '/api/telefon/admin/nachholen'
            ? antwort({ erfolgreich: true, meldung: 'ok', neueAnrufe: 120, neueSprachnachrichten: 4, nachtraeglichZugeordnet: 2 })
            : undefined),
    );
}

function zeige(thema?: string) {
    return render(<ToastProvider><ConfirmProvider><BereichProbe Bereich={TelefonSettingsSection} thema={thema} /></ConfirmProvider></ToastProvider>);
}

describe('TelefonSettingsSection', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('testet die Verbindung, übernimmt Nummern und Anrufbeantworter und speichert ohne Passwort', async () => {
        const fetchMock = stubbe();
        zeige();
        expect(await screen.findByLabelText('Adresse der FRITZ!Box')).toHaveValue('fritz.box');
        expect(screen.getByText('✓ gesetzt')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: /Verbindung testen/ }));
        expect(await screen.findByText('Verbindung zur FRITZ!Box steht.')).toBeInTheDocument();
        const testBody = JSON.parse(String(aufrufe(fetchMock, '/api/telefon/einstellungen/test', 'POST')[0][1]?.body));
        expect(testBody).toEqual({ host: 'fritz.box', benutzer: 'erp' });

        const nummern = screen.getByRole('group', { name: 'Geschäftsnummern' });
        expect(within(nummern).getByRole('checkbox', { name: '0931 7654321' })).toBeChecked();
        fireEvent.click(within(nummern).getByRole('checkbox', { name: '0931 1111111' }));

        expect(screen.getByRole('textbox', { name: 'Name für Anrufbeantworter 2' })).toHaveValue('AB Nacht');
        fireEvent.change(screen.getByRole('textbox', { name: 'Name für Anrufbeantworter 1' }), { target: { value: 'AB Werkstatt' } });

        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(aufrufe(fetchMock, '/api/telefon/einstellungen', 'PUT')).toHaveLength(1));
        const body = JSON.parse(String(aufrufe(fetchMock, '/api/telefon/einstellungen', 'PUT')[0][1]?.body));
        expect(body).toEqual({
            aktiv: true,
            host: 'fritz.box',
            benutzer: 'erp',
            passwort: null,
            geschaeftsnummern: ['0931 7654321'],
            anrufbeantworter: [{ index: 0, name: 'AB Werkstatt' }, { index: 1, name: 'AB Nacht' }],
            aufbewahrungAnrufeMonate: 12,
            aufbewahrungSprachnachrichtenMonate: 12,
        });
        expect(await screen.findByText('Telefon-Einstellungen gespeichert.')).toBeInTheDocument();
        expect(screen.getByText('Alles gespeichert')).toBeInTheDocument();
    });

    it('schickt ein neu eingegebenes Passwort mit', async () => {
        const fetchMock = stubbe({ passwortGesetzt: false });
        zeige();
        fireEvent.change(await screen.findByLabelText('Passwort'), { target: { value: 'geheim-123' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(aufrufe(fetchMock, '/api/telefon/einstellungen', 'PUT')).toHaveLength(1));
        expect(JSON.parse(String(aufrufe(fetchMock, '/api/telefon/einstellungen', 'PUT')[0][1]?.body)).passwort).toBe('geheim-123');
    });

    it('lehnt eine ungültige Aufbewahrung vor dem Speichern ab', async () => {
        const fetchMock = stubbe();
        zeige();
        fireEvent.change(await screen.findByLabelText('Anrufe (Monate)'), { target: { value: '500' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText(/Aufbewahrung bitte als ganze Zahl zwischen 1 und 120 Monaten angeben\./)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(aufrufe(fetchMock, '/api/telefon/einstellungen', 'PUT')).toHaveLength(0);
    });

    it('warnt, wenn das Passwort nicht geschützt gespeichert werden kann', async () => {
        stubbe({ verschluesselungEingerichtet: false });
        zeige();
        expect(await screen.findByText('Passwort kann nicht geschützt gespeichert werden.')).toBeInTheDocument();
        expect(screen.getByText('mail.credentials.encryption-key')).toBeInTheDocument();
    });

    it('zeigt den Stand und holt ältere Anrufe nach', async () => {
        const fetchMock = stubbe();
        zeige();
        expect(await screen.findByText('verbunden')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('link', { name: /Ältere Anrufe abrufen/ }));
        expect(screen.getByLabelText('Zeitraum (Tage)')).toHaveValue('365');
        fireEvent.change(screen.getByLabelText('Zeitraum (Tage)'), { target: { value: '90' } });
        fireEvent.click(screen.getByRole('button', { name: /Ältere Anrufe abrufen/ }));
        expect(await screen.findByText('120 Anrufe und 4 Nachrichten abgerufen, 2 nachträglich zugeordnet.')).toBeInTheDocument();
        const [url] = aufrufe(fetchMock, '/api/telefon/admin/nachholen', 'POST')[0];
        expect(new URL(String(url), 'http://localhost').searchParams.get('tage')).toBe('90');
    });

    it('lehnt beim Nachholen mehr als 999 Tage ab, wie das Backend', async () => {
        const fetchMock = stubbe();
        zeige('abrufen');
        await screen.findByLabelText('Zeitraum (Tage)');
        fireEvent.change(screen.getByLabelText('Zeitraum (Tage)'), { target: { value: '1000' } });
        fireEvent.click(screen.getByRole('button', { name: /Ältere Anrufe abrufen/ }));
        expect(await screen.findByText('Bitte eine ganze Zahl zwischen 1 und 999 Tagen angeben.')).toBeInTheDocument();
        expect(aufrufe(fetchMock, '/api/telefon/admin/nachholen', 'POST')).toHaveLength(0);
    });

    it('enthält den Bereich „Telefon an diesem Rechner“ mit Anleitung für das Headset', async () => {
        stubbe();
        zeige('rechner');
        expect(await screen.findByRole('heading', { name: 'Telefon an diesem Rechner' })).toBeInTheDocument();
        expect(screen.getByText(/Noch kein Telefon ausgewählt/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'So telefonierst du am PC mit Headset' })).toHaveAttribute('aria-expanded', 'false');
    });

    it('zeigt die Kurzanleitung für die FRITZ!Box offen, solange nichts eingerichtet ist, sonst zugeklappt', async () => {
        stubbe({ aktiv: false, passwortGesetzt: false });
        const { unmount } = zeige();
        const knopf = await screen.findByRole('button', { name: 'So richtest du die FRITZ!Box ein' });
        expect(knopf).toHaveAttribute('aria-expanded', 'true');
        expect(screen.getByText('#96*5*')).toBeInTheDocument();
        expect(screen.getByText(/Zugriff für Anwendungen zulassen/)).toBeInTheDocument();
        unmount();

        stubbe();
        zeige();
        expect(await screen.findByRole('button', { name: 'So richtest du die FRITZ!Box ein' })).toHaveAttribute('aria-expanded', 'false');
    });

    it('erklärt auch bei eingerichteter Anbindung, wie es mit einem anderen Router geht', async () => {
        stubbe();
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Keine FRITZ!Box als Router?' }));
        expect(screen.getByText(/hinter deinen Router hängen/)).toHaveTextContent(/Telefonie-Zugangsdaten von deinem Anbieter/);
        expect(screen.getByText(/Betriebsart „IP-Client“/)).toHaveTextContent(/feste IP-Adresse/);
        expect(screen.getByText(/Weitere Ausnahmen/)).toHaveTextContent(/im ERP-Ordner.*mit Komma/);
        expect(screen.getByText('NETZSPERRE_AUSNAHMEN=192.168.1.20:49000,192.168.1.20:1012')).toBeInTheDocument();
        expect(screen.getByText(/Ohne FRITZ!Box bleibt nur die Telefon-Anbindung aus/)).toBeInTheDocument();
    });

    it('enthält den Bereich „FRITZ!Box-Telefonbuch“', async () => {
        stubbe();
        zeige('telefonbuch');
        expect(await screen.findByRole('checkbox', { name: /Kontakte ins FRITZ!Box-Telefonbuch übertragen/ })).not.toBeChecked();
    });
});
