import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { FehlendeLohnabrechnungen } from './FehlendeLohnabrechnungen';
import type { FehlendeLohnabrechnung } from './erfolgsanalyseTypen';

const MAERZ: FehlendeLohnabrechnung = { mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', jahr: 2026, monat: 3 };

type Aufruf = { url: string; methode: string };
let aufrufe: Aufruf[];
let fehlschlag: boolean;
let deleteScheitert: boolean;

beforeEach(() => {
    aufrufe = [];
    fehlschlag = false;
    deleteScheitert = false;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, methode: init?.method ?? 'GET' });
        if (url === '/api/mitarbeiter') {
            return Promise.resolve(new Response(JSON.stringify([{ id: 4, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]), { status: 200 }));
        }
        if (fehlschlag || (deleteScheitert && init?.method === 'DELETE')) return Promise.resolve(new Response(JSON.stringify({ message: 'Der Server ist gerade nicht erreichbar.' }), { status: 500 }));
        return Promise.resolve(new Response(init?.method === 'POST' ? '{}' : null, { status: init?.method === 'POST' ? 201 : 204 }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

function zeichne(eintraege: FehlendeLohnabrechnung[] | null, keineImJahr: boolean | null = false, darfAendern = true) {
    const onGeaendert = vi.fn();
    const ergebnis = render(
        <ToastProvider>
            <FehlendeLohnabrechnungen eintraege={eintraege} keineImJahr={keineImJahr} jahr={2026} darfAendern={darfAendern} onGeaendert={onGeaendert} />
        </ToastProvider>,
    );
    return { ...ergebnis, onGeaendert };
}

const hinweis = () => screen.getByRole('region', { name: /Lohnabrechnung/ });
const zeilen = () => within(hinweis()).queryAllByRole('listitem');
const NACHTRAGEN_MAERZ = 'Lohn für Max Mustermann, März 2026 nachtragen';
const KEIN_LOHN_MAERZ = 'Für Max Mustermann im März 2026 keinen Lohn erwarten';

describe('FehlendeLohnabrechnungen', () => {
    it('zeigt nichts, wenn nichts fehlt oder der Benutzer keine Löhne sehen darf', () => {
        const leer = zeichne([]);
        expect(screen.queryByText(/Lohnabrechnung/)).toBeNull();
        leer.unmount();
        zeichne(null, null);
        expect(screen.queryByText(/Lohnabrechnung/)).toBeNull();
    });

    it('nennt Anzahl und Einträge und erklärt per Info-Knopf', async () => {
        zeichne([MAERZ]);
        expect(hinweis()).toHaveTextContent('Es fehlt 1 Lohnabrechnung. „Bleibt übrig“ ist dadurch zu hoch.');
        expect(zeilen()).toHaveLength(1);
        expect(zeilen()[0]).toHaveTextContent('März 2026 · Max Mustermann');
        expect(within(zeilen()[0]).getByRole('button', { name: NACHTRAGEN_MAERZ })).toHaveTextContent('Nachtragen');
        expect(within(zeilen()[0]).getByRole('button', { name: KEIN_LOHN_MAERZ })).toHaveTextContent('Kein Lohn in diesem Monat');

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Fehlende Lohnabrechnungen' }));
        expect(await screen.findByText(/ab seinem Eintritt für jeden abgelaufenen Monat eine Lohnabrechnung mit Bruttolohn erwartet/)).toBeVisible();
        expect(screen.getByText(/„Kein Lohn in diesem Monat“ nimmt den Eintrag aus der Liste, zum Beispiel bei unbezahltem Urlaub/)).toBeVisible();
        expect(screen.getByText(/Fehlt bei einem Mitarbeiter das Eintrittsdatum, wird er ab Januar erwartet\. Trag das Eintrittsdatum beim Mitarbeiter ein, dann verschwinden die Monate davor\. Der Inhaber wird nicht erwartet\./)).toBeVisible();
    });

    it('listet ohne Admin-Recht nur auf, was fehlt, und sagt, wer nachträgt', async () => {
        zeichne([MAERZ], false, false);
        expect(zeilen()[0]).toHaveTextContent('März 2026 · Max Mustermann');
        expect(within(zeilen()[0]).queryByRole('button')).toBeNull();
        expect(screen.getByText('Lohnabrechnungen nachtragen können nur Admins.')).toBeVisible();

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Fehlende Lohnabrechnungen' }));
        expect(await screen.findByText(/Solange eine Abrechnung fehlt, fehlt dieser Lohn in den Ausgaben/)).toBeVisible();
        expect(screen.queryByText(/Mit „Nachtragen“ trägst du/)).toBeNull();
        expect(screen.queryByText(/Trag das Eintrittsdatum/)).toBeNull();
    });

    it('bietet ohne Admin-Recht auch bei einem Jahr ganz ohne Abrechnungen kein Nachtragen an', () => {
        zeichne([], true, false);
        expect(hinweis()).toHaveTextContent('Für 2026 sind keine Lohnabrechnungen hinterlegt.');
        expect(within(hinweis()).queryByRole('button')).toBeNull();
        expect(screen.getByText('Lohnabrechnungen nachtragen können nur Admins.')).toBeVisible();
    });

    it('zeigt bei vielen Einträgen erst fünf und klappt den Rest auf', async () => {
        const viele = Array.from({ length: 40 }, (_, i) => ({ ...MAERZ, mitarbeiterId: i + 1, monat: 1 + (i % 11) }));
        zeichne(viele);
        expect(hinweis()).toHaveTextContent('Es fehlen 40 Lohnabrechnungen.');
        expect(zeilen()).toHaveLength(5);
        const knopf = screen.getByRole('button', { name: 'Alle 40 anzeigen' });
        expect(knopf).toHaveAttribute('aria-expanded', 'false');

        await userEvent.click(knopf);
        expect(zeilen()).toHaveLength(40);
        expect(screen.getByRole('button', { name: 'Weniger anzeigen' })).toHaveAttribute('aria-expanded', 'true');
    });

    it('vermerkt „Kein Lohn“ ohne Rückfrage und macht es per Toast rückgängig', async () => {
        const { onGeaendert } = zeichne([MAERZ, { ...MAERZ, monat: 4 }]);
        await userEvent.click(within(zeilen()[0]).getByRole('button', { name: KEIN_LOHN_MAERZ }));

        expect(zeilen()).toHaveLength(1);
        expect(await screen.findByText('Für Max Mustermann wird im März 2026 kein Lohn erwartet.')).toBeVisible();
        expect(aufrufe).toContainEqual({ url: '/api/lohnabrechnungen/kein-lohn', methode: 'PUT' });
        await waitFor(() => expect(onGeaendert).toHaveBeenCalledTimes(1));

        await userEvent.click(screen.getByRole('button', { name: 'Rückgängig' }));
        await waitFor(() => expect(zeilen()).toHaveLength(2));
        expect(aufrufe).toContainEqual({ url: '/api/lohnabrechnungen/kein-lohn?mitarbeiterId=4&jahr=2026&monat=3', methode: 'DELETE' });
        await waitFor(() => expect(onGeaendert).toHaveBeenCalledTimes(2));
    });

    it('holt die Zeile zurück, wenn der Vermerk scheitert', async () => {
        fehlschlag = true;
        zeichne([MAERZ]);
        await userEvent.click(within(zeilen()[0]).getByRole('button', { name: KEIN_LOHN_MAERZ }));
        expect(await screen.findByText('Der Server ist gerade nicht erreichbar.')).toBeVisible();
        expect(zeilen()).toHaveLength(1);
    });

    it('lässt die Zeile weg und meldet den Fehler, wenn „Rückgängig“ scheitert', async () => {
        deleteScheitert = true;
        const { onGeaendert } = zeichne([MAERZ]);
        await userEvent.click(within(zeilen()[0]).getByRole('button', { name: KEIN_LOHN_MAERZ }));
        await userEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));

        expect(await screen.findByText('Der Server ist gerade nicht erreichbar.')).toBeVisible();
        expect(screen.queryByRole('region', { name: /Lohnabrechnung/ })).toBeNull();
        expect(onGeaendert).toHaveBeenCalledTimes(1);
    });

    it('trägt aus der Zeile mit festem Mitarbeiter und Monat nach und lädt danach neu', async () => {
        const { onGeaendert } = zeichne([MAERZ]);
        await userEvent.click(within(zeilen()[0]).getByRole('button', { name: NACHTRAGEN_MAERZ }));
        const dialog = screen.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
        expect(within(dialog).getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Max Mustermann');
        expect(within(dialog).getByRole('combobox', { name: 'Monat' })).toHaveTextContent('März');
        expect(within(dialog).getByRole('combobox', { name: 'Monat' })).toBeDisabled();

        await userEvent.type(within(dialog).getByRole('textbox', { name: 'Bruttolohn in €' }), '2.879,80');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Lohnabrechnung speichern' }));
        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, März 2026 gespeichert.')).toBeVisible();
        expect(onGeaendert).toHaveBeenCalledTimes(1);
    });

    it('bietet bei einem Jahr ganz ohne Abrechnungen das freie Nachtragen an', async () => {
        zeichne([], true);
        expect(hinweis()).toHaveTextContent('Für 2026 sind keine Lohnabrechnungen hinterlegt. Die Löhne fehlen in den Ausgaben, „Bleibt übrig“ ist dadurch zu hoch.');
        await userEvent.click(screen.getByRole('button', { name: 'Lohnabrechnung nachtragen' }));
        const dialog = screen.getByRole('dialog', { name: 'Lohnabrechnung nachtragen' });
        await waitFor(() => expect(within(dialog).getByRole('combobox', { name: 'Mitarbeiter' })).toBeEnabled());
        expect(within(dialog).getByRole('combobox', { name: 'Monat' })).toBeEnabled();
        expect(within(dialog).getByRole('combobox', { name: 'Jahr' })).toBeDisabled();
    });
});
