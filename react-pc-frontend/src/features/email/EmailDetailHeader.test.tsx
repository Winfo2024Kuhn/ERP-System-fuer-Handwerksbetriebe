import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../../components/ui/toast';
import { EmailDetailHeader } from './EmailDetailHeader';
import type { EmailItem, FolderType } from './emailCenterModel';

const basis: EmailItem = {
    id: 1, type: 'EMAIL', direction: 'IN',
    subject: 'Re: Garagentor', sender: 'Max Mustermann',
    fromAddress: 'Max Mustermann <max@example.com>', recipient: 'info@musterbetrieb.example',
    sentAt: '2026-10-01T09:30:00', zuordnungTyp: 'KEINE', attachments: [],
};

function renderKopf(email: EmailItem, folder: FolderType = 'inbox', onDelete = vi.fn(), onRestore = vi.fn(), onMove = vi.fn(),
    onEinordnen = vi.fn()) {
    const leer = vi.fn();
    return render(<MemoryRouter>
        <ToastProvider>
            <EmailDetailHeader email={email} folder={folder} onReply={leer} onForward={leer} onAssign={leer}
                onStar={leer} onDelete={onDelete} onRestore={onRestore} onMove={onMove} onEinordnen={onEinordnen} onBlock={leer} />
        </ToastProvider>
    </MemoryRouter>);
}

describe('EmailDetailHeader – Wiederherstellen', () => {
    it('zeigt im Papierkorb einen sichtbaren Knopf „Wiederherstellen“, der in den Ursprungsordner zurückholt', async () => {
        const user = userEvent.setup();
        const onRestore = vi.fn();
        const onMove = vi.fn();
        renderKopf(basis, 'trash', vi.fn(), onRestore, onMove);
        await user.click(screen.getByRole('button', { name: 'Wiederherstellen' }));
        expect(onRestore).toHaveBeenCalledTimes(1);
        expect(onMove).not.toHaveBeenCalled();
    });

    it('macht „Wiederherstellen“ zum Hauptknopf (Rose), weil es im Papierkorb die eine Aktion ist', () => {
        renderKopf(basis, 'trash');
        expect(screen.getByRole('button', { name: 'Wiederherstellen' })).toHaveClass('bg-rose-600');
    });

    it('zeigt außerhalb des Papierkorbs kein „Wiederherstellen“', () => {
        renderKopf(basis, 'inbox');
        expect(screen.queryByRole('button', { name: 'Wiederherstellen' })).toBeNull();
    });
});

describe('EmailDetailHeader – Löschen mit einem Klick', () => {
    it('legt die Mail über den sichtbaren Papierkorb-Knopf in den Papierkorb', async () => {
        const user = userEvent.setup();
        const onDelete = vi.fn();
        renderKopf(basis, 'inbox', onDelete);
        const knopf = screen.getByRole('button', { name: 'In den Papierkorb (Entf)' });
        expect(knopf).toHaveAttribute('title', 'In den Papierkorb (Entf)');
        await user.click(knopf);
        expect(onDelete).toHaveBeenCalledTimes(1);
    });

    it('bietet im Papierkorb kein Löschen an, weder als Knopf noch im Menü', async () => {
        const user = userEvent.setup();
        renderKopf(basis, 'trash');
        expect(screen.queryByRole('button', { name: /Endgültig|Papierkorb/ })).toBeNull();
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await screen.findByRole('menuitem', { name: 'Weiterleiten' });
        expect(screen.queryByRole('menuitem', { name: /Endgültig|Papierkorb|Wiederherstellen/ })).toBeNull();
    });
});

describe('EmailDetailHeader – Als Spam markieren', () => {
    it('bietet „Als Spam markieren“ bei einer nicht zugeordneten Mail an', async () => {
        const user = userEvent.setup();
        renderKopf(basis, 'inbox');
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        expect(await screen.findByRole('menuitem', { name: 'Als Spam markieren' })).toBeInTheDocument();
    });

    it.each([
        ['PROJEKT', { projektId: 41, projektName: 'Garagentor Mustermann' }],
        ['ANFRAGE', { anfrageId: 12, anfrageName: 'Garagentor Mustermann' }],
        ['LIEFERANT', { lieferantId: 5, lieferantName: 'Stahlhandel Muster' }],
        ['STEUERBERATER', {}],
    ] as const)('blendet „Als Spam markieren“ bei Zuordnung %s aus', async (zuordnungTyp, felder) => {
        const user = userEvent.setup();
        renderKopf({ ...basis, zuordnungTyp, ...felder }, 'inbox');
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await screen.findByRole('menuitem', { name: 'Weiterleiten' });
        expect(screen.queryByRole('menuitem', { name: 'Als Spam markieren' })).toBeNull();
    });
});

