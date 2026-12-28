/**
 * Session Interceptor
 *
 * Patches `window.fetch` globally to detect HTTP 401 (Unauthorized) responses
 * from non-authentication endpoints. When a 401 is detected it dispatches the
 * custom DOM event `auth:session-expired` so that the SessionGuard component
 * can transparently redirect the user to the login page.
 *
 * Auth endpoints (/api/auth/*) are intentionally excluded to avoid
 * infinite redirect loops during login, logout, and the initial session check.
 *
 * Es ist die einzige Stelle, durch die jede Anfrage läuft. Deshalb vergisst sie nach
 * schreibenden E-Mail-Anfragen auch die gemerkten Verläufe (`verlaufVorrat.ts`), bevor
 * der Aufrufer weitermacht: So kann keine Seite das nach dem Senden oder Zuordnen vergessen.
 */
import { vergissNachAenderung } from '../features/email/verlaufVorrat';

let installed = false;

function isAuthEndpoint(url: string): boolean {
    try {
        const { pathname } = new URL(url, window.location.origin);
        return pathname.startsWith('/api/auth/');
    } catch {
        return url.includes('/api/auth/');
    }
}

export function installSessionInterceptor(): void {
    if (installed) return;
    installed = true;

    const originalFetch = window.fetch.bind(window);

    window.fetch = async function (
        input: RequestInfo | URL,
        init?: RequestInit,
    ): Promise<Response> {
        const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
        let response: Response;
        try {
            response = await originalFetch(input, init);
        } finally {
            // Auch bei abgebrochener Verbindung: Der Server kann die Änderung schon gespeichert haben.
            vergissNachAenderung(new URL(url, window.location.origin).pathname,
                init?.method ?? (input instanceof Request ? input.method : 'GET'));
        }

        // Only treat 401 (Unauthorized) as session expired.
        // 403 (Forbidden) can be a legitimate permission denial (e.g. Abteilung check)
        // and should NOT trigger a session-expired redirect.
        if (response.status === 401) {
            if (!isAuthEndpoint(url)) {
                window.dispatchEvent(new CustomEvent('auth:session-expired'));
            }
        }

        return response;
    };
}
