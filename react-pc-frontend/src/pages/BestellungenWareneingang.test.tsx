import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { geklaert, nachweis, zeile } from '../features/bestellungen/wareneingang/wareneingang.testdaten';
import type { LieferungsZeile } from '../features/bestellungen/wareneingang/wareneingangTypen';
import BestellungenUebersicht from './BestellungenUebersicht';

const auth = vi.hoisted(() => ({ wert: null as { isAdmin: boolean } | null }));
vi.mock('../auth/AuthContext', async original => ({ ...await original<object>(), useOptionalAuth: () => auth.wert }));

/** Reiter „Wareneingang“ auf der Bestellungen-Seite: Liste, Zahl, Suche, Adresse. */

const PFAD = '/api/bestellungen-uebersicht';
const antwort = (body: unknown, status = 200) => ({ ok: status < 300, status, json: async () => body }) as Response;
const seite = (eintraege: unknown[], gesamt = eintraege.length) => ({ eintraege, gesamt, seite: 0, seitenGroesse: 25 });
const IN_ORDNUNG = zeile({ id: 80, nummer: '5000', stand: 'IN_ORDNUNG', lieferantName: 'Beispiel AG', projekte: [], anzahlFotos: 0 });

let lieferungen: (url: URL) => Response;
let zahl: Response;
const aufrufe = (pfad: string) => vi.mocked(fetch).mock.calls.map(([url]) => new URL(String(url), 'http://localhost')).filter(u => u.pathname === pfad);

beforeEach(() => {
    auth.wert = { isAdmin: true };
    let klar = false;
    const offen = (z: LieferungsZeile) => (klar && z.id === 71 ? { ...z, stand: 'GEKLAERT' as const } : z);
    lieferungen = () => antwort(seite([offen(zeile()), IN_ORDNUNG]));
    zahl = antwort({ zuTun: 1, erweitert: true });
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        if (url.pathname === PFAD) return antwort({ offeneAnfragen: [], laufendeBestellungen: [], abgeschlossen: [] });
        if (url.pathname === `${PFAD}/vergangene`) return antwort(seite([]));
        if (url.pathname === `${PFAD}/belege-offen`) return antwort(seite([]));
        if (url.pathname === `${PFAD}/wareneingang/zahl`) return klar ? antwort({ zuTun: 0, erweitert: true }) : zahl;
        if (url.pathname === `${PFAD}/wareneingang`) return lieferungen(url);
        if (url.pathname === `${PFAD}/wareneingang/71/klaerung` && init?.method === 'POST') { klar = true; return antwort(geklaert()); }
        if (url.pathname === `${PFAD}/wareneingang/71`) return antwort(nachweis());
        return antwort({}, 404);
    }));
});

function Adresse() {
    const { pathname, search } = useLocation();
    const navigate = useNavigate();
    return <><output data-testid="adresse">{pathname + search}</output><button onClick={() => navigate(-1)}>Browser zurück</button></>;
}
const zeige = (start = '/bestellungen') => render(
    <MemoryRouter initialEntries={['/vorher', start]} initialIndex={1}><ToastProvider><ConfirmProvider><BestellungenUebersicht /></ConfirmProvider></ToastProvider><Adresse /></MemoryRouter>,
);
const adresse = () => screen.getByTestId('adresse').textContent;

