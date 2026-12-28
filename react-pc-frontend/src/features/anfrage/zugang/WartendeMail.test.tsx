import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AnfrageKopfProps } from '../AnfrageKopf';
import { ERIKA, MAX, aufrufe, frei, kopf, letzter, stand, stubZugangApi, zu } from './zugangTestHilfe';

/** Mail, die erst einige Minuten nach dem Freigeben rausgeht: Meldung, Hinweis im Kopf, stilles Nachsehen. */

const MINUTE = 60_000;
const JETZT = new Date(2026, 11, 28, 19, 30);
/** Ortszeit als Zeitpunkt mit Zeitzone, wie ihn der Server schickt. */
const um = (stunde: number, minute: number) => new Date(2026, 11, 28, stunde, minute).toISOString();
const wartet = (zeit = um(19, 35), email = MAX) => frei(email, '2027-01-27', zeit);

beforeEach(() => {
    stubZugangApi();
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'], now: JETZT });
});
afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
});

const ruhe = () => act(async () => { for (let i = 0; i < 3; i++) await new Promise(fertig => setImmediate(fertig)); });
const vergehen = async (ms: number) => { await act(() => vi.advanceTimersByTimeAsync(ms)); await ruhe(); };
const antworte = async (daten: unknown, status?: number) => { letzter().antworte(daten, status); await ruhe(); };
async function zeige(daten: unknown, geaendert?: AnfrageKopfProps['onVerlaufGeaendert']) {
    const ansicht = render(kopf({}, geaendert));
    await antworte(daten);
    return ansicht;
}
const klick = (name: string) => fireEvent.click(screen.getByRole('button', { name }));
const klickImDialog = (name: string) => fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name }));

describe('Wartende Mail: Meldung und Hinweis', () => {
    it('sagt nach dem Freigeben, um wie viel Uhr die Mail rausgeht, und zeigt es in der Zeile', async () => {
        const geaendert = vi.fn();
        await zeige(stand(), geaendert);
        klick('Demo freigeben');
        klickImDialog('Demo freigeben');
        await antworte(stand({ zugaenge: [wartet()] }));
        expect(screen.getByText(`Demo für ${MAX} freigegeben bis 27.01.2027. Die Mail geht um 19:35 Uhr raus.`)).toBeInTheDocument();
        expect(screen.getByText('Mail geht um 19:35 Uhr raus')).toBeInTheDocument();
        expect(geaendert).toHaveBeenCalledExactlyOnceWith({ mailVerschickt: false });
    });

    it('nennt nach dem Verlängern die Zeit der verlängerten Adresse', async () => {
        await zeige(stand({ zugaenge: [frei(MAX), wartet(um(19, 31), ERIKA)] }));
        klick(`Verlängern für ${MAX}`);
        klickImDialog('Demo verlängern');
        await antworte(stand({ zugaenge: [wartet(), wartet(um(19, 31), ERIKA)] }));
        expect(screen.getByText(`Demo für ${MAX} verlängert bis 27.01.2027. Die Mail geht um 19:35 Uhr raus.`)).toBeInTheDocument();
    });

    it('ein gescheiterter Versand hat Vorrang vor der geplanten Mail', async () => {
        await zeige(stand());
        klick('Demo freigeben');
        klickImDialog('Demo freigeben');
        await antworte(stand({ zugaenge: [wartet()], mailVerschickt: false }));
        expect(screen.getByRole('alert')).toHaveTextContent('aber die Mail ging nicht raus');
    });

    it('zeigt den Hinweis nur bei der Adresse, deren Mail wartet', async () => {
        await zeige(stand({ zugaenge: [wartet(), frei(ERIKA)] }));
        expect(screen.getAllByText(/Mail geht um/)).toHaveLength(1);
    });

    it.each([
        ['wartet', um(19, 35), true],
        ['ist schon raus', null, false],
    ])('Rückfrage beim Entziehen, Mail %s', async (_fall, zeit, hinweis) => {
        await zeige(stand({ zugaenge: [frei(MAX, '2027-01-27', zeit)] }));
        klick(`Entziehen für ${MAX}`);
        const text = screen.getByRole('dialog', { name: 'Demo entziehen?' }).textContent;
        expect(text?.includes('Die wartende Mail wird nicht mehr verschickt.')).toBe(hinweis);
    });
});

