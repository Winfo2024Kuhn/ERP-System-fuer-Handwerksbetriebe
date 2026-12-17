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

describe('KundenKontaktSpalte – USt-IdNr. und Leitweg-ID', () => {
    it('zeigt bei einer Behörde Leitweg-ID und USt-IdNr.', () => {
        zeige({ ...KUNDE, kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06', ustIdNr: 'DE123456789' });
        expect(screen.getByText('04011000-1234512345-06')).toBeInTheDocument();
        expect(screen.getByText('DE123456789')).toBeInTheDocument();
    });

    it('sagt bei einer Firma ohne USt-IdNr., dass sie fehlt, und zeigt keine Leitweg-ID', () => {
        zeige({ ...KUNDE, kundenart: 'FIRMA', ustIdNr: null, leitwegId: '04011000-1234512345-06' });
        expect(screen.getByText('USt-IdNr.')).toBeInTheDocument();
        expect(screen.getByText('Nicht eingetragen')).toBeInTheDocument();
        expect(screen.queryByText('Leitweg-ID')).not.toBeInTheDocument();
    });

    it('zeigt bei Privatkunden keines der Felder', () => {
        zeige({ ...KUNDE, kundenart: 'PRIVAT' });
        expect(screen.queryByText('USt-IdNr.')).not.toBeInTheDocument();
        expect(screen.queryByText('Leitweg-ID')).not.toBeInTheDocument();
    });
});

describe('KundenKontaktSpalte – Behörde ohne USt-IdNr.', () => {
    it('lässt die freiwillige USt-IdNr. weg und meldet nur die fehlende Leitweg-ID', () => {
        zeige({ ...KUNDE, kundenart: 'OEFFENTLICH', ustIdNr: null, leitwegId: null });
        expect(screen.queryByText('USt-IdNr.')).not.toBeInTheDocument();
        expect(screen.getByText('Leitweg-ID')).toBeInTheDocument();
        expect(screen.getAllByText('Nicht eingetragen')).toHaveLength(1);
    });
});
