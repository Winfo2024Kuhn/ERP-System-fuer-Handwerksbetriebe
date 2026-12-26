import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { aufrufe, personSignatur, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

async function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    zeigeMitUmgebung(<SignaturBereich />);
    await userEvent.click(await screen.findByRole('radio', { name: 'Mitarbeiter' }));
    return mock;
}

describe('Signaturen der Mitarbeiter', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt je Benutzer, was noch fehlt', async () => {
        await zeige();
        const zeile = async (name: string) => within((await screen.findByRole('button', { name: new RegExp(`^${name}`) })).closest('li')!);
        expect((await zeile('Erika Admin')).getByText('Vollständig')).toBeInTheDocument();
        expect((await zeile('Max Mustermann')).getByText('Position fehlt')).toBeInTheDocument();
        const moritz = await zeile('Moritz Muster');
        expect(moritz.getByText('Kein Mitarbeiter zugewiesen')).toBeInTheDocument();
        expect(moritz.getByRole('link', { name: 'Mitarbeiter zuweisen für Moritz Muster' })).toHaveAttribute('href', '/benutzer');
        expect(screen.getByText('3 von 3 angezeigt')).toBeInTheDocument();
    });

    it('öffnet dieselbe Bearbeitung wie „Meine Signatur“, speichert für den Benutzer und lädt die Liste neu', async () => {
        const user = userEvent.setup();
        const mock = await zeige({ person: personSignatur({ profilId: 9, mitarbeiterZugewiesen: false }) });
        await user.click(await screen.findByRole('button', { name: /^Moritz Muster/ }));
        expect(await screen.findByRole('region', { name: 'Signatur von Moritz Muster' })).toBeInTheDocument();
        expect(await screen.findByRole('link', { name: 'Zur Benutzerverwaltung' })).toHaveAttribute('href', '/benutzer');
        await user.type(screen.getByLabelText('Position'), 'Geselle');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await screen.findByText('Signatur gespeichert.');
        expect(aufrufe(mock, '/api/email/signatures/benutzer/9', 'PUT')).toHaveLength(1);
        await user.click(screen.getByRole('button', { name: 'Zurück zur Liste' }));
        expect(await screen.findByRole('button', { name: /^Max Mustermann/ })).toBeInTheDocument();
        expect(aufrufe(mock, '/api/email/signatures/benutzer', 'GET')).toHaveLength(2);
    });

    it('fragt vor „Zurück zur Liste“ nach ungespeicherten Änderungen', async () => {
        const user = userEvent.setup();
        await zeige();
        await user.click(await screen.findByRole('button', { name: /^Max Mustermann/ }));
        await user.type(await screen.findByLabelText('Position'), 'x');
        await user.click(screen.getByRole('button', { name: 'Zurück zur Liste' }));
        await user.click(within(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.getByLabelText('Position')).toHaveValue('x');
    });

    it('leere Liste sagt, wo Benutzer angelegt werden', async () => {
        await zeige({ benutzer: [] });
        expect(await screen.findByText('Noch keine aktiven Benutzer')).toBeInTheDocument();
    });
});
