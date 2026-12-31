import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { json, klar, stubbeKasse, zeige, type Anfrage } from '../../features/kasse/kasseTestdaten';
import { KasseEinstellungenDialog } from './KasseEinstellungenDialog';

const EINSTELLUNG = {
    mindestbestand: 0, ehegattengehaltAktiv: true, ehegattengehaltTag: 5, ehegattengehaltZahlweg: 'BAR',
    ehegattengehaltMitarbeiterId: 7, ehegattengehaltMitarbeiterName: 'Erika Mustermann', ehegattengehaltBetrag: 603,
};
const MITARBEITER = [
    { id: 7, vorname: 'Erika', nachname: 'Mustermann', aktiv: true, monatslohnAktuell: 603 },
    { id: 3, vorname: 'Max', nachname: 'Mustermann', aktiv: true, monatslohnAktuell: null },
];

let anfragen: Anfrage[];
const onSaved = vi.fn();
const geschrieben = () => anfragen.filter((a) => a.methode === 'PUT');
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
function oeffne(antwort: (a: Anfrage) => unknown = () => undefined) {
    anfragen = stubbeKasse((a) => antwort(a) ?? (a.pfad === '/api/mitarbeiter' ? MITARBEITER : a.pfad.endsWith('/einstellung') ? EINSTELLUNG : undefined));
    zeige(<KasseEinstellungenDialog sachkonten={[]} onClose={vi.fn()} onSaved={onSaved} />);
}

beforeEach(() => onSaved.mockClear());
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

it('nennt neben dem gesperrten Knopf, was noch nicht stimmt, und schickt nur die Person, keinen Betrag', async () => {
    oeffne();
    const minimum = await screen.findByRole('textbox', { name: 'Mindestbestand (€)' });
    fireEvent.change(minimum, { target: { value: '' } });
    expect(speichern()).toBeDisabled();
    expect(speichern()).toHaveAccessibleDescription(/Mindestbestand/);
    fireEvent.change(minimum, { target: { value: '50' } });
    const tag = screen.getByRole('textbox', { name: 'Tag des Monats (1–28)' });
    fireEvent.change(tag, { target: { value: '29' } });
    expect(speichern()).toBeDisabled();
    fireEvent.change(tag, { target: { value: '28' } });
    fireEvent.click(speichern());
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(geschrieben()[0].inhalt).toMatchObject({ mindestbestand: 50, ehegattengehaltAktiv: true, ehegattengehaltMitarbeiterId: 7, ehegattengehaltTag: 28, ehegattengehaltZahlweg: 'BAR' });
    expect(geschrieben()[0].inhalt).not.toHaveProperty('ehegattengehaltBetrag');
});

it('stellt den Zahlweg auf Überweisung um', async () => {
    oeffne();
    fireEvent.click(await screen.findByRole('radio', { name: /Überweisung/ }));
    fireEvent.click(speichern());
    await waitFor(() => expect(geschrieben()).toHaveLength(1));
    expect(geschrieben()[0].inhalt).toMatchObject({ ehegattengehaltZahlweg: 'UEBERWEISUNG' });
});

it('zeigt den Betrag laut Mitarbeiter und sperrt eine Person ohne Monatslohn', async () => {
    oeffne();
    await waitFor(() => expect(klar(screen.getByRole('dialog').textContent)).toContain('603,00 € im Monat, laut Mitarbeiter'));
    await userEvent.click(screen.getByRole('combobox', { name: 'Wer bekommt das Gehalt?' }));
    await userEvent.click(within(await screen.findByRole('listbox')).getByRole('option', { name: 'Max Mustermann' }));
    expect(screen.getByRole('link', { name: 'Zu den Mitarbeitern' })).toHaveAttribute('href', '/mitarbeiter');
    expect(speichern()).toBeDisabled();
});

it('verspricht nirgends, dass das Gehalt von selbst gebucht wird', async () => {
    oeffne();
    await screen.findByRole('switch', { name: 'Jeden Monat an das Gehalt erinnern' });
    expect(screen.getByRole('dialog').textContent).not.toMatch(/automatisch/i);
    await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ehegattengehalt' }));
    expect(screen.getByRole('dialog', { name: 'Ehegattengehalt' })).toHaveTextContent('Gebucht wird erst, wenn du bestätigst');
});

it('schaltet die Erinnerung ab und behält die gewählte Person', async () => {
    oeffne();
    fireEvent.click(await screen.findByRole('switch', { name: 'Jeden Monat an das Gehalt erinnern' }));
    fireEvent.click(speichern());
    await waitFor(() => expect(geschrieben()).toHaveLength(1));
    expect(geschrieben()[0].inhalt).toMatchObject({ ehegattengehaltAktiv: false, ehegattengehaltMitarbeiterId: 7 });
});

it('zeigt bei einem Ladefehler keine erfundenen Werte zum Speichern', async () => {
    oeffne((a) => a.pfad.endsWith('/einstellung') ? json({ message: 'Kaputt.' }, 500) : undefined);
    expect(await screen.findByRole('button', { name: 'Erneut versuchen' })).toBeVisible();
    expect(screen.queryByRole('textbox', { name: 'Mindestbestand (€)' })).toBeNull();
    expect(speichern()).toBeDisabled();
});
