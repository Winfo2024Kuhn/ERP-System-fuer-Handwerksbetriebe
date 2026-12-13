import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { OrdnerHinweis } from './OrdnerHinweis';

describe('OrdnerHinweis', () => {
    it.each([
        ['spam', 'Spam', 'Hier landet, was als Spam erkannt oder von dir so markiert wurde. Es wird nichts gelöscht.'],
        ['newsletter', 'Newsletter', 'Hier landen Werbung und Rundschreiben. Es wird nichts gelöscht.'],
        ['trash', 'Papierkorb', 'Gelöschte E-Mails bleiben hier liegen. Das Programm löscht keine E-Mail endgültig.'],
    ] as const)('sagt im Ordner %s, dass nichts gelöscht wird, mit Info-Knopf daneben', (ordner, titel, hinweis) => {
        render(<OrdnerHinweis ordner={ordner} />);
        expect(screen.getByText(hinweis)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: `Mehr zu: ${titel}` })).toBeInTheDocument();
        expect(screen.queryByText(/30 Tage/)).toBeNull();
    });

    it('erklärt im Spam-Ordner das Verschieben auf dem Mail-Server und das Aufheben der Sperre', async () => {
        const user = userEvent.setup();
        render(<OrdnerHinweis ordner="spam" />);
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Spam' }));
        const popover = await screen.findByRole('dialog', { name: 'Spam' });
        expect(popover).toHaveTextContent('Was passiert im Hintergrund?');
        expect(popover).toHaveTextContent('verschiebt sie auch auf dem Mail-Server in den Spam-Ordner, sofern ein Admin das beim Postfach '
            + 'nicht ausgeschaltet hat (Einstellungen → E-Mail → Postfächer)');
        expect(popover).toHaveTextContent('E-Mails von gesperrten Absendern kommen ebenfalls hierher.');
        expect(popover).toHaveTextContent('E-Mails, die zu einem Projekt, einer Anfrage oder einem Lieferanten gehören, '
            + 'bleiben immer dort und kommen nie in den Spam, auch nicht von gesperrten Absendern.');
        expect(popover).toHaveTextContent('Was bewirkt das?');
        expect(popover).toHaveTextContent('eine Sperre des Absenders wird aufgehoben. Gelöscht wird hier nichts, auch nicht nach längerer Zeit.');
    });

    it('erklärt im Newsletter-Ordner, dass die Mails auf dem Mail-Server im Posteingang bleiben', async () => {
        const user = userEvent.setup();
        render(<OrdnerHinweis ordner="newsletter" />);
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Newsletter' }));
        const popover = await screen.findByRole('dialog', { name: 'Newsletter' });
        expect(popover).toHaveTextContent('Auf dem Mail-Server bleiben sie im Posteingang.');
        expect(popover).toHaveTextContent('Mit „Kein Newsletter“ kommt die E-Mail zurück in den Posteingang. Gelöscht wird hier nichts.');
    });

    it('öffnet die Papierkorb-Info per Tastatur, nennt „Wiederherstellen“ und schließt mit Escape', async () => {
        const user = userEvent.setup();
        render(<OrdnerHinweis ordner="trash" />);
        const knopf = screen.getByRole('button', { name: 'Mehr zu: Papierkorb' });
        knopf.focus();
        await user.keyboard('{Enter}');
        const popover = await screen.findByRole('dialog', { name: 'Papierkorb' });
        expect(popover).toHaveTextContent('Löschen legt die E-Mail nur im Programm in den Papierkorb. Auf dem Mail-Server bleibt sie dort, wo sie liegt.');
        expect(popover).toHaveTextContent('Mit „Wiederherstellen“ liegt die E-Mail wieder in ihrem alten Ordner.');
        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: 'Papierkorb' })).toBeNull();
        expect(knopf).toHaveFocus();
    });

    it('zeigt im Posteingang keinen Hinweis', () => {
        const { container } = render(<OrdnerHinweis ordner="inbox" />);
        expect(container).toBeEmptyDOMElement();
    });
});