describe('EmailDetailHeader – gemeinsamer Satz Einordnungs-Knöpfe', () => {
    /** Beschriftungen der Einordnungs-Einträge im Menü, in ihrer Reihenfolge. */
    async function einordnungImMenue(folder: FolderType, email: EmailItem = basis) {
        const user = userEvent.setup();
        const onEinordnen = vi.fn();
        renderKopf(email, folder, vi.fn(), vi.fn(), vi.fn(), onEinordnen);
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await screen.findByRole('menuitem', { name: 'Weiterleiten' });
        const namen = screen.getAllByRole('menuitem').map(eintrag => eintrag.textContent ?? '')
            .filter(name => ['Kein Spam', 'Kein Newsletter', 'Newsletter bestätigen', 'Als Spam markieren'].includes(name));
        return { user, namen, onEinordnen };
    }

    it('zeigt im Newsletter-Ordner „Kein Newsletter“, „Newsletter bestätigen“, „Als Spam markieren“ in dieser Reihenfolge', async () => {
        const { user, namen, onEinordnen } = await einordnungImMenue('newsletter');
        expect(namen).toEqual(['Kein Newsletter', 'Newsletter bestätigen', 'Als Spam markieren']);
        await user.click(screen.getByRole('menuitem', { name: 'Kein Newsletter' }));
        expect(onEinordnen).toHaveBeenCalledWith('keinNewsletter');
    });

    it('zeigt im Spam-Ordner nur „Kein Spam“', async () => {
        const { user, namen, onEinordnen } = await einordnungImMenue('spam');
        expect(namen).toEqual(['Kein Spam']);
        await user.click(screen.getByRole('menuitem', { name: 'Kein Spam' }));
        expect(onEinordnen).toHaveBeenCalledWith('keinSpam');
    });
});

describe('EmailDetailHeader – Zuordnung', () => {
    it('zeigt „Gehört zu:“ mit Link ins Projekt samt Auftragsnummer', () => {
        renderKopf({
            ...basis, zuordnungTyp: 'PROJEKT', projektId: 41, projektName: 'Garagentor Mustermann',
            projektAuftragsnummer: '2026-041',
        });
        const zeile = screen.getByTestId('email-gehoert-zu');
        expect(zeile).toHaveTextContent('Gehört zu:');
        const link = within(zeile).getByRole('link', { name: 'Projekt 2026-041 · Garagentor Mustermann öffnen' });
        expect(link).toHaveAttribute('href', '/projekte?projektId=41');
    });

    it('verlinkt eine Anfrage', () => {
        renderKopf({ ...basis, zuordnungTyp: 'ANFRAGE', anfrageId: 12, anfrageName: 'Garagentor Mustermann' });
        expect(screen.getByRole('link', { name: 'Anfrage · Garagentor Mustermann öffnen' }))
            .toHaveAttribute('href', '/anfragen?anfrageId=12');
    });

    it('zeigt Steuerberater ohne Link', () => {
        renderKopf({ ...basis, zuordnungTyp: 'STEUERBERATER' });
        const zeile = screen.getByTestId('email-gehoert-zu');
        expect(zeile).toHaveTextContent('Steuerberater');
        expect(within(zeile).queryByRole('link')).not.toBeInTheDocument();
    });

    it('zeigt keine Zeile, wenn die Mail nirgends zugeordnet ist', () => {
        renderKopf(basis);
        expect(screen.queryByTestId('email-gehoert-zu')).not.toBeInTheDocument();
        expect(screen.queryByText('KEINE')).not.toBeInTheDocument();
    });
});

describe('EmailDetailHeader – Postfach-Schild', () => {
    it('zeigt alle Postfächer der Mail mit lokalem Teil und voller Adresse im Tooltip', () => {
        renderKopf({
            ...basis,
            postfaecher: [
                { id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb' },
                { id: 7, emailAdresse: 'max@musterbetrieb.example', anzeigename: null },
            ],
        });
        const schild = screen.getByTestId('postfach-schild');
        expect(within(schild).getByText('info@')).toBeInTheDocument();
        expect(within(schild).getByText('max@')).toBeInTheDocument();
        expect(within(schild).getByText('info@').parentElement).toHaveAttribute('title', 'Musterbetrieb <info@musterbetrieb.example>');
        expect(within(schild).getByText('Postfach max@musterbetrieb.example')).toHaveClass('sr-only');
    });

    it('zeigt kein Schild ohne Postfach', () => {
        renderKopf({ ...basis, postfaecher: [] });
        expect(screen.queryByTestId('postfach-schild')).not.toBeInTheDocument();
    });
});

describe('EmailDetailHeader – Alle Anhänge herunterladen', () => {
    it('zählt Inline-Anhänge mit (Handy-Fotos kommen oft als inline)', async () => {
        const user = userEvent.setup();
        renderKopf({ ...basis, attachments: [
            { id: 1, originalFilename: 'Foto-1.jpg', inline: true, contentId: '<foto1@handy>' },
            { id: 2, originalFilename: 'Foto-2.jpg', inline: true },
        ] }, 'inbox');
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        expect(await screen.findByRole('menuitem', { name: 'Alle Anhänge herunterladen' })).toHaveAttribute('href', '/api/emails/1/attachments/download-all');
    });

    it('bietet es bei nur einem Anhang nicht an', async () => {
        const user = userEvent.setup();
        renderKopf({ ...basis, attachments: [{ id: 1, originalFilename: 'Foto-1.jpg', inline: true }] }, 'inbox');
        await user.click(screen.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }));
        await screen.findByRole('menuitem', { name: 'Weiterleiten' });
        expect(screen.queryByRole('menuitem', { name: 'Alle Anhänge herunterladen' })).toBeNull();
    });
});
