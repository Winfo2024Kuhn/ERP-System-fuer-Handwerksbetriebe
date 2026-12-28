import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { aufrufe, stubbeAbwesenheit, vorgaben, zeigeMitUmgebung, type AbwesenheitStub } from './abwesenheitTestdaten';
import { AbwesenheitBereich } from './AbwesenheitBereich';

const user = userEvent.setup();
const zeige = (stub: AbwesenheitStub = {}) => {
    const mock = stubbeAbwesenheit(stub);
    zeigeMitUmgebung(<AbwesenheitBereich vorbelegung={null} />);
    return mock;
};

describe('AbwesenheitBereich', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('Mitarbeiter ohne allgemeines Postfach sehen nur ihre eigene, ohne Auswahl', async () => {
        const mock = zeige();
        expect(await screen.findByRole('heading', { name: 'Meine Abwesenheit' })).toBeInTheDocument();
        await waitFor(() => expect(aufrufe(mock, '/api/email/abwesenheit/betrieb/vorgaben')).toHaveLength(1));
        expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
        expect(aufrufe(mock, '/api/email/abwesenheit/benutzer')).toHaveLength(0);
    });

    it('mit allgemeinem Postfach kommt „Allgemeine Postfächer“ dazu', async () => {
        zeige({ vorgaben: vorgaben({ allePostfaecherErlaubt: false }) });
        await user.click(await screen.findByRole('radio', { name: 'Allgemeine Postfächer' }));
        expect(await screen.findByRole('heading', { name: 'Allgemeine Postfächer' })).toBeInTheDocument();
        expect(screen.queryByRole('radio', { name: 'Alle Benutzer' })).not.toBeInTheDocument();
    });

    it('Admin: Liste mit Stand je Benutzer, Suche beim Server, Klick öffnet und Zurück führt zur Liste', async () => {
        const mock = zeige({ admin: true });
        await user.click(await screen.findByRole('radio', { name: 'Alle Benutzer' }));
        expect(await screen.findByText('Antwortet gerade, bis 10.01.2099')).toBeInTheDocument();
        expect(screen.getByText('Geplant ab 23.12.2099')).toBeInTheDocument();
        expect(screen.getByText('Kein Postfach')).toBeInTheDocument();

        await user.type(screen.getByRole('searchbox', { name: 'Benutzer suchen' }), 'max');
        // Auf die Anfrage warten: Die alte Liste verschwindet schon, bevor die neue Anfrage rausgeht.
        await waitFor(() => expect(String(aufrufe(mock, '/api/email/abwesenheit/benutzer').at(-1)?.[0])).toContain('suche=max'), { timeout: 2000 });
        await waitFor(() => expect(screen.queryByText('Kein Postfach')).not.toBeInTheDocument());

        await user.click(await screen.findByRole('button', { name: 'Max Mustermann: Abwesenheit öffnen' }));
        expect(await screen.findByRole('heading', { name: 'Abwesenheit von Max Mustermann' })).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Zurück zur Liste' }));
        expect(await screen.findByRole('searchbox', { name: 'Benutzer suchen' })).toHaveValue('max');
    });
});