describe('Reiter „Wareneingang“', () => {
    it('steht zwischen „Bestellt“ und „Rechnung zuordnen“ und zählt, was zu tun ist', async () => {
        zeige();
        expect(await screen.findByRole('tab', { name: /^Wareneingang\s*1$/ })).toBeInTheDocument();
        expect(screen.getAllByRole('tab').map(t => t.textContent!.replace(/\d+$/, ''))).toEqual(['Angebote', 'Bestellt', 'Wareneingang', 'Rechnung zuordnen', 'Vergangene']);
        // Die Liste lädt erst, wenn jemand den Reiter öffnet
        expect(aufrufe(`${PFAD}/wareneingang`)).toHaveLength(0);
    });

    it('zeigt je Lieferung Stand, Prüfer, Projekt und öffnet sie, „Zurück“ schließt sie', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('tab', { name: /^Wareneingang/ }));
        expect(adresse()).toBe('/bestellungen?tab=wareneingang');
        const eintrag = (await screen.findByRole('button', { name: /Muster Stahlhandel GmbH/ })).closest('li')!;
        expect(eintrag).toHaveTextContent('Lieferschein 4711 vom 01.12.2026 · Handlauf Musterstraße · 1 Foto');
        expect(eintrag).toHaveTextContent('Reklamation offen');
        expect(eintrag).toHaveTextContent('Max Mustermann, 01.12.2026');
        await userEvent.click(within(eintrag).getByRole('button'));
        expect(await screen.findByRole('dialog', { name: /Lieferschein 4711/ })).toBeInTheDocument();
        expect(adresse()).toBe('/bestellungen?tab=wareneingang&lieferung=71');
        await userEvent.click(screen.getByRole('button', { name: 'Browser zurück', hidden: true }));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(adresse()).toBe('/bestellungen?tab=wareneingang');
    });

    it('öffnet Reiter und Lieferung über den Link, „Schließen“ bleibt auf der Seite', async () => {
        zeige('/bestellungen?tab=wareneingang&lieferung=71');
        const fenster = await screen.findByRole('dialog', { name: /Lieferschein 4711/ });
        expect(screen.getByRole('tab', { name: /^Wareneingang/, hidden: true })).toHaveAttribute('aria-selected', 'true');
        await userEvent.click(within(fenster).getByRole('button', { name: 'Schließen' }));
        expect(adresse()).toBe('/bestellungen?tab=wareneingang');
    });

    it('übergeht eine kaputte Adresse', async () => {
        zeige('/bestellungen?tab=gibtsnicht&lieferung=-3');
        expect(await screen.findByRole('tab', { name: /^Bestellt/ })).toHaveAttribute('aria-selected', 'true');
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('zieht nach dem Klären Liste und Zahl am Reiter nach', async () => {
        zeige('/bestellungen?tab=wareneingang&lieferung=71');
        await userEvent.click(await screen.findByRole('button', { name: 'Mangel klären' }));
        const dialog = await screen.findByRole('dialog', { name: 'Mangel klären' });
        await userEvent.click(within(dialog).getByRole('radio', { name: /Nachgeliefert/ }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: /Lieferschein 4711/ })).getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(screen.getByRole('button', { name: /Muster Stahlhandel GmbH/ }).closest('li')).toHaveTextContent('Geklärt'));
        expect(await screen.findByRole('tab', { name: /^Wareneingang\s*0?$/ })).toBeInTheDocument();
    });

    it('filtert auf dem Server nach dem Stand', async () => {
        zeige('/bestellungen?tab=wareneingang');
        await screen.findByRole('button', { name: /Beispiel AG/ });
        lieferungen = () => antwort(seite([]));
        await userEvent.click(screen.getByRole('combobox', { name: 'Stand' }));
        await userEvent.click(screen.getByRole('option', { name: 'Teillieferung' }));
        expect(await screen.findByText('Keine Lieferung hat gerade diesen Stand.')).toBeInTheDocument();
        expect(aufrufe(`${PFAD}/wareneingang`).at(-1)!.searchParams.get('stand')).toBe('TEILLIEFERUNG');
    });

    it('bietet „Noch nicht kontrolliert“ nur an, wenn die Kontrolle eingeschaltet ist', async () => {
        const auswahl = async () => {
            await screen.findByRole('button', { name: /Beispiel AG/ });
            await userEvent.click(screen.getByRole('combobox', { name: 'Stand' }));
            return screen.getAllByRole('option').map(o => o.textContent);
        };
        const { unmount } = zeige('/bestellungen?tab=wareneingang');
        expect(await auswahl()).toContain('Noch nicht kontrolliert');
        unmount();
        zahl = antwort({ zuTun: 0, erweitert: false });
        zeige('/bestellungen?tab=wareneingang');
        const ohne = await auswahl();
        expect(ohne).toContain('Reklamation offen');
        expect(ohne).not.toContain('Noch nicht kontrolliert');
    });

    it('findet Lieferungen auch über die Suche der Seite', async () => {
        zeige();
        await userEvent.type(screen.getByLabelText('Bestellungen durchsuchen'), '812345');
        const treffer = await screen.findByRole('region', { name: 'Lieferungen' });
        await userEvent.click(await within(treffer).findByRole('button', { name: /Muster Stahlhandel GmbH/ }));
        expect(aufrufe(`${PFAD}/wareneingang`).at(-1)!.searchParams.get('suche')).toBe('812345');
        expect(await screen.findByRole('dialog', { name: /Lieferschein 4711/ })).toBeInTheDocument();
    });
});

describe('Wareneingang: nichts da', () => {
    it('sagt, was die Werkstatt tun muss', async () => {
        lieferungen = () => antwort(seite([]));
        zeige('/bestellungen?tab=wareneingang');
        expect(await screen.findByText('Noch keine Lieferung.')).toBeInTheDocument();
        expect(screen.getByText(/am Handy unter „Ware angekommen“/)).toBeInTheDocument();
    });

    it('erklärt die ausgeschaltete Kontrolle und führt zur Einstellung', async () => {
        lieferungen = () => antwort(seite([]));
        zahl = antwort({ zuTun: 0, erweitert: false });
        zeige('/bestellungen?tab=wareneingang');
        expect(await screen.findByText('Die Wareneingangskontrolle ist ausgeschaltet.')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'Zur Einstellung' })).toHaveAttribute('href', '/einstellungen#zeiterfassung/wareneingang');
        expect(screen.queryByText('Noch keine Lieferung.')).not.toBeInTheDocument();
    });

    it('ausgeschaltet und kein Admin: sagt, wer sie einschaltet, statt auf eine gesperrte Seite zu führen', async () => {
        auth.wert = { isAdmin: false };
        lieferungen = () => antwort(seite([]));
        zahl = antwort({ zuTun: 0, erweitert: false });
        zeige('/bestellungen?tab=wareneingang');
        expect(await screen.findByText(/Ein Admin schaltet sie unter „Einstellungen“ ein/)).toBeInTheDocument();
        expect(screen.queryByRole('link', { name: 'Zur Einstellung' })).not.toBeInTheDocument();
    });

    it('sagt bei fehlendem Recht, wer es vergibt, statt einen Fehler zu zeigen', async () => {
        zahl = antwort({ message: 'Kein Recht' }, 403);
        lieferungen = () => antwort({ message: 'Kein Recht' }, 403);
        zeige('/bestellungen?tab=wareneingang');
        expect(await screen.findByText('Dir fehlt das Recht, Lieferscheine zu sehen.')).toBeInTheDocument();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('zeigt einen Ladefehler mit „Neu laden“', async () => {
        lieferungen = () => antwort({}, 500);
        zeige('/bestellungen?tab=wareneingang');
        const fehler = await screen.findByRole('alert', { name: 'Lieferungen nicht geladen' });
        lieferungen = () => antwort(seite([IN_ORDNUNG]));
        await userEvent.click(within(fehler).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('button', { name: /Beispiel AG/ })).toBeInTheDocument();
    });
});
