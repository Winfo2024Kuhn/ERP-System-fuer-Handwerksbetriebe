import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { EmailThreadView } from './EmailThreadView';
import type { EmailThread } from './EmailThreadView';
import { scrolleMittigInDenBlick } from '../lib/scrollInDenBlick';

// Der Mail-Rahmen selbst ist in EmailContentFrame.test.tsx geprüft.
// Wir mocken die Komponente als einfaches div mit dem HTML-Inhalt.
vi.mock('./EmailContentFrame', () => ({
    EmailContentFrame: ({ html }: { html: string }) => (
        <div data-testid="email-content-frame" dangerouslySetInnerHTML={{ __html: html }} />
    ),
}));

// Die Scroll-Rechnung selbst ist in lib/scrollInDenBlick.test.ts geprüft.
vi.mock('../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

// jsdom implementiert scrollIntoView nicht – global mocken
beforeEach(() => {
    window.HTMLElement.prototype.scrollIntoView = vi.fn();
    vi.mocked(scrolleMittigInDenBlick).mockClear();
});

// ─────────────────────────────────────────────────────────────────
// TEST-HILFSFUNKTIONEN
// ─────────────────────────────────────────────────────────────────

function makeThread(overrides?: Partial<EmailThread>): EmailThread {
    return {
        rootEmailId: 1,
        focusedEmailId: 2,
        emails: [
            {
                id: 1,
                subject: 'Anfrage Sanierung Bad',
                fromAddress: '"Max Mustermann" <max@example.com>',
                recipient: '"Handwerk GmbH" <info@handwerk-test.example.com>',
                sentAt: '2026-03-10T09:14:00',
                direction: 'IN',
                snippet: 'Hallo, ich hätte Interesse an einem Angebot für die Sanierung des Bades.',
                attachments: [],
            },
            {
                id: 2,
                subject: 'Re: Anfrage Sanierung Bad',
                fromAddress: '"Handwerk GmbH" <info@handwerk-test.example.com>',
                recipient: '"Max Mustermann" <max@example.com>',
                sentAt: '2026-03-11T14:02:00',
                direction: 'OUT',
                snippet: 'Guten Tag Herr Mustermann, vielen Dank für Ihre Anfrage.',
                attachments: [],
            },
        ],
        ...overrides,
    };
}

// ─────────────────────────────────────────────────────────────────
// TESTS
// ─────────────────────────────────────────────────────────────────

describe('EmailThreadView', () => {

    it('zeigt alle Nachrichten des Threads an', () => {
        render(<EmailThreadView thread={makeThread()} />);
        // Beide Snippets müssen in kollabiertem Zustand sichtbar sein
        // (unfokussierte Email zeigt 2-Zeilen-Snippet als <p>)
        expect(screen.getByText(/Hallo, ich hätte Interesse/)).toBeInTheDocument();
    });

    it('bildet den kompakten Ausschnitt aus dem neuen Inhalt statt einem bereits zitierten Server-Snippet', () => {
        const thread = makeThread({ focusedEmailId: 0 });
        thread.emails[0].snippet = 'Alter Text mit alter Signatur';
        thread.emails[0].htmlBody = '<p>Passt, danke.</p><p>Aktuelle Signatur</p>'
            + '<div>Am 8. September 2026 schrieb test@example.com:</div>'
            + '<blockquote type="cite">Alter Text mit alter Signatur</blockquote><p>Neue Ergänzung</p>';
        render(<EmailThreadView thread={thread} />);
        const bubble = screen.getByRole('button', { name: 'Nachricht von Max Mustermann öffnen' });
        expect(bubble).toHaveTextContent('Passt, danke. Aktuelle Signatur Neue Ergänzung');
        expect(bubble).not.toHaveTextContent('Alter Text');
        expect(bubble).not.toHaveTextContent('Am 8. September');
        fireEvent.keyDown(bubble, { key: ' ' });
        expect(screen.getByRole('button', { name: 'Nachricht von Max Mustermann einklappen' }))
            .toHaveAttribute('aria-expanded', 'true');
    });

    it('fokussierte E-Mail ist automatisch expandiert', () => {
        const thread = makeThread();
        render(<EmailThreadView thread={thread} />);
        // Die fokussierte Email (id=2) hat einen EmailContentFrame statt Snippet-Paragraph
        const frames = screen.getAllByTestId('email-content-frame');
        expect(frames.length).toBeGreaterThanOrEqual(1);
    });

    it('holt die fokussierte Nachricht in den Blick, ohne das Seitenlayout mitzuschieben', () => {
        render(<EmailThreadView thread={makeThread()} />);

        // scrollIntoView würde auch die overflow-hidden-Hüllen des Layouts verschieben.
        expect(window.HTMLElement.prototype.scrollIntoView).not.toHaveBeenCalled();
        const fokussierteNachricht = screen.getByRole('button', { name: 'Nachricht von Handwerk GmbH einklappen' }).parentElement;
        expect(scrolleMittigInDenBlick).toHaveBeenCalledTimes(1);
        expect(scrolleMittigInDenBlick).toHaveBeenCalledWith(fokussierteNachricht);
    });

    it('Klick auf kollabierte Bubble expandiert sie', () => {
        // Thread mit focusedEmailId=1: Email 2 ist initial kollabiert
        const thread = makeThread({ focusedEmailId: 1 });
        render(<EmailThreadView thread={thread} />);

        // Vor dem Klick: Snippet-Text sichtbar
        expect(screen.getByText(/Guten Tag Herr Mustermann/)).toBeInTheDocument();

        // Klick auf die kollabierte Bubble (Email id=2) – Bubble ist jetzt ein div[role=button]
        const bubble = screen.getByText(/Guten Tag Herr Mustermann/).closest('[role="button"]');
        expect(bubble).toBeTruthy();
        fireEvent.click(bubble!);

        // Nach dem Klick: EmailContentFrame erscheint für diese Bubble
        const frames = screen.getAllByTestId('email-content-frame');
        expect(frames.length).toBeGreaterThanOrEqual(2);
    });

    it('zeigt Datums-Trenner bei Tageswechsel an', () => {
        const thread = makeThread();
        render(<EmailThreadView thread={thread} />);
        // Zwei verschiedene Tage (10.03 und 11.03) → mindestens je ein Element mit diesem Text
        expect(screen.getAllByText(/10\. März 2026/).length).toBeGreaterThanOrEqual(1);
        expect(screen.getAllByText(/11\. März 2026/).length).toBeGreaterThanOrEqual(1);
    });

    it('Anhänge werden als Chips angezeigt wenn Bubble expandiert ist', () => {
        const thread = makeThread({
            focusedEmailId: 1,
            emails: [
                {
                    id: 1,
                    subject: 'Mit Anhang',
                    fromAddress: 'test@example.com',
                    recipient: 'empf@example.com',
                    sentAt: '2026-03-10T10:00:00',
                    direction: 'IN',
                    snippet: 'Mail mit Anhang.',
                    attachments: [
                        {
                            id: 10,
                            originalFilename: 'angebot.pdf',
                            mimeType: 'application/pdf',
                            sizeBytes: 145000,
                            inline: false,
                        },
                    ],
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        // Email ist fokussiert/expandiert → Chip zeigt Dateinamen
        expect(screen.getByText('angebot.pdf')).toBeInTheDocument();
    });

    it('zeigt Inline-Anhänge als normale Chips (Handy-Fotos mit Content-Disposition inline)', () => {
        const thread = makeThread({
            focusedEmailId: 1,
            emails: [
                {
                    id: 1,
                    subject: 'Mit Inline-Bild',
                    fromAddress: 'absender@example.com',
                    recipient: 'empf@example.com',
                    sentAt: '2026-03-10T10:00:00',
                    direction: 'IN',
                    snippet: 'Mail mit Logo im Inline-Bild.',
                    attachments: [
                        {
                            id: 20,
                            originalFilename: 'logo.png',
                            mimeType: 'image/png',
                            sizeBytes: 3200,
                            inline: true,   // ← inline-Flag gesetzt
                        },
                    ],
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        // Auch inline=true erscheint als Chip: Bilder stehen nicht mehr im Text der Mail.
        expect(screen.getByText('logo.png')).toBeInTheDocument();
    });

    it('blendet ein wiederholtes Inline-Signaturlogo wie jedes andere kleine Bild nur einmal ein', () => {
        const logo = { id: 40, originalFilename: 'signatur-logo.png', mimeType: 'image/png', sizeBytes: 1500, inline: true };
        const nachricht = (id: number) => ({
            id, subject: `Nachricht ${id}`, fromAddress: 'a@example.com', recipient: 'b@example.com',
            sentAt: `2026-03-10T1${id}:00:00`, direction: 'IN' as const, snippet: `Nachricht ${id}.`,
            attachments: [{ ...logo, id: 40 + id }],
        });
        render(<EmailThreadView thread={makeThread({ focusedEmailId: 1, emails: [nachricht(1), nachricht(2)] })} />);
        expect(screen.queryAllByText('signatur-logo.png')).toHaveLength(1);
    });

    it('thread-übergreifende Anhang-Dedup entfernt Duplikate', () => {
        const dupAttachment = {
            id: 30,
            originalFilename: 'signatur-logo.png',
            mimeType: 'image/png',
            sizeBytes: 1500,
            inline: false,
        };
        const thread = makeThread({
            focusedEmailId: 1,
            emails: [
                {
                    id: 1,
                    subject: 'Erste Nachricht',
                    fromAddress: 'a@example.com',
                    recipient: 'b@example.com',
                    sentAt: '2026-03-10T10:00:00',
                    direction: 'IN',
                    snippet: 'Erste Nachricht.',
                    attachments: [dupAttachment],
                },
                {
                    id: 2,
                    subject: 'Zweite Nachricht',
                    fromAddress: 'a@example.com',
                    recipient: 'b@example.com',
                    sentAt: '2026-03-10T11:00:00',
                    direction: 'IN',
                    snippet: 'Zweite Nachricht.',
                    attachments: [{ ...dupAttachment, id: 31 }], // gleicher Name+Größe
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        // Dateiname darf nur einmal erscheinen (Dedup greift)
        const chips = screen.queryAllByText('signatur-logo.png');
        expect(chips.length).toBe(1);
    });

    // Regression: Ein erneut gesendetes Dokument (gleicher Name + Größe) wurde
    // von der thread-weiten Dubletten-Filterung ausgeblendet. Der Nutzer sah
    // seinen Anhang nach dem Antworten nicht mehr und hielt den Versand für
    // fehlgeschlagen.
    it('zeigt ein erneut gesendetes Dokument in jeder Nachricht an', () => {
        const pdfAttachment = {
            id: 40,
            originalFilename: 'zeichnungsentwurf.pdf',
            mimeType: 'application/pdf',
            sizeBytes: 245000,
            inline: false,
        };
        const thread = makeThread({
            focusedEmailId: 2,
            emails: [
                {
                    id: 1,
                    subject: 'Zeichnungsentwurf',
                    fromAddress: 'a@example.com',
                    recipient: 'b@example.com',
                    sentAt: '2026-03-10T10:00:00',
                    direction: 'OUT',
                    snippet: 'Im Anhang der Entwurf.',
                    attachments: [pdfAttachment],
                },
                {
                    id: 2,
                    subject: 'Zeichnungsentwurf',
                    fromAddress: 'a@example.com',
                    recipient: 'b@example.com',
                    sentAt: '2026-03-10T11:00:00',
                    direction: 'OUT',
                    snippet: 'Ich versuche es nochmal.',
                    attachments: [{ ...pdfAttachment, id: 41 }], // dieselbe Datei erneut gesendet
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        // Nachricht 2 ist fokussiert/expandiert → Chip mit Dateinamen muss da sein
        expect(screen.getByText('zeichnungsentwurf.pdf')).toBeInTheDocument();
    });

    it('zeigt ein erneut gesendetes großes Bild in jeder Nachricht an', () => {
        const foto = {
            id: 50,
            originalFilename: 'baustelle.jpg',
            mimeType: 'image/jpeg',
            sizeBytes: 250000, // über der Signatur-Logo-Grenze von 100 KB
            inline: false,
        };
        const thread = makeThread({
            focusedEmailId: 2,
            emails: [
                {
                    id: 1, subject: 'Foto', fromAddress: 'a@example.com', recipient: 'b@example.com',
                    sentAt: '2026-03-10T10:00:00', direction: 'OUT', snippet: 'Erstes Foto.',
                    attachments: [foto],
                },
                {
                    id: 2, subject: 'Foto', fromAddress: 'a@example.com', recipient: 'b@example.com',
                    sentAt: '2026-03-10T11:00:00', direction: 'OUT', snippet: 'Nochmal dasselbe Foto.',
                    attachments: [{ ...foto, id: 51 }],
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        expect(screen.getByText('baustelle.jpg')).toBeInTheDocument();
    });

    it('filtert Anhänge ohne Dateityp und ohne Größenangabe nicht weg', () => {
        const unbekannt = {
            id: 60,
            originalFilename: 'unbekannt.dat',
            sizeBytes: 0,
            inline: false,
        };
        const thread = makeThread({
            focusedEmailId: 2,
            emails: [
                {
                    id: 1, subject: 'Datei', fromAddress: 'a@example.com', recipient: 'b@example.com',
                    sentAt: '2026-03-10T10:00:00', direction: 'OUT', snippet: 'Erste Datei.',
                    attachments: [unbekannt],
                },
                {
                    id: 2, subject: 'Datei', fromAddress: 'a@example.com', recipient: 'b@example.com',
                    sentAt: '2026-03-10T11:00:00', direction: 'OUT', snippet: 'Dieselbe Datei nochmal.',
                    attachments: [{ ...unbekannt, id: 61 }],
                },
            ],
        });
        render(<EmailThreadView thread={thread} />);
        expect(screen.getByText('unbekannt.dat')).toBeInTheDocument();
    });

    it('leerer Thread zeigt keine Bubbles', () => {
        const thread: EmailThread = { rootEmailId: 0, focusedEmailId: 0, emails: [] };
        const { container } = render(<EmailThreadView thread={thread} />);
        // Kein div[role=button] mit Bubble-Klassen
        const bubbles = container.querySelectorAll('[role="button"][class*="rounded-2xl"]');
        expect(bubbles.length).toBe(0);
    });
});

describe('EmailThreadView – Allen antworten und CC', () => {
    it('bietet "Allen antworten" nur an, wenn es mehr Empfänger erreicht, und übergibt den Modus', () => {
        const onReply = vi.fn();
        const thread = makeThread();
        thread.emails[1] = { ...thread.emails[1], cc: 'erika@example.com' };
        render(<EmailThreadView thread={thread} onReply={onReply}
            canReplyAll={entry => !!entry.cc} />);
        fireEvent.click(screen.getByRole('button', { name: /Allen antworten/i }));
        expect(onReply).toHaveBeenCalledWith(expect.objectContaining({ id: 2 }), 'replyAll');
        fireEvent.click(screen.getByRole('button', { name: /^Antworten$/i }));
        expect(onReply).toHaveBeenLastCalledWith(expect.objectContaining({ id: 2 }), 'reply');
    });

    it('blendet "Allen antworten" ohne weitere Empfänger aus', () => {
        render(<EmailThreadView thread={makeThread()} onReply={vi.fn()} canReplyAll={() => false} />);
        expect(screen.queryByRole('button', { name: /Allen antworten/i })).not.toBeInTheDocument();
    });
});

describe('EmailThreadView – Absender eigener Mails', () => {
    /** Drei eigene Mails von derselben Adresse: zwei mit Namen A, danach eine mit Namen B. */
    it('nennt den Absender neu, wenn sich nur der Name ändert, sonst einmal je Block', () => {
        const eigene = (id: number, fromAnzeigename: string) => ({
            id, fromAnzeigename, fromAddress: 'info@example.com', sentAt: `2026-03-10T0${id}:00:00`,
            direction: 'OUT' as const, snippet: `Text ${id}`, attachments: [],
        });
        render(<EmailThreadView thread={{
            rootEmailId: 1, focusedEmailId: 99,
            emails: [eigene(1, 'Firma Mustermann'), eigene(2, 'Firma Mustermann'), eigene(3, 'Max Mustermann')],
        }} />);
        expect(screen.getAllByText('Firma Mustermann')).toHaveLength(1);
        expect(screen.getAllByText('Max Mustermann')).toHaveLength(1);
    });
});
