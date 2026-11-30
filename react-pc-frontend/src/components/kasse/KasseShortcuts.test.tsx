import { beforeEach, afterEach, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor, cleanup, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { KasseShortcuts } from './KasseShortcuts';
import { ToastProvider } from '../ui/toast';

const writes: {
    path: string;
    body: Record<string, unknown>;
}[] = [];

const EINSTELLUNG = {
    mindestbestand: 0, ehegattengehaltAktiv: true, ehegattengehaltTag: 5,
    ehegattengehaltMitarbeiterId: 7, ehegattengehaltMitarbeiterName: 'Erika Musterfrau', ehegattengehaltBetrag: 603,
};
const MITARBEITER = [
    { id: 7, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true, monatslohnAktuell: 603 },
    { id: 3, vorname: 'Max', nachname: 'Mustermann', aktiv: true, monatslohnAktuell: null },
    { id: 4, vorname: 'Otto', nachname: 'Beispiel', aktiv: false, monatslohnAktuell: 900 },
];

beforeEach(() => {
    writes.length = 0;
    vi.stubGlobal('fetch', vi.fn(async (url, init) => {
        const path = String(url);
        if (init?.method)
            writes.push({ path, body: JSON.parse(init.body) });
        const body = path.endsWith('saldo') ? { saldo: 50, mindestbestand: 0 }
            : path === '/api/mitarbeiter' ? MITARBEITER
                : path.endsWith('lohn-zahlung') ? { id: 1 }
                    : EINSTELLUNG;
        return { ok: true, json: async () => body };
    }));
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

const zeichne = () => render(<MemoryRouter><ToastProvider><KasseShortcuts sachkonten={[]} onChanged={() => { }}/></ToastProvider></MemoryRouter>);
const oeffneEinstellungen = () => fireEvent.click(screen.getByTitle('Mindestbestand & Automatik einstellen'));

it('öffnet den zentralen Dialog statt einzelner Kassenaktionen', async () => {
    zeichne();
    fireEvent.click(screen.getByRole('button', { name: 'Neue Buchung', exact: true }));
    expect(screen.getByText('Geld eingenommen', { exact: true })).toBeVisible();
    expect(screen.getByText('Geld privat entnommen', { exact: true })).toBeVisible();
});

it('prüft alle Einstellungen vor dem Speichern und schickt nur die Person, keinen Betrag', async () => {
    zeichne();
    oeffneEinstellungen();
    const minimum = await screen.findByRole('textbox', { name: 'Mindestbestand (€)' });
    expect(minimum).toHaveValue('0');
    fireEvent.focus(minimum);
    expect(minimum).toHaveValue('');
    fireEvent.click(screen.getByRole('button', { name: 'Speichern', exact: true }));
    expect(writes).toHaveLength(0);
    fireEvent.change(minimum, { target: { value: '0' } });
    expect(screen.queryByRole('textbox', { name: /Monatlicher Betrag/ })).toBeNull();
    expect(screen.queryByRole('textbox', { name: 'Empfänger (Name)' })).toBeNull();
    const day = screen.getByRole('textbox', { name: 'Tag des Monats (1–28)' });
    fireEvent.change(day, { target: { value: '1,5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Speichern', exact: true }));
    expect(writes).toHaveLength(0);
    fireEvent.change(day, { target: { value: '28' } });
    fireEvent.click(screen.getByRole('button', { name: 'Speichern', exact: true }));
    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0].body).toMatchObject({ mindestbestand: 0, ehegattengehaltAktiv: true, ehegattengehaltMitarbeiterId: 7, ehegattengehaltTag: 28 });
    expect(writes[0].body).not.toHaveProperty('ehegattengehaltBetrag');
    expect(writes[0].body).not.toHaveProperty('ehegattengehaltEmpfaengerName');
});

it('zeigt den Betrag laut Mitarbeiter und sperrt eine Person ohne Monatslohn', async () => {
    zeichne();
    oeffneEinstellungen();
    expect(await screen.findByText((_, el) => el?.tagName === 'P' && /^603,00\s€ im Monat, laut Mitarbeiter$/.test(el.textContent ?? ''))).toBeVisible();
    expect(screen.getByRole('button', { name: 'Mehr zu: Wer bekommt das Gehalt?' })).toBeVisible();

    await userEvent.click(screen.getByRole('combobox', { name: 'Wer bekommt das Gehalt?' }));
    const liste = await screen.findByRole('listbox');
    expect(within(liste).queryByRole('option', { name: 'Otto Beispiel' })).toBeNull();
    await userEvent.click(within(liste).getByRole('option', { name: 'Max Mustermann' }));
    expect(screen.getByText(/Bei Max Mustermann ist kein fester Monatslohn hinterlegt/)).toBeVisible();
    expect(screen.getByRole('link', { name: 'Zu den Mitarbeitern' })).toHaveAttribute('href', '/mitarbeiter');

    fireEvent.click(screen.getByRole('button', { name: 'Speichern', exact: true }));
    expect(await screen.findByText('Ehegattengehalt: Bei Max Mustermann ist kein fester Monatslohn hinterlegt. Bitte unter Mitarbeiter → Lohn eintragen.')).toBeVisible();
    expect(writes).toHaveLength(0);
});

it('erklärt im Info-Knopf die Lohnquittung', async () => {
    zeichne();
    oeffneEinstellungen();
    await userEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Wer bekommt das Gehalt?' }));
    expect(screen.getByRole('dialog', { name: 'Wer bekommt das Gehalt?' })).toHaveTextContent('Zu jeder Zahlung legt das Programm eine Lohnquittung an.');
});

it('öffnet Ehegattengehalt aus den Kassen-Einstellungen mit Betrag und Person vom Mitarbeiter', async () => {
    zeichne();
    oeffneEinstellungen();
    await screen.findByRole('heading', { name: 'Für den Steuerberater' });
    fireEvent.click(screen.getByRole('button', { name: /Jetzt einmalig auszahlen/ }));
    const input = await screen.findByRole('textbox', { name: 'Betrag (€)' });
    await waitFor(() => expect(input).toHaveValue('603'));
    expect(screen.getByRole('textbox', { name: 'Empfänger (Name)' })).toHaveValue('Erika Musterfrau');
    fireEvent.change(input, { target: { value: '12,501' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lohn buchen' }));
    expect(writes).toHaveLength(0);
    fireEvent.change(input, { target: { value: '603,00' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lohn buchen' }));
    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0].body).toMatchObject({ betrag: 603, empfaengerName: 'Erika Musterfrau' });
    expect(await screen.findByText(/Lohnquittung zum Unterschreiben liegt am Beleg\./)).toBeVisible();
});

it('schaltet die Automatik ab und behält die gewählte Person', async () => {
    zeichne();
    oeffneEinstellungen();
    const schalter = await screen.findByRole('switch', { name: 'Jeden Monat automatisch buchen' });
    fireEvent.click(schalter);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern', exact: true }));
    await waitFor(() => expect(writes).toHaveLength(1));
    expect(writes[0].body).toMatchObject({ ehegattengehaltAktiv: false, ehegattengehaltMitarbeiterId: 7 });
});
