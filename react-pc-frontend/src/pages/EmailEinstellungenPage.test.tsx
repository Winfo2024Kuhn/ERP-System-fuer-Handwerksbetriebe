import { screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { stubbeAbwesenheit, zeigeMitUmgebung } from '../features/email/abwesenheit/abwesenheitTestdaten';
import EmailEinstellungenPage from './EmailEinstellungenPage';

/** Eigene Seite für Signaturen und Abwesenheit. Nur Dummy-Daten (DSGVO). */
describe('EmailEinstellungenPage', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt Kopf mit Kategorie und beide Reiter der E-Mail-Einstellungen', async () => {
        stubbeAbwesenheit();
        zeigeMitUmgebung(<EmailEinstellungenPage />, '/?reiter=abwesenheit');
        expect(screen.getByRole('heading', { level: 1, name: 'E-Mail-Einstellungen' })).toBeInTheDocument();
        expect(screen.getByText('Kommunikation')).toBeInTheDocument();
        expect(screen.getByRole('tab', { name: 'Signaturen' })).toHaveAttribute('aria-selected', 'false');
        expect(screen.getByRole('tab', { name: 'Abwesenheit' })).toHaveAttribute('aria-selected', 'true');
        expect(await screen.findByRole('heading', { name: 'Meine Abwesenheit' })).toBeInTheDocument();
    });
});
