import { fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { vi } from 'vitest';
import { ConfirmProvider } from '../../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../../components/ui/toast';
import { liesBlob } from './hochladenTestdaten';

/** Fenster mit allem, was es drumherum braucht (Meldungen, Rückfragen, Router). */
export function zeigeFenster(kind: ReactNode) {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/datei');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const router = createMemoryRouter([{ path: '*', element: <ToastProvider><ConfirmProvider>{kind}</ConfirmProvider></ToastProvider> }]);
    return render(<RouterProvider router={router} />);
}

export const pdf = (name = 'rechnung.pdf') => new File(['%PDF-1.4'], name, { type: 'application/pdf' });

export const waehle = (beschriftung: string, datei: File) => fireEvent.change(screen.getByLabelText(beschriftung), { target: { files: [datei] } });

/** Was beim Speichern an den Server ging. */
export async function gesendet(init: RequestInit | undefined) {
    const daten = init?.body as FormData;
    return { datei: daten.get('datei') as File, metadaten: JSON.parse(await liesBlob(daten.get('metadata') as Blob)) as Record<string, unknown>, daten };
}
