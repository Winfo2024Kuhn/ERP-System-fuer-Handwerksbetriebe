import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { ToastProvider } from '../../ui/toast';
import { aenderungsLage } from './offeneAenderungen';
import { useOffeneAenderungen } from './useOffeneAenderungen';

const DOKUMENT = { id: 1 } as AusgangsGeschaeftsDokument;

describe('aenderungsLage', () => {
    it.each([
        [{ geaendert: false, festgeschrieben: false, nurLesen: false }, 'gespeichert'],
        [{ geaendert: true, festgeschrieben: false, nurLesen: false }, 'offen'],
        [{ geaendert: true, festgeschrieben: false, nurLesen: true }, 'nichtSpeicherbar'],
        [{ geaendert: true, festgeschrieben: true, nurLesen: false }, 'gespeichert'],
        [{ geaendert: true, festgeschrieben: true, nurLesen: true }, 'gespeichert'],
    ] as const)('%o ergibt %s', (eingabe, erwartet) => {
        expect(aenderungsLage(eingabe)).toBe(erwartet);
    });
});

describe('sichern', () => {
    function hook(lage: Partial<Parameters<typeof useOffeneAenderungen>[0]>, antwort: AusgangsGeschaeftsDokument | null = DOKUMENT) {
        const speichern = vi.fn(() => Promise.resolve(antwort));
        const { result } = renderHook(
            () => useOffeneAenderungen({ geaendert: false, festgeschrieben: false, nurLesen: false, speichern, ...lage }),
            { wrapper: ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider> },
        );
        return { speichern, sichern: result.current.sichern };
    }

    it('speichert nur, wenn etwas offen ist oder es verlangt wird', async () => {
        const { speichern, sichern } = hook({});
        expect(await sichern()).toEqual({ ok: true, dokument: null });
        expect(speichern).not.toHaveBeenCalled();
        expect(await sichern(true)).toEqual({ ok: true, dokument: DOKUMENT });
    });

    it('ist bei festgeschriebenen Dokumenten fertig, ohne zu speichern', async () => {
        const { speichern, sichern } = hook({ geaendert: true, festgeschrieben: true });
        expect(await sichern(true)).toEqual({ ok: true, dokument: null });
        expect(speichern).not.toHaveBeenCalled();
    });

    it('gibt einen Speicherfehler weiter', async () => {
        expect(await hook({ geaendert: true }, null).sichern()).toEqual({ ok: false });
    });

    it('sagt, warum sich Änderungen gerade nicht speichern lassen', async () => {
        const { speichern, sichern } = hook({ geaendert: true, nurLesen: true });
        await act(async () => { expect(await sichern()).toEqual({ ok: false }); });
        expect(speichern).not.toHaveBeenCalled();
        expect(await screen.findByText(/^Deine letzten Änderungen sind nicht gespeichert/)).toBeInTheDocument();
    });
});
