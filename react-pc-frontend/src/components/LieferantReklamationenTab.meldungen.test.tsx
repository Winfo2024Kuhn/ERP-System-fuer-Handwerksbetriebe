import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { LieferantReklamationenTab } from './LieferantReklamationenTab';
import { ConfirmProvider } from './ui/confirm-dialog';
import { ToastProvider } from './ui/toast';

/** Der Server lehnt manche Änderung ab und sagt, warum. Der Satz muss ankommen, die Reklamation stehen bleiben. */

const REKLAMATION = {
    id: 4, lieferantId: 7, lieferantName: 'Muster Stahlhandel GmbH', erstellerName: 'Max Mustermann', erstelltAm: '2026-12-01T10:15:00',
    beschreibung: 'Zwei Rohre fehlen.', status: 'OFFEN', bilder: [],
};
const antwort = (body: unknown, status = 200) => ({ ok: status < 300, status, json: async () => body }) as Response;
let schreiben: () => Response;
let abfragen: number;
let reklamation: object;

beforeEach(() => {
    abfragen = 0;
    reklamation = REKLAMATION;
    vi.stubGlobal('fetch', vi.fn(async (_url: RequestInfo | URL, init?: RequestInit) => {
        if (init?.method) return schreiben();
        abfragen++;
        return antwort([reklamation]);
    }));
});

const zeige = async () => {
    render(<MemoryRouter><ToastProvider><ConfirmProvider><LieferantReklamationenTab lieferantId={7} /></ConfirmProvider></ToastProvider></MemoryRouter>);
    await screen.findByText('Zwei Rohre fehlen.');
};
const loesche = async () => {
    await userEvent.click(screen.getByTitle('Reklamation löschen'));
    await userEvent.click(await screen.findByRole('button', { name: 'Löschen' }));
};
const schliesseAb = async () => {
    await userEvent.click(screen.getByRole('button', { name: 'Abschließen' }));
    await userEvent.click((await screen.findAllByRole('button', { name: 'Abschließen' })).at(-1)!);
};

describe('Reklamation aus dem Wareneingang', () => {
    it('hat keinen Löschknopf und sagt, was stattdessen geht', async () => {
        reklamation = { ...REKLAMATION, ausWareneingang: true };
        await zeige();
        expect(screen.queryByTitle('Reklamation löschen')).not.toBeInTheDocument();
        expect(screen.getByText('Gehört zum Wareneingang und bleibt als Nachweis stehen. Ist die Sache erledigt, schließ sie ab.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Abschließen' })).toBeEnabled();
    });

    it('fordert nach dem Abschließen nicht mehr dazu auf', async () => {
        reklamation = { ...REKLAMATION, ausWareneingang: true, status: 'ABGESCHLOSSEN' };
        await zeige();
        expect(screen.getByText('Gehört zum Wareneingang und bleibt als Nachweis stehen.')).toBeInTheDocument();
    });

    it('sonst bleibt der Löschknopf', async () => {
        await zeige();
        expect(screen.getByTitle('Reklamation löschen')).toBeInTheDocument();
        expect(screen.queryByText(/Gehört zum Wareneingang/)).not.toBeInTheDocument();
    });
});

describe('Reklamationen beim Lieferanten: abgelehnte Änderungen', () => {
    it.each([
        ['Löschen', loesche, 'Diese Reklamation gehört zu einer Wareneingangskontrolle und bleibt als Nachweis stehen.', 'Reklamation konnte nicht gelöscht werden.'],
        ['Abschließen', schliesseAb, 'Diese Reklamation wurde durch eine neue ersetzt.', 'Status konnte nicht gespeichert werden.'],
    ] as const)('%s: zeigt den Satz des Servers, sonst den eigenen, und lässt alles stehen', async (_name, tue, satz, ersatz) => {
        await zeige();
        schreiben = () => antwort({ message: satz }, 409);
        await tue();
        expect(await screen.findByText(satz)).toBeInTheDocument();
        expect(screen.getByText('Zwei Rohre fehlen.')).toBeInTheDocument();
        expect(abfragen).toBe(1);
        schreiben = () => antwort({}, 500);
        await tue();
        expect(await screen.findByText(ersatz)).toBeInTheDocument();
    });
});
