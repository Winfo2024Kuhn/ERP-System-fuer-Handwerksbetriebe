import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { EmailSammelLeiste, type EmailSammelLeisteProps } from './EmailSammelLeiste';

function zeige(teil: Partial<EmailSammelLeisteProps> = {}) {
    const props: EmailSammelLeisteProps = {
        anzahl: 3, ordner: 'inbox', wiederherstellbar: 0, loeschbar: 3, spamFaehig: 3,
        onZuordnen: vi.fn(), onWiederherstellen: vi.fn(), onVerschieben: vi.fn(), onEinordnen: vi.fn(),
        onSperren: vi.fn(), onLoeschen: vi.fn(), onAuswahlAufheben: vi.fn(),
        ...teil,
    };
    render(<EmailSammelLeiste {...props} />);
    return props;
}

/** Beschriftungen der Einordnungs-Knöpfe in ihrer Reihenfolge. */
const einordnung = () => screen.getAllByRole('button').map(knopf => knopf.textContent ?? '')
    .filter(text => /^(Kein Spam|Kein Newsletter|Newsletter bestätigen|Als Spam markieren) \(/.test(text));

describe('EmailSammelLeiste', () => {
    it('nennt die Anzahl und spricht den Nutzer mit „du“ an', () => {
        zeige();
        expect(screen.getByText('3 E-Mails ausgewählt')).toBeInTheDocument();
        expect(screen.getByText('Wähle eine Aktion für die ausgewählten E-Mails.')).toBeInTheDocument();
    });

    it('zeigt im Newsletter-Ordner dieselben Knöpfe in derselben Reihenfolge wie der Kopf der Mail', async () => {
        const user = userEvent.setup();
        const props = zeige({ ordner: 'newsletter', spamFaehig: 2 });
        expect(einordnung()).toEqual(['Kein Newsletter (3)', 'Newsletter bestätigen (3)', 'Als Spam markieren (2)']);
        await user.click(screen.getByRole('button', { name: 'Newsletter bestätigen (3)' }));
        expect(props.onEinordnen).toHaveBeenCalledWith('newsletterBestaetigen');
    });

    it('zeigt im Spam-Ordner nur „Kein Spam“', () => {
        zeige({ ordner: 'spam' });
        expect(einordnung()).toEqual(['Kein Spam (3)']);
    });

    it.each([
        ['spam', 'Kein Spam (3)'],
        ['newsletter', 'Kein Newsletter (3)'],
    ] as const)('macht im Ordner %s „%s“ zum einzigen Hauptknopf', (ordner, name) => {
        zeige({ ordner });
        expect(screen.getByRole('button', { name })).toHaveClass('bg-rose-600');
        expect(screen.getAllByRole('button').filter(knopf => knopf.classList.contains('bg-rose-600'))).toHaveLength(1);
    });

    it('lässt „Als Spam markieren“ im Posteingang als Nebenknopf', () => {
        zeige();
        expect(screen.getByRole('button', { name: 'Als Spam markieren (3)' })).not.toHaveClass('bg-rose-600');
    });

    it('lässt „Als Spam markieren“ weg, wenn alle markierten Mails zugeordnet sind', () => {
        zeige({ spamFaehig: 0 });
        expect(einordnung()).toEqual([]);
        expect(screen.getByRole('button', { name: 'Absender sperren (3)' })).toBeInTheDocument();
    });

    it('macht „Wiederherstellen“ im Papierkorb zum Hauptknopf und bietet kein Löschen an', async () => {
        const user = userEvent.setup();
        const props = zeige({ ordner: 'trash', wiederherstellbar: 3, loeschbar: 0 });
        const knopf = screen.getByRole('button', { name: 'Wiederherstellen (3)' });
        expect(knopf).toHaveClass('bg-rose-600');
        expect(screen.queryByRole('button', { name: /In Papierkorb/ })).toBeNull();
        expect(einordnung()).toEqual([]);
        await user.click(knopf);
        expect(props.onWiederherstellen).toHaveBeenCalledTimes(1);
    });

    it('bietet bei gemischter Suche beides an: Wiederherstellen für Gelöschte, Papierkorb für den Rest', () => {
        zeige({ wiederherstellbar: 1, loeschbar: 2 });
        expect(screen.getByRole('button', { name: 'Wiederherstellen (1)' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'In Papierkorb (2)' })).toBeInTheDocument();
    });

    it('verschiebt in jeden anderen Ordner und hebt die Auswahl auf', async () => {
        const user = userEvent.setup();
        const props = zeige({ ordner: 'newsletter' });
        expect(screen.queryByRole('button', { name: 'Newsletter' })).toBeNull();
        await user.click(screen.getByRole('button', { name: 'Posteingang' }));
        expect(props.onVerschieben).toHaveBeenCalledWith('inbox');
        await user.click(screen.getByRole('button', { name: 'Auswahl aufheben' }));
        expect(props.onAuswahlAufheben).toHaveBeenCalledTimes(1);
    });

    it('zeigt im Gesendet-Ordner weder Zuordnen, Verschieben, Einordnen noch Sperren', () => {
        zeige({ ordner: 'sent' });
        expect(screen.queryByRole('button', { name: /Zuordnen|Posteingang|Absender sperren|Spam/ })).toBeNull();
        expect(screen.getByRole('button', { name: 'In Papierkorb (3)' })).toBeInTheDocument();
    });
});
