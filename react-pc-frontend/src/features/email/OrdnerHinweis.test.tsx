import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { OrdnerHinweis } from './OrdnerHinweis';

/** Öffnet den Info-Knopf des Ordners und liefert das Popover. */
async function oeffneInfo(titel: string) {
    await userEvent.setup().click(screen.getByRole('button', { name: `Mehr zu: ${titel}` }));
    return screen.findByRole('dialog', { name: titel });
}

describe('OrdnerHinweis', () => {
    it.each([
        ['spam', 'Spam', 'Hier landet, was als Spam erkannt oder von dir so markiert wurde. '
            + 'Nach 30 Tagen werden E-Mails hier ausgeblendet, gelöscht wird nichts.'],
        ['newsletter', 'Newsletter', 'Hier landen Werbung und Rundschreiben. Nach 30 Tagen werden sie ausgeblendet, gelöscht wird nichts.'],
        ['trash', 'Papierkorb', 'Gelöschte E-Mails bleiben 30 Tage hier sichtbar. '
            + 'Danach werden sie ausgeblendet, das Programm löscht keine E-Mail endgültig.'],
    ] as const)('sagt im Ordner %s, dass nach 30 Tagen nur ausgeblendet wird, mit Info-Knopf daneben', (ordner, titel, hinweis) => {
        render(<OrdnerHinweis ordner={ordner} />);
        expect(screen.getByText(hinweis)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: `Mehr zu: ${titel}` })).toBeInTheDocument();
    });

    it('erklärt im Spam-Ordner Server-Abgleich, Schutz zugeordneter Mails, „Kein Spam“ und die Suche', async () => {
        render(<OrdnerHinweis ordner="spam" />);
        const popover = await oeffneInfo('Spam');
        expect(popover).toHaveTextContent('Was passiert im Hintergrund?');
        expect(popover).toHaveTextContent('verschiebt sie auch auf dem Mail-Server in den Spam-Ordner, sofern ein Admin das beim Postfach '
            + 'nicht ausgeschaltet hat (Einstellungen → E-Mail → Postfächer).');
        expect(popover).toHaveTextContent('E-Mails von gesperrten Absendern kommen ebenfalls hierher.');
        expect(popover).toHaveTextContent('E-Mails, die zu einem Projekt, einer Anfrage oder einem Lieferanten gehören, kommen nie in den Spam.');
        expect(popover).toHaveTextContent('Was bewirkt das?');
        expect(popover).toHaveTextContent('Mit „Kein Spam“ kommt die E-Mail zurück in den Posteingang, und eine Sperre des Absenders wird aufgehoben.');
        expect(popover).toHaveTextContent('Trägst du den Absender als Kunden oder Lieferanten ein, kommen seine automatisch aussortierten E-Mails von selbst zurück.');
        expect(popover).toHaveTextContent('Ältere E-Mails findest du weiter über die Suche.');
    });

    it('erklärt im Newsletter-Ordner Erkennung, Glocke und Suche', async () => {
        render(<OrdnerHinweis ordner="newsletter" />);
        const popover = await oeffneInfo('Newsletter');
        expect(popover).toHaveTextContent('Auf dem Mail-Server bleiben sie im Posteingang.');
        expect(popover).toHaveTextContent('Mit „Kein Newsletter“ kommt die E-Mail zurück in den Posteingang. '
            + 'Ältere findest du weiter über die Suche. In der Glocke tauchen Newsletter nicht auf.');
    });

    it('öffnet die Papierkorb-Info per Tastatur, nennt „Wiederherstellen“ und die Suche, schließt mit Escape', async () => {
        const user = userEvent.setup();
        render(<OrdnerHinweis ordner="trash" />);
        const knopf = screen.getByRole('button', { name: 'Mehr zu: Papierkorb' });
        knopf.focus();
        await user.keyboard('{Enter}');
        const popover = await screen.findByRole('dialog', { name: 'Papierkorb' });
        expect(popover).toHaveTextContent('Löschen legt die E-Mail nur im Programm in den Papierkorb. Auf dem Mail-Server bleibt sie dort, wo sie liegt.');
        expect(popover).toHaveTextContent('Mit „Wiederherstellen“ liegt die E-Mail wieder in ihrem alten Ordner. '
            + 'Ältere E-Mails findest du weiter über die Suche und kannst sie von dort wiederherstellen.');
        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog', { name: 'Papierkorb' })).toBeNull();
        expect(knopf).toHaveFocus();
    });

    it('zeigt im Posteingang keinen Hinweis', () => {
        const { container } = render(<OrdnerHinweis ordner="inbox" />);
        expect(container).toBeEmptyDOMElement();
    });
});
