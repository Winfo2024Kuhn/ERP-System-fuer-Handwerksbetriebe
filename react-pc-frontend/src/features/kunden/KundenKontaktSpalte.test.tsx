import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { KundeDetail } from '../../types';
import { KundenKontaktSpalte } from './KundenKontaktSpalte';

/** Geburtstag in der Kontaktspalte der Kundenakte. Nur Dummy-Daten. */

const KUNDE: KundeDetail = { id: 7, kundennummer: '1007', name: 'Muster GmbH', ansprechspartner: 'Max Mustermann', kundenEmails: [] };

function zeige(kunde: KundeDetail) {
    // gesperrt: keine gemerkten Rufnummern, also kein Abruf.
    render(<KundenKontaktSpalte kunde={kunde} gesperrt darfTelefon={false} />);
}

describe('KundenKontaktSpalte – Geburtstag', () => {
    it('zeigt den Geburtstag beim Ansprechpartner ohne Jahr und ohne Alter', () => {
        zeige({ ...KUNDE, geburtstag: '1980-12-17' });
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('Geburtstag: 17.12.')).toBeInTheDocument();
        expect(screen.queryByText(/1980/)).not.toBeInTheDocument();
    });

    it('zeigt nichts zum Geburtstag, wenn keiner eingetragen ist', () => {
        zeige({ ...KUNDE, geburtstag: null });
        expect(screen.queryByText(/Geburtstag/)).not.toBeInTheDocument();
    });
});
