/** Kachel eines Projekt-Dokuments: benannte Aktionen, keine Sammel-Übergänge. DSGVO: Dummy-Daten. */
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { ProjektDokument } from '../../types';
import { ProjektDokumentKarte } from './ProjektDokumentKarte';

const doc = { id: 1, originalDateiname: 'Aufmass.pdf', url: '/api/dokumente/1', dokumentGruppe: 'DIVERSE_DOKUMENTE' } as ProjektDokument;

describe('ProjektDokumentKarte', () => {
    it('benennt Öffnen, Herunterladen und Löschen mit dem Dateinamen', () => {
        const aktionen = { onOpen: vi.fn(), onDownload: vi.fn(), onDelete: vi.fn() };
        const { container } = render(<ProjektDokumentKarte doc={doc} isDeleting={false} {...aktionen} />);
        fireEvent.mouseEnter(container.querySelector('.aspect-square')!);

        fireEvent.click(screen.getByRole('button', { name: 'Aufmass.pdf öffnen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Aufmass.pdf herunterladen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Aufmass.pdf löschen' }));
        expect(aktionen.onOpen).toHaveBeenCalled();
        expect(aktionen.onDownload).toHaveBeenCalled();
        expect(aktionen.onDelete).toHaveBeenCalled();
    });

    it('nutzt keinen Übergang auf alle Eigenschaften', () => {
        const { container } = render(<ProjektDokumentKarte doc={doc} isDeleting={false} onOpen={vi.fn()} onDownload={vi.fn()} onDelete={vi.fn()} />);
        expect(container.querySelector('.transition-all')).toBeNull();
    });
});
