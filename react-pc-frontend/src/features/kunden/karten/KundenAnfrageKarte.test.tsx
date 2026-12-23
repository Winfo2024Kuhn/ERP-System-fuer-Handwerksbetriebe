import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { KundenAnfrageKarte } from './KundenAnfrageKarte';

describe('KundenAnfrageKarte', () => {
    it('zeigt ohne eigene Nummer die Angebotsnummer wie bisher', () => {
        render(<KundenAnfrageKarte anfrage={{ id: 1, bauvorhaben: 'Carport', anfragesnummer: 'AG-43', anfragenummer: null }} onOpen={vi.fn()} />);
        expect(screen.getByText('AG-43')).toBeInTheDocument();
    });

    it('beschriftet eigene Nummer und Angebotsnummer', () => {
        render(<KundenAnfrageKarte anfrage={{ id: 1, bauvorhaben: 'Carport', anfragesnummer: 'AG-43', anfragenummer: 'ANF-7' }} onOpen={vi.fn()} />);
        expect(screen.getByText('Anfragenummer ANF-7 · Angebotsnummer AG-43')).toBeInTheDocument();
    });
});
