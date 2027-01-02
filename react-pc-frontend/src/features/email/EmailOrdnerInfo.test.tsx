import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { EmailOrdnerInfo } from './EmailOrdnerInfo';
import type { FolderType } from './emailCenterModel';

/** Zeigt den Ordner und öffnet sein (i). */
async function oeffneInfo(ordner: FolderType, titel: string) {
    render(<EmailOrdnerInfo ordner={ordner} />);
    await userEvent.setup().click(screen.getByRole('button', { name: `Mehr zu: ${titel}` }));
    return screen.findByRole('dialog', { name: titel });
}

describe('EmailOrdnerInfo', () => {
    it.each([
        ['spam', 'Spam', 'Hier landet, was als Spam erkannt oder von dir so markiert wurde. '
            + 'Nach 30 Tagen werden E-Mails hier ausgeblendet, gelöscht wird nichts.'],
        ['newsletter', 'Newsletter', 'Hier landen Werbung und Rundschreiben. Nach 30 Tagen werden sie ausgeblendet, gelöscht wird nichts.'],
        ['trash', 'Papierkorb', 'Gelöschte E-Mails bleiben 30 Tage hier sichtbar. '
            + 'Danach werden sie ausgeblendet, das Programm löscht keine E-Mail endgültig.'],
    ] as const)('sagt im Ordner %s, dass nach 30 Tagen nur ausgeblendet wird', async (ordner, titel, hinweis) => {
        expect(await oeffneInfo(ordner, titel)).toHaveTextContent(hinweis);
    });

    it('erklärt im Spam-Ordner Server-Abgleich, Schutz zugeordneter Mails, „Kein Spam“ und die Suche', async () => {
        const popover = await oeffneInfo('spam', 'Spam');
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
        const popover = await oeffneInfo('newsletter', 'Newsletter');
        expect(popover).toHaveTextContent('Auf dem Mail-Server bleiben sie im Posteingang.');
        expect(popover).toHaveTextContent('Mit „Kein Newsletter“ kommt die E-Mail zurück in den Posteingang. '
            + 'Ältere findest du weiter über die Suche. In der Glocke tauchen Newsletter nicht auf.');
    });

    it('öffnet die Papierkorb-Info per Tastatur, nennt „Wiederherstellen“ und die Suche, schließt mit Escape', async () => {
        const user = userEvent.setup();
        render(<EmailOrdnerInfo ordner="trash" />);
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

    it('erklärt Entwürfe und „Nicht zugeordnet“', async () => {
        expect(await oeffneInfo('drafts', 'Entwürfe')).toHaveTextContent('Du siehst nur deine eigenen Entwürfe. Admins sehen alle.');
        expect(await oeffneInfo('unassigned', 'Nicht zugeordnet')).toHaveTextContent('Mails von unbekannten Absendern bleiben im Posteingang.');
    });

    it('erklärt im Posteingang, dass „gelesen“ nur für den eigenen Benutzer gilt', async () => {
        const popover = await oeffneInfo('inbox', 'Posteingang');
        expect(popover).toHaveTextContent('Gelesen gilt nur für dich');
        expect(popover).toHaveTextContent('Das Programm merkt sich für jeden Benutzer einzeln, welche E-Mails er schon geöffnet hat.');
        expect(popover).toHaveTextContent('Öffnest du eine Mail oder wählst „Alle als gelesen markieren“, ist sie nur bei dir gelesen.');
        expect(popover).toHaveTextContent('ihre Glocke meldet sie weiter, bis sie sie selbst öffnen.');
        expect(popover).toHaveTextContent('Gesendete Mails gelten immer als gelesen.');
    });

    it.each([['sent', 'Gesendet'], ['drafts', 'Entwürfe']] as const)('lässt den Lese-Status im Ordner %s weg', async (ordner, titel) => {
        expect(await oeffneInfo(ordner, titel)).not.toHaveTextContent('Gelesen gilt nur für dich');
    });

    it.each([['inbox', 'Posteingang'], ['sent', 'Gesendet'], ['drafts', 'Entwürfe'], ['spam', 'Spam'], ['projects', 'Projekte']] as const)(
        'erklärt im Ordner %s den Abruf', async (ordner, titel) => {
            const popover = await oeffneInfo(ordner, titel);
            expect(popover).toHaveTextContent('E-Mails abrufen');
            expect(popover).toHaveTextContent('Das Programm fragt deine Postfächer ungefähr jede Minute ab. Mit dem Knopf neben der Suche '
                + 'passiert das sofort. Auf dem Mail-Server wird dabei nichts gelöscht.');
        });
});
