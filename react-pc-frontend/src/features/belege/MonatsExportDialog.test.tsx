import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MonatsExportDialog } from './MonatsExportDialog';

afterEach(() => vi.restoreAllMocks());

describe('MonatsExportDialog', () => {
    it('heißt nach seinem Titel, benennt Monat und Jahr und öffnet das PDF', () => {
        const oeffne = vi.spyOn(window, 'open').mockReturnValue(null);
        const onClose = vi.fn();
        render(<MonatsExportDialog offen onClose={onClose} />);
        expect(screen.getByRole('dialog', { name: 'Kassenbuch-Export (Steuerberater)' })).toBeInTheDocument();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toBeInTheDocument();
        expect(screen.getByRole('combobox', { name: 'Jahr' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'PDF erstellen' }));
        expect(String(oeffne.mock.calls[0][0])).toMatch(/^\/api\/buchhaltung\/auswertung\/monat\/pdf\?jahr=\d{4}&monat=\d{1,2}$/);
        expect(onClose).toHaveBeenCalled();
    });
});
