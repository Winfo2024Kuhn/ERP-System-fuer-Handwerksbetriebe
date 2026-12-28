import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ComponentProps } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { EmailThreadEntry } from './thread/threadTypes';
import type { EmailItem } from './emailCenterModel';
import { EmailDetailSpalte } from './EmailDetailSpalte';
import { holeVerlauf } from './verlaufVorrat';

// Der Verlauf selbst ist getestet; hier zählt nur, was die Spalte mit seinen Rückmeldungen macht.
vi.mock('../../components/EmailThreadView', () => ({
    EmailThreadView: ({ thread, onReply, onOpenDraft, onDeleteDraft }: {
        thread: { emails: EmailThreadEntry[] };
        onReply: (entry: EmailThreadEntry, mode: 'reply' | 'replyAll') => void;
        onOpenDraft: (entry: EmailThreadEntry) => void;
        onDeleteDraft: (id: number) => void;
    }) => <div data-testid="verlauf">
        {thread.emails.map(entry => entry.isDraft
            ? <span key={entry.id}>
                <button type="button" onClick={() => onOpenDraft(entry)}>Entwurf {entry.id} öffnen</button>
                <button type="button" onClick={() => onDeleteDraft(entry.draftId ?? 0)}>Entwurf {entry.id} löschen</button>
            </span>
            : <button key={entry.id} type="button" onClick={() => onReply(entry, 'reply')}>Antwort auf {entry.id}</button>)}
    </div>,
}));

const mail: EmailItem = {
    id: 5, type: 'EMAIL', direction: 'IN', subject: 'Angebot Treppe', fromAddress: 'Max Mustermann <max@example.com>',
    recipient: 'info@musterbetrieb.example', sentAt: '2026-12-01T09:00:00', zuordnungTyp: 'KEINE', attachments: [],
    kundeName: 'Max Mustermann', projektId: 3,
};

const eintrag = (id: number, teil: Partial<EmailThreadEntry> = {}): EmailThreadEntry => ({
    id, direction: 'IN', fromAddress: 'max@example.com', subject: 'Re: Angebot Treppe', attachments: [], ...teil,
});

function zeigeMitWechsel(teil: Partial<ComponentProps<typeof EmailDetailSpalte>> = {}) {
    const leer = vi.fn();
    const props: ComponentProps<typeof EmailDetailSpalte> = {
        email: mail, ordner: 'inbox', entwuerfe: [], istEigeneAdresse: () => false,
        kopf: { onReply: leer, onForward: leer, onAssign: leer, onStar: leer, onDelete: leer, onRestore: leer,
            onMove: leer, onEinordnen: leer, onBlock: leer },
        onAntworten: vi.fn(), onEntwurfOeffnen: vi.fn(), onEntwurfLoeschen: vi.fn(() => Promise.resolve()), onVorschau: vi.fn(),
        ...teil,
    };
    const huelle = (p: typeof props) => <MemoryRouter><ToastProvider><EmailDetailSpalte {...p} /></ToastProvider></MemoryRouter>;
    const ansicht = render(huelle(props));
    return { props, rerender: (neu: typeof props) => ansicht.rerender(huelle(neu)) };
}
const zeige = (teil: Parameters<typeof zeigeMitWechsel>[0] = {}) => zeigeMitWechsel(teil).props;

