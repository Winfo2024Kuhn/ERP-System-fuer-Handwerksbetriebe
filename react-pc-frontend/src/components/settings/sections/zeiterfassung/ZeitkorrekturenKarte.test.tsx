import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MitEinstellung } from '../../testHilfen';
import { ZeitkorrekturenKarte } from './ZeitkorrekturenKarte';
import { zeiterfassungApi } from './zeiterfassungApi';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../../ui/toast', () => ({ useToast: () => toast }));

type Regel = { nachtraeglichErlaubt: boolean };
let gespeichert: Regel;
let puts: Regel[];
let putFehler: string | null;

function antwort(status: number, body: unknown) {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

beforeEach(() => {
    vi.clearAllMocks();
    gespeichert = { nachtraeglichErlaubt: false };
    puts = [];
    putFehler = null;
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        expect(String(input)).toBe('/api/settings/zeitkorrekturen');
        if (init?.method === 'PUT') {
            const body = JSON.parse(String(init.body)) as Regel;
            puts.push(body);
            if (putFehler) return antwort(400, { message: putFehler });
            gespeichert = body;
        }
        return antwort(200, gespeichert);
    }));
});

afterEach(() => vi.unstubAllGlobals());

/** Karte mit ihrem Ladeweg, wie sie der Reiter zusammensetzt. */
const Karte = (props: { onSaved?: () => void }) => (
    <MitEinstellung lade={zeiterfassungApi.ladeZeitkorrekturen}>{(einstellung) => <ZeitkorrekturenKarte einstellung={einstellung} {...props} />}</MitEinstellung>
);

describe('ZeitkorrekturenKarte', () => {
    it('steht ohne eigene Einstellung auf „Nur am selben Tag“', async () => {
        render(<Karte />);
        expect(await screen.findByRole('radio', { name: /Nur am selben Tag/ })).toBeChecked();
        expect(screen.getByRole('radio', { name: /Auch nachträglich/ })).not.toBeChecked();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
    });

    it('speichert „Auch nachträglich“', async () => {
        const onSaved = vi.fn();
        render(<Karte onSaved={onSaved} />);
        fireEvent.click(await screen.findByRole('radio', { name: /Auch nachträglich/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Regel für nachträgliche Zeiten gespeichert.'));
        expect(puts).toEqual([{ nachtraeglichErlaubt: true }]);
        expect(onSaved).toHaveBeenCalled();
    });

    it('zeigt Speicherfehler und behält die Auswahl', async () => {
        putFehler = 'Bitte wähl aus, ob nachträgliche Änderungen erlaubt sind.';
        render(<Karte />);
        fireEvent.click(await screen.findByRole('radio', { name: /Auch nachträglich/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith(putFehler));
        expect(screen.getByRole('radio', { name: /Auch nachträglich/ })).toBeChecked();
    });

    it('erklärt am Info-Knopf, für wen die Regel gilt', async () => {
        render(<Karte />);
        await screen.findByRole('radio', { name: /Nur am selben Tag/ });
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zeiten nachträglich ändern' }));
        expect(screen.getByText(/Admins sind ausgenommen/)).toBeVisible();
        expect(screen.getByText(/Stempeln am Handy läuft weiter wie bisher/)).toBeVisible();
    });

    it('bietet bei Ladefehler erneutes Laden an', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort(500, { message: 'Server nicht erreichbar.' })));
        render(<Karte />);
        expect(await screen.findByRole('button', { name: 'Neu laden' })).toBeVisible();
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Server nicht erreichbar.'));
    });
});
