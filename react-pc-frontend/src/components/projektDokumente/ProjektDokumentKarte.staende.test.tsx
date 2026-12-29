/** „Frühere Stände“ an der Kachel und Aktionen mit der Tastatur. DSGVO: Dummy-Daten. */
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ProjektDokument } from '../../types';
import { ProjektDokumentKarte } from './ProjektDokumentKarte';

const excel = { id: 1, originalDateiname: 'Kalkulation.xlsx', gespeicherterDateiname: 'abc.xlsx', url: '/api/dokumente/abc.xlsx', dokumentGruppe: 'DIVERSE_DOKUMENTE', staendeMoeglich: true } as ProjektDokument;
const zeige = (doc: ProjektDokument, onStaende = vi.fn(), onOpen = vi.fn()) => {
    render(<ProjektDokumentKarte doc={doc} isDeleting={false} onOpen={onOpen} onDownload={vi.fn()} onDelete={vi.fn()} onStaende={onStaende} />);
    return { onStaende, onOpen };
};

describe('ProjektDokumentKarte – frühere Stände', () => {
    it('zeigt den Knopf nur, wo Stände möglich sind, und öffnet dabei nicht die Datei', () => {
        const { onStaende, onOpen } = zeige(excel);
        const knopf = screen.getByRole('button', { name: 'Kalkulation.xlsx: Frühere Stände' });
        expect(knopf).toHaveAttribute('title', 'Frühere Stände');
        fireEvent.click(knopf);
        expect(onStaende).toHaveBeenCalledTimes(1);
        expect(onOpen).not.toHaveBeenCalled();
    });

    it('zeigt ohne passende Dateiart keinen Knopf', () => {
        zeige({ ...excel, staendeMoeglich: false });
        expect(screen.queryByRole('button', { name: /Frühere Stände/ })).toBeNull();
    });

    it('kennzeichnet eingeschaltete Stände ohne Überfahren', () => {
        zeige({ ...excel, staendeAktiv: true });
        expect(screen.getByText('Stände an')).toBeInTheDocument();
    });

    it('ausgeschaltet ohne Kennzeichen', () => {
        zeige(excel);
        expect(screen.queryByText('Stände an')).toBeNull();
    });

    it('Aktionen sind ohne Maus da und per Tastatur erreichbar', () => {
        zeige(excel);
        for (const name of ['Kalkulation.xlsx öffnen', 'Kalkulation.xlsx herunterladen', 'Kalkulation.xlsx: Frühere Stände', 'Kalkulation.xlsx löschen']) {
            const knopf = screen.getByRole('button', { name });
            knopf.focus();
            expect(knopf).toHaveFocus();
        }
    });
});
