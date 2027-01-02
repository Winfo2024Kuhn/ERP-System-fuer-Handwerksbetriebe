import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Beleg } from '../../../types';
import { beleg } from '../belegTestdaten';
import { KiStandHinweis } from './KiStandHinweis';

const ki = vi.hoisted(() => ({ aktiv: true }));
vi.mock('../../ki/useKiAktiv', () => ({ useKiFunktionAktiv: () => ki.aktiv }));
beforeEach(() => { ki.aktiv = true; });

const text = (teil: Partial<Beleg>) => render(<KiStandHinweis beleg={beleg(teil)} />).container.textContent;

describe('KiStandHinweis', () => {
    it('sagt, dass die KI liest oder nicht lesen konnte, ohne Technik', () => {
        expect(text({ kiAnalyseStatus: 'LAEUFT' })).toBe('Die KI liest den Beleg noch. Die Angaben erscheinen gleich von selbst.');
        expect(screen.getByRole('status')).toBeInTheDocument();
        expect(text({ kiAnalyseStatus: 'FAILED', kiFehlerText: 'Read timed out (HTTP 503)' })).toBe('Die KI konnte den Beleg nicht lesen. Trag die Angaben selbst ein.');
        expect(text({ kiAnalyseStatus: 'DONE' })).toBe('');
    });

    it('ohne KI verspricht es nichts', () => {
        ki.aktiv = false;
        for (const kiAnalyseStatus of ['PENDING', 'FAILED'] as const) expect(text({ kiAnalyseStatus })).toBe('Die KI ist aus. Trag die Angaben selbst ein.');
        expect(text({ kiAnalyseStatus: 'DONE' })).toBe('');
    });
});
