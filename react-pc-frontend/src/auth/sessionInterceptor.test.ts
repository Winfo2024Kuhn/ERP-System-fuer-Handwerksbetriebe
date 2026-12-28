import { beforeAll, describe, expect, it, vi } from 'vitest';
import { gemerkterVerlauf, holeVerlauf } from '../features/email/verlaufVorrat';
import { installSessionInterceptor } from './sessionInterceptor';

const server = vi.fn<(input: RequestInfo | URL, init?: RequestInit) => Promise<Response>>();
const verlauf = () => new Response(JSON.stringify({ rootEmailId: 7, focusedEmailId: 7, emails: [] }));

/** Der Abfänger lässt sich nur einmal einsetzen; dahinter antwortet der austauschbare Server. */
beforeAll(() => { window.fetch = server as typeof fetch; installSessionInterceptor(); });
const merke = async () => { server.mockResolvedValueOnce(verlauf()); await holeVerlauf(7); expect(gemerkterVerlauf(7)).not.toBeNull(); };

describe('sessionInterceptor und gemerkte Mail-Verläufe', () => {
    it('leert den Vorrat bei 401 und meldet die abgelaufene Sitzung', async () => {
        await merke();
        const abgelaufen = vi.fn();
        window.addEventListener('auth:session-expired', abgelaufen, { once: true });
        server.mockResolvedValueOnce(new Response('', { status: 401 }));
        await fetch('/api/emails/inbox');
        expect(abgelaufen).toHaveBeenCalledTimes(1);
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('leert den Vorrat nach dem Senden, bevor der Aufrufer weitermacht, auch wenn die Verbindung abbricht', async () => {
        await merke();
        server.mockResolvedValueOnce(new Response('{}'));
        await fetch('/api/emails/7/reply', { method: 'POST' });
        expect(gemerkterVerlauf(7)).toBeNull();

        await merke();
        server.mockRejectedValueOnce(new TypeError('offline'));
        await expect(fetch(new Request('http://localhost/api/emails/send', { method: 'POST' }))).rejects.toThrow('offline');
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('behält ihn beim Lesen und beim Markieren als gelesen', async () => {
        await merke();
        server.mockImplementation(() => Promise.resolve(new Response('{}')));
        await fetch('/api/emails/7');
        await fetch('/api/emails/7/mark-read', { method: 'POST' });
        expect(gemerkterVerlauf(7)).not.toBeNull();
    });
});