describe('Wartende Mail: still nachsehen', () => {
    it('fragt eine Minute nach dem Zeitpunkt einmal und meldet der Seite die neue Mail', async () => {
        const geaendert = vi.fn();
        await zeige(stand({ zugaenge: [wartet()] }), geaendert);
        await vergehen(6 * MINUTE - 1);
        expect(aufrufe).toHaveLength(1);
        await vergehen(1);
        expect(aufrufe).toHaveLength(2);
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'GET' });
        await antworte(stand({ zugaenge: [frei(MAX)] }));
        expect(screen.queryByText(/Mail geht um/)).not.toBeInTheDocument();
        expect(geaendert).toHaveBeenCalledExactlyOnceWith({ mailVerschickt: true, imHintergrund: true });
        await vergehen(30 * MINUTE);
        expect(aufrufe).toHaveLength(2);
    });

    it('verschiebt der Server die Mail, steht die neue Zeit da und es wird danach wieder nachgesehen', async () => {
        const geaendert = vi.fn();
        await zeige(stand({ zugaenge: [wartet()] }), geaendert);
        await vergehen(6 * MINUTE);
        await antworte(stand({ zugaenge: [wartet(um(19, 45))] }));
        expect(screen.getByText('Mail geht um 19:45 Uhr raus')).toBeInTheDocument();
        expect(geaendert).not.toHaveBeenCalled();
        await vergehen(10 * MINUTE);
        expect(aufrufe).toHaveLength(3);
    });

    it('gibt nach drei Nachfragen auf, auch wenn der Server nicht antwortet, und meldet keinen Fehler', async () => {
        await zeige(stand({ zugaenge: [wartet()] }));
        await vergehen(6 * MINUTE);
        await antworte(stand({ zugaenge: [wartet()] }));
        await vergehen(MINUTE);
        letzter().scheitere();
        await ruhe();
        await vergehen(MINUTE);
        await antworte({}, 500);
        await vergehen(60 * MINUTE);
        expect(aufrufe).toHaveLength(4);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        expect(screen.getByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
    });

    it('lag der Zeitpunkt beim Öffnen schon zurück, wird nach kurzer Pause nachgesehen', async () => {
        await zeige(stand({ zugaenge: [wartet(um(19, 0))] }));
        expect(aufrufe).toHaveLength(1);
        await vergehen(MINUTE);
        expect(aufrufe).toHaveLength(2);
    });

    it('kennt der Server bei einer Störung nur die Mail, bleibt der freie Zugang stehen und die Mail gilt als erledigt', async () => {
        const geaendert = vi.fn();
        await zeige(stand({ zugaenge: [wartet()] }), geaendert);
        await vergehen(6 * MINUTE);
        await antworte(stand({ stoerung: 'Der Dienst antwortet gerade nicht.', zugaenge: [zu(MAX)] }));
        expect(screen.getByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        expect(screen.queryByText('Der Dienst antwortet gerade nicht.')).not.toBeInTheDocument();
        expect(screen.queryByText(/Mail geht um/)).not.toBeInTheDocument();
        expect(geaendert).toHaveBeenCalledOnce();
    });

    it.each([
        ['erledigt', null, 1],
        ['noch geplant', um(19, 35), 0],
    ])('nach einer gescheiterten Aktion ist die Mail %s: Die Seite lädt nur bei erledigter Mail nach', async (_fall, zeit, meldungen) => {
        const geaendert = vi.fn();
        await zeige(stand({ zugaenge: [wartet()] }), geaendert);
        klick(`Verlängern für ${MAX}`);
        klickImDialog('Demo verlängern');
        await antworte({ message: 'Die Freigabe hat gerade nicht geklappt.' }, 502);
        expect(letzter().methode).toBe('GET');
        await antworte(stand({ zugaenge: [frei(MAX, '2027-01-27', zeit)] }));
        expect(geaendert).toHaveBeenCalledTimes(meldungen);
        if (meldungen) expect(geaendert).toHaveBeenCalledWith({ mailVerschickt: true, imHintergrund: true });
    });

    it('„Erneut versuchen“ nach einer Störung meldet eine inzwischen erledigte Mail ebenfalls', async () => {
        const geaendert = vi.fn();
        await zeige(stand({ stoerung: 'Der Dienst antwortet gerade nicht.', zugaenge: [{ ...zu(MAX), mailGeplantUm: um(19, 35) }] }), geaendert);
        klick('Erneut versuchen');
        await antworte(stand({ zugaenge: [frei(MAX)] }));
        expect(geaendert).toHaveBeenCalledExactlyOnceWith({ mailVerschickt: true, imHintergrund: true });
    });

    it('funkt einer laufenden Aktion nicht dazwischen', async () => {
        await zeige(stand({ zugaenge: [wartet()] }));
        klick(`Verlängern für ${MAX}`);
        klickImDialog('Demo verlängern');
        await vergehen(6 * MINUTE);
        expect(aufrufe).toHaveLength(2);
        expect(letzter().methode).toBe('POST');
    });

    it('fragt nach dem Verlassen der Seite nicht mehr', async () => {
        const { unmount } = await zeige(stand({ zugaenge: [wartet()] }));
        unmount();
        await vergehen(30 * MINUTE);
        expect(aufrufe).toHaveLength(1);
    });
});
