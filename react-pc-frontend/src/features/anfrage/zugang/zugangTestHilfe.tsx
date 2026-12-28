import { vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { AnfrageKopf, type AnfrageKopfProps } from '../AnfrageKopf';
import type { AnfrageZugang, ZugangAdresse } from './zugangApi';

/** Gemeinsames für die Tests zum Zugang einer Anfrage. Nur Dummy-Daten (DSGVO). */

export const MAX = 'max@example.com';
export const ERIKA = 'erika@example.com';
export const frei = (email: string, gueltigBis = '2027-01-27', mailGeplantUm: string | null = null): ZugangAdresse =>
    ({ email, frei: true, gueltigBis, mailGeplantUm });
export const zu = (email: string): ZugangAdresse => ({ email, frei: false, gueltigBis: null, mailGeplantUm: null });
export const stand = (teil: Partial<AnfrageZugang> = {}): AnfrageZugang =>
    ({ sichtbar: true, bezeichnung: 'Demo', stoerung: null, zugaenge: [zu(MAX)], mailVerschickt: null, ...teil });

interface Aufruf { url: string; methode: string; body: unknown; antworte: (daten: unknown, status?: number) => void; scheitere: () => void }
export const aufrufe: Aufruf[] = [];
export const letzter = () => aufrufe[aufrufe.length - 1];

/** Jede Antwort wird im Test von Hand gegeben, damit Zwischenzustände prüfbar sind. */
export function stubZugangApi(): void {
    aufrufe.length = 0;
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => new Promise<Response>((fertig, fehler) => {
        aufrufe.push({
            url,
            methode: init?.method ?? 'GET',
            body: init?.body ? JSON.parse(init.body as string) : undefined,
            antworte: (daten, status = 200) => fertig(new Response(JSON.stringify(daten), { status })),
            scheitere: () => fehler(new TypeError('offline')),
        });
    })));
}

export function kopf(teil: Partial<AnfrageKopfProps['anfrage']> = {}, onVerlaufGeaendert?: AnfrageKopfProps['onVerlaufGeaendert']) {
    return (
        <ConfirmProvider><ToastProvider>
            <AnfrageKopf
                anfrage={{ id: 8, bauvorhaben: 'Demo-Zugang - Metallbau', betrag: 0, kundenEmails: [MAX], ...teil }}
                onBack={vi.fn()} onEdit={vi.fn()} onLoeschen={vi.fn()} onVerlaufGeaendert={onVerlaufGeaendert}
            />
        </ToastProvider></ConfirmProvider>
    );
}