function stubbeVerlauf(...antworten: Array<Response | (() => Promise<Response>)>) {
    const fetchMock = vi.fn(() => {
        const naechste = antworten.length > 1 ? antworten.shift()! : antworten[0];
        return typeof naechste === 'function' ? naechste() : Promise.resolve(naechste.clone());
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}
const verlauf = (...emails: EmailThreadEntry[]) => new Response(JSON.stringify({ rootEmailId: 5, focusedEmailId: 5, emails }));

describe('EmailDetailSpalte', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('zeigt Kopf und Platzhalter, solange der Verlauf lädt', () => {
        stubbeVerlauf(() => new Promise<Response>(() => {}));
        zeige();
        expect(screen.getByRole('heading', { name: 'Angebot Treppe' })).toBeInTheDocument();
        expect(screen.getByTestId('verlauf-laedt')).toBeInTheDocument();
    });

    it('klappt beim Wechsel zu einer anderen Mail desselben, schon geladenen Verlaufs deren Nachricht frisch auf', async () => {
        const emails = [eintrag(5), eintrag(6)];
        vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(new Response(JSON.stringify(
            { rootEmailId: 5, focusedEmailId: Number(url.split('/')[3]), emails })))));
        await holeVerlauf(5);
        await holeVerlauf(6);
        const { props, rerender } = zeigeMitWechsel();
        const vorher = screen.getByTestId('verlauf');
        rerender({ ...props, email: { ...mail, id: 6 } });
        expect(screen.getByTestId('verlauf')).not.toBe(vorher);
        expect(screen.queryByTestId('verlauf-laedt')).toBeNull();
        await act(async () => {});
    });

    it('sagt, wenn der Verlauf nicht geladen werden konnte', async () => {
        stubbeVerlauf(new Response('', { status: 500 }));
        zeige();
        expect(await screen.findByText('Verlauf konnte nicht geladen werden.')).toBeInTheDocument();
    });

    it('antwortet auf einen Eintrag des Verlaufs mit dem Bezug der gewählten Mail, Kundenname nur beim selben Absender', async () => {
        const user = userEvent.setup();
        stubbeVerlauf(verlauf(eintrag(6), eintrag(7, { fromAddress: 'verkauf@stahlhandel.example' })));
        const props = zeige();
        await user.click(await screen.findByRole('button', { name: 'Antwort auf 6' }));
        expect(props.onAntworten).toHaveBeenLastCalledWith(
            expect.objectContaining({ id: 6, projektId: 3, kundeName: 'Max Mustermann', subject: 'Re: Angebot Treppe' }), 6, 'reply');
        await user.click(screen.getByRole('button', { name: 'Antwort auf 7' }));
        expect(props.onAntworten).toHaveBeenLastCalledWith(expect.objectContaining({ id: 7, kundeName: undefined }), 7, 'reply');
    });

    it('öffnet einen Entwurf aus dem Verlauf, auch wenn er nicht in der Entwurfsliste steht', async () => {
        const user = userEvent.setup();
        stubbeVerlauf(verlauf(eintrag(8, { isDraft: true, draftId: 81, recipient: 'max@example.com', htmlBody: '<p>Hallo</p>' })));
        const props = zeige();
        await user.click(await screen.findByRole('button', { name: 'Entwurf 8 öffnen' }));
        expect(props.onEntwurfOeffnen).toHaveBeenCalledWith(expect.objectContaining({ id: 81, replyEmailId: 5, body: '<p>Hallo</p>' }));
    });

    it('lädt den Verlauf nach dem Löschen eines Entwurfs neu', async () => {
        const user = userEvent.setup();
        const fetchMock = stubbeVerlauf(verlauf(eintrag(8, { isDraft: true, draftId: 81 })), verlauf(eintrag(6)));
        const props = zeige();
        await user.click(await screen.findByRole('button', { name: 'Entwurf 8 löschen' }));
        expect(props.onEntwurfLoeschen).toHaveBeenCalledWith(81);
        expect(await screen.findByRole('button', { name: 'Antwort auf 6' })).toBeInTheDocument();
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    });
    it('zeigt unter dem Kopf den Hinweis „Vielleicht Spam“; die Knöpfe ordnen über den Kopf ein', async () => {
        const user = userEvent.setup();
        stubbeVerlauf(() => new Promise<Response>(() => {}));
        const onEinordnen = vi.fn();
        const leer = vi.fn();
        zeige({
            email: { ...mail, spamVerdacht: true, spamVerdachtGrund: 'Die Prüfung war nicht eindeutig.' },
            kopf: { onReply: leer, onForward: leer, onAssign: leer, onStar: leer, onDelete: leer, onRestore: leer,
                onMove: leer, onEinordnen, onBlock: leer },
        });
        expect(screen.getByRole('note', { name: 'Vielleicht Spam' })).toHaveTextContent('Die Prüfung war nicht eindeutig.');
        await user.click(screen.getByRole('button', { name: 'Kein Spam' }));
        expect(onEinordnen).toHaveBeenCalledWith('verdachtVerwerfen');
    });

    it.each(['spam', 'trash', 'sent'] as const)('zeigt im Ordner %s keinen Hinweis „Vielleicht Spam“', (ordner) => {
        stubbeVerlauf(() => new Promise<Response>(() => {}));
        zeige({ ordner, email: { ...mail, spamVerdacht: true } });
        expect(screen.queryByRole('note', { name: 'Vielleicht Spam' })).toBeNull();
    });
});
