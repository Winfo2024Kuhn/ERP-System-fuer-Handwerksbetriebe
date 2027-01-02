import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { ToastProvider } from '../../../ui/toast';
import { MitEinstellung } from '../../testHilfen';
import { ladeMahnverfahren } from './mahnverfahrenApi';
import { formularAus } from './mahnverfahrenFormular';
import { MahnverfahrenKarte } from './MahnverfahrenKarte';

const STAND = { aktiv: true, tageBisZahlungserinnerung: 3, fristZahlungserinnerung: 7, fristErsteMahnung: 7, fristZweiteMahnung: 7 };
const WARTEN = 'Tage warten bis zur Zahlungserinnerung';
const FRIST_1 = 'Tage Zeit zum Zahlen nach der 1. Mahnung';

function zeige(speichere: (body: unknown) => Response | Promise<Response> = body => Response.json(body), stand: unknown = STAND) {
    const gespeichert: unknown[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        expect(url).toBe('/api/firma/mahnverfahren');
        if (init?.method !== 'PUT') return Response.json(stand);
        const body: unknown = JSON.parse(String(init.body));
        gespeichert.push(body);
        return speichere(body);
    }));
    render(
        <ToastProvider><ConfirmProvider>
            <MitEinstellung lade={async () => formularAus(await ladeMahnverfahren(new AbortController().signal))}>
                {einstellung => <MahnverfahrenKarte stand={einstellung} />}
            </MitEinstellung>
        </ConfirmProvider></ToastProvider>,
    );
    return gespeichert;
}

const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const tippe = (feld: HTMLElement, value: string) => fireEvent.change(feld, { target: { value } });
const schritt = (name: string) => within(screen.getByRole('list', { name: 'Ablauf der Mahnungen' })).getByText(name, { selector: 'h4' }).closest('li')!;

afterEach(() => vi.unstubAllGlobals());

describe('MahnverfahrenKarte', () => {
    it('zeigt je Schritt genau eine Zahl, kein zweites Zahlungsziel', async () => {
        zeige();
        expect(await screen.findByRole('textbox', { name: WARTEN })).toHaveValue('3');
        expect(screen.getAllByRole('textbox').map(feld => feld.getAttribute('aria-label'))).toEqual([
            WARTEN, 'Tage Zeit zum Zahlen nach der Zahlungserinnerung', FRIST_1, 'Tage Zeit zum Zahlen nach der 2. Mahnung',
        ]);
        expect(screen.queryByText(/Neues Zahlungsziel/)).not.toBeInTheDocument();
        expect(screen.getByText('Die Tage stehen als Frist auf dem Schreiben. Hat der Kunde bis dahin nicht bezahlt, kommt am Tag danach die nächste Stufe.')).toBeVisible();
        expect(screen.getByText('Danach mahnt das Programm nicht weiter.')).toBeVisible();
        expect(speichern()).toBeDisabled();
    });

    it('rechnet das Beispiel beim Tippen mit', async () => {
        zeige();
        const warten = await screen.findByRole('textbox', { name: WARTEN });
        expect(screen.getByText('Beispiel')).toBeVisible();
        expect(schritt('Rechnung fällig')).toHaveTextContent('am 1.3.');
        expect(schritt('Zahlungserinnerung')).toHaveTextContent('am 4.3., zahlbar bis 11.3.');
        expect(schritt('2. Mahnung')).toHaveTextContent('am 20.3., zahlbar bis 27.3.');
        tippe(warten, '5');
        expect(schritt('Zahlungserinnerung')).toHaveTextContent('am 6.3., zahlbar bis 13.3.');
        expect(schritt('2. Mahnung')).toHaveTextContent('am 22.3., zahlbar bis 29.3.');
    });

    it.each(['', '0', '366', '8,5'])('sperrt bei „%s“ das Speichern mit Grund und zeigt kein kaputtes Datum', async (eingabe) => {
        zeige();
        const feld = await screen.findByRole('textbox', { name: FRIST_1 });
        tippe(feld, eingabe);
        expect(feld).toHaveAttribute('aria-invalid', 'true');
        expect(feld).toHaveAccessibleDescription('Trag 1 bis 365 Tage ein.');
        expect(speichern()).toBeDisabled();
        expect(speichern()).toHaveAttribute('title', 'Trag bei jedem Schritt 1 bis 365 Tage ein.');
        expect(schritt('1. Mahnung')).toHaveTextContent('am 12.3.');
        expect(schritt('2. Mahnung')).toHaveTextContent('–');
        expect(document.body).not.toHaveTextContent(/NaN|Invalid|undefined|null/);
    });

    it('speichert Schalter und Tage zusammen und übernimmt die Antwort', async () => {
        const gespeichert = zeige();
        tippe(await screen.findByRole('textbox', { name: FRIST_1 }), '10');
        fireEvent.click(screen.getByRole('switch', { name: 'Automatisch mahnen' }));
        fireEvent.click(speichern());
        expect(await screen.findByText('Einstellung für Mahnungen gespeichert.')).toBeVisible();
        expect(gespeichert).toEqual([{ ...STAND, aktiv: false, fristErsteMahnung: 10 }]);
        expect(screen.getByText('Alles gespeichert')).toBeVisible();
    });

    it('sperrt beim Speichern auch den Schalter im Kartenkopf', async () => {
        let antworte: (r: Response) => void = () => {};
        zeige(() => new Promise<Response>(resolve => { antworte = resolve; }));
        tippe(await screen.findByRole('textbox', { name: FRIST_1 }), '10');
        fireEvent.click(speichern());
        expect(screen.getByRole('switch', { name: 'Automatisch mahnen' })).toBeDisabled();
        expect(screen.getByRole('textbox', { name: FRIST_1 })).toBeDisabled();
        await act(async () => antworte(Response.json({ ...STAND, fristErsteMahnung: 10 })));
        expect(await screen.findByRole('switch', { name: 'Automatisch mahnen' })).toBeEnabled();
    });

    it('zeigt die Meldung des Servers und behält die Eingabe', async () => {
        zeige(() => Response.json({ message: 'Trag bei jedem Schritt 1 bis 365 Tage ein.' }, { status: 400 }));
        const feld = await screen.findByRole('textbox', { name: FRIST_1 });
        tippe(feld, '10');
        fireEvent.click(speichern());
        expect(await screen.findByText('Trag bei jedem Schritt 1 bis 365 Tage ein.')).toBeVisible();
        expect(feld).toHaveValue('10');
    });

    it('meldet eine unbrauchbare Antwort als Ladefehler, ohne Schalter', async () => {
        zeige(undefined, []);
        expect(await screen.findByText('Die Einstellung für Mahnungen konnte nicht geladen werden.', { selector: '[role=alert]' })).toBeVisible();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
    });

    it('erklärt Ablauf und Wirkung im Info-Knopf', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Mahnungen' }));
        const info = screen.getByRole('dialog', { name: 'Mahnungen' });
        expect(info).toHaveTextContent('Bei Briefen läuft die Frist erst ab dem Tag, an dem du sie gedruckt hast.');
        expect(info).toHaveTextContent('Die nächste Stufe kommt nie vor Ablauf der Frist, die schon auf einem Schreiben steht.');
    });
});
