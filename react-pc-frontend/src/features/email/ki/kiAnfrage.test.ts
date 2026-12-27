import { afterEach, describe, expect, it, vi } from 'vitest';
import { frageMailKi } from './kiAnfrage';

const antworte = (body: string | null, status: number) =>
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(body, { status })));
afterEach(() => vi.unstubAllGlobals());

describe('frageMailKi', () => {
    it.each([
        [400, 'Die Stichworte sind zu lang. Bitte kürzen.'],
        [503, 'Die Funktion ist ausgeschaltet. Ein Admin kann sie einschalten.'],
    ])('gibt die Meldung des Servers bei HTTP %i weiter', async (status, message) => {
        antworte(JSON.stringify({ message }), status);
        expect(await frageMailKi('/api/email/ki-antworten', {})).toEqual({ status: 'abgelehnt', meldung: message });
    });

    it.each([
        [503, null], [503, '<html>Service Unavailable</html>'], [503, '{"message":"  "}'],
        // Bei anderen Fehlern ist die Meldung nicht für den Nutzer gedacht.
        [500, '{"message":"NullPointerException"}'],
    ])('wirft bei HTTP %i ohne Meldung für den Nutzer (%s)', async (status, body) => {
        antworte(body, status);
        await expect(frageMailKi('/api/email/beautify', {})).rejects.toThrow(`HTTP ${status}`);
    });
});
