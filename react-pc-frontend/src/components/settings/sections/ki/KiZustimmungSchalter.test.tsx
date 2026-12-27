import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { KiZustimmungSchalter } from './KiZustimmungSchalter';
import { antwortFunktion, bwaFunktion, funktion, kiEinstellungen, spamFunktion, textFunktion } from '../../../../features/ki/kiTestdaten';
import type { KiEinstellungen, KiFunktion } from '../../../../features/ki/kiEinstellungenApi';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body), text: () => Promise.resolve(JSON.stringify(body)) } as Response;
}

function zeichne(f: KiFunktion) {
    const einstellungen: KiEinstellungen = kiEinstellungen({ anbieter: 'MISTRAL' });
    const onAenderung = vi.fn();
    render(<ToastProvider><ConfirmProvider>
        <KiZustimmungSchalter funktion={f} einstellungen={einstellungen} onAenderung={onAenderung} />
    </ConfirmProvider></ToastProvider>);
    return { onAenderung, einstellungen };
}

afterEach(() => vi.unstubAllGlobals());

describe('KiZustimmungSchalter – BWA', () => {
    it('fragt vor dem Einschalten mit dem Namen des Anbieters nach und speichert erst nach Ja', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        const { onAenderung } = zeichne(bwaFunktion({ zugestimmt: false }));
        const schalter = screen.getByRole('switch', { name: 'Einschalten' });
        expect(schalter).toHaveAttribute('aria-checked', 'false');
        await userEvent.click(schalter);
        expect(await screen.findByText('Die BWA geht dann als ganze PDF an Mistral. Darin stehen auch die Lohnkonten und oft Kunden und Lieferanten mit Namen und Beträgen. Das passiert nur, wenn sie auf dem eigenen Server nicht lesbar ist.')).toBeVisible();
        expect(fetchMock).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/BWA_AUSLESEN/zustimmung', expect.objectContaining({ method: 'PUT', body: JSON.stringify({ zugestimmt: true }) }));
        expect(onAenderung).toHaveBeenCalled();
        expect(await screen.findByText('Nicht lesbare BWAs gehen jetzt an Mistral.')).toBeVisible();
    });

    it('sendet nichts, wenn die Rückfrage abgebrochen wird', async () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        zeichne(bwaFunktion({ zugestimmt: false }));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        await userEvent.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('schaltet ohne Rückfrage aus', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(bwaFunktion({ zugestimmt: true }));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ zugestimmt: false });
        expect(await screen.findByText('Die BWA geht jetzt an keine KI mehr.')).toBeVisible();
    });

    it('erklärt per Info-Knopf, was rausgeht', async () => {
        zeichne(bwaFunktion({ zugestimmt: false }));
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: BWA an die KI schicken' }));
        expect(await screen.findByText(/auch Lohn- und Gehaltskonten und oft Kunden und Lieferanten mit Namen und Beträgen/)).toBeVisible();
        expect(screen.getByText(/Die Zustimmung gilt nur für Mistral\. Wählst du später einen anderen KI-Anbieter, ist der Schalter wieder aus\./)).toBeVisible();
    });
});

describe('KiZustimmungSchalter – Spam-Prüfung', () => {
    it('fragt vor dem Einschalten, was an den Anbieter geht, und meldet danach, wer prüft', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(spamFunktion({ zugestimmt: false }));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Unklare E-Mails an die KI schicken?' });
        expect(dialog).toHaveTextContent('Bei unklaren E-Mails gehen dann Absender, Betreff und die ersten rund 1.000 Zeichen Text an Mistral.');
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/SPAM_PRUEFUNG/zustimmung', expect.objectContaining({ method: 'PUT' }));
        expect(await screen.findByText('Unklare E-Mails prüft jetzt Mistral.')).toBeVisible();
    });

    it('erklärt per Info-Knopf Regeln, KI und was ohne Schalter passiert', async () => {
        zeichne(spamFunktion());
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Unklare E-Mails auf Spam prüfen' }));
        const popover = await screen.findByRole('dialog', { name: 'Unklare E-Mails auf Spam prüfen' });
        expect(popover).toHaveTextContent('Klare Fälle entscheidet das Programm selbst nach festen Regeln. Nur bei unklaren E-Mails fragt es die KI. '
            + 'Dafür gehen Absender, Betreff und die ersten rund 1.000 Zeichen Text an den KI-Anbieter, keine Anhänge.');
        expect(popover).toHaveTextContent('Ist sich die KI sicher, sortiert sie die E-Mail in Spam, Newsletter oder Posteingang. '
            + 'Wirkt eine E-Mail nach den Regeln schon ziemlich verdächtig, behält sie den Hinweis „Vielleicht Spam“, auch wenn die KI sie für echt hält. '
            + 'Ist die KI unsicher oder nicht erreichbar, bleibt die E-Mail mit dem Hinweis „Vielleicht Spam“ im Posteingang. '
            + 'E-Mails von bekannten Kunden und Lieferanten gehen nie an die KI. '
            + 'Passt der Absendername nicht zur Adresse, fragt das Programm die KI nicht: Eine neue E-Mail bleibt dann mit „Vielleicht Spam“ im Posteingang. '
            + 'Ausgeschaltet bleibt jede unklare E-Mail mit Hinweis im Posteingang.');
    });

    it('zeigt den Fehler des Servers und meldet keinen neuen Stand', async () => {
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => antwort({ message: 'Für Mistral ist kein Schlüssel hinterlegt.' }, 400)));
        const { onAenderung } = zeichne(spamFunktion({ zugestimmt: true }));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByText('Für Mistral ist kein Schlüssel hinterlegt.')).toBeVisible();
        expect(onAenderung).not.toHaveBeenCalled();
    });
});

describe('KiZustimmungSchalter – Signaturen', () => {
    const signatur = (zugestimmt: boolean) => funktion({ funktion: 'SIGNATUR_GESTALTEN', name: 'E-Mail-Signaturen gestalten', brauchtZustimmung: true, zugestimmt });

    it('nennt vor dem Einschalten Wunsch, Aufbau und Musterbilder und meldet das Ergebnis', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(signatur(false));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByRole('dialog', { name: 'Signaturen mit der KI gestalten?' }))
            .toHaveTextContent(/dein Wunsch, der Aufbau der Signatur mit Platzhaltern und die Musterbilder, die du hinzufügst, an Mistral\. Namen und anderer fest eingetippter Text gehen mit/);
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/SIGNATUR_GESTALTEN/zustimmung', expect.objectContaining({ method: 'PUT', body: JSON.stringify({ zugestimmt: true }) }));
        expect(await screen.findByText('Signaturen gestaltet jetzt Mistral nach deinen Wünschen.')).toBeVisible();
    });

    it('schaltet ohne Rückfrage aus und erklärt, was gleich bleibt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => antwort(kiEinstellungen())));
        zeichne(signatur(true));
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: E-Mail-Signaturen gestalten' }));
        expect(await screen.findByText(/Die Zustimmung gilt nur für Mistral.*Bestehende Signaturen bleiben gleich.*eigenes HTML/)).toBeVisible();
        expect(screen.getByText(/ersetzt das Programm vorher, soweit es sie erkennt\. Namen und anderer fest eingetippter Text gehen mit/)).toBeVisible();
        await userEvent.keyboard('{Escape}');
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByText('Die KI-Hilfe für Signaturen ist aus. Bestehende Signaturen bleiben gleich.')).toBeVisible();
    });
});

describe('KiZustimmungSchalter – unbekannte Funktion', () => {
    it('fragt mit dem Namen der Funktion nach und zeigt keinen leeren Info-Knopf', async () => {
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => antwort(kiEinstellungen())));
        zeichne(funktion({ funktion: 'NEU', name: 'Etwas Neues', brauchtZustimmung: true }));
        expect(screen.queryByRole('button', { name: /^Mehr zu:/ })).toBeNull();
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByRole('dialog', { name: '„Etwas Neues“ einschalten?' })).toBeVisible();
    });
});

const AUSTAUSCH = 'Bekannte Namen, Adressen, Telefonnummern und Belegnummern tauscht das Programm vorher gegen Beispiele wie Max Mustermann aus '
    + 'und setzt danach die echten wieder ein. Einen Namen, den das Programm nicht kennt, kann es übersehen.';

describe('KiZustimmungSchalter – E-Mail-Antworten', () => {
    it('sagt in der Rückfrage, was rausgeht und was übersehen werden kann, und schaltet erst nach Ja ein', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(antwortFunktion());
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        const dialog = await screen.findByRole('dialog', { name: 'E-Mail-Antworten von der KI vorschlagen lassen?' });
        expect(dialog).toHaveTextContent(`Klickst du beim Antworten auf „Antwort schreiben“, gehen die Mail, auf die du antwortest, der Betreff und deine Stichworte an Mistral. ${AUSTAUSCH}`);
        expect(fetchMock).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/EMAIL_ANTWORT/zustimmung', expect.objectContaining({ method: 'PUT' }));
        expect(await screen.findByText('E-Mail-Antworten schlägt jetzt Mistral vor.')).toBeVisible();
    });

    it('erklärt per Info-Knopf dasselbe wie am Knopf im Mailformular', async () => {
        zeichne(antwortFunktion());
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: E-Mail-Antworten vorschlagen' }));
        const popover = await screen.findByRole('dialog', { name: 'E-Mail-Antworten vorschlagen' });
        expect(popover).toHaveTextContent(AUSTAUSCH);
        expect(popover).toHaveTextContent('Du bekommst zwei bis drei Antworten zur Auswahl. Gesendet wird nichts, bis du selbst auf Senden klickst.');
    });
});

describe('KiZustimmungSchalter – E-Mail-Texte', () => {
    const RAUSGABE = 'Klickst du auf „Text verbessern“, geht dein eigener Text an Mistral, bei einer Antwort auch die zitierte Mail. '
        + 'Text aus der Vorlage und Tabellen gehen nicht mit. Nur beim Senden einer Bestellung geht der ganze Text im Nachrichtenfeld mit. ' + AUSTAUSCH;

    it('sagt in der Rückfrage, was rausgeht und was nicht, und schaltet erst nach Ja ein', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(kiEinstellungen()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne(textFunktion());
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByRole('dialog', { name: 'E-Mail-Texte von der KI verbessern lassen?' })).toHaveTextContent(RAUSGABE);
        expect(fetchMock).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Einschalten' }));
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/EMAIL_TEXT/zustimmung', expect.objectContaining({ method: 'PUT', body: JSON.stringify({ zugestimmt: true }) }));
        expect(await screen.findByText('E-Mail-Texte verbessert jetzt Mistral.')).toBeVisible();
    });

    it('erklärt per Info-Knopf Rausgabe, Rückgängig und die Bindung an den Anbieter', async () => {
        zeichne(textFunktion());
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: E-Mail-Texte verbessern' }));
        const popover = await screen.findByRole('dialog', { name: 'E-Mail-Texte verbessern' });
        expect(popover).toHaveTextContent(RAUSGABE);
        expect(popover).toHaveTextContent('Die KI ändert nur etwas, wenn du auf den Knopf klickst. Mit Rückgängig holst du deinen Text zurück. '
            + 'Die Zustimmung gilt nur für Mistral. Wählst du später einen anderen KI-Anbieter, ist der Schalter wieder aus.');
    });

    it('schaltet ohne Rückfrage aus', async () => {
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => antwort(kiEinstellungen())));
        zeichne(textFunktion({ zugestimmt: true }));
        await userEvent.click(screen.getByRole('switch', { name: 'Einschalten' }));
        expect(await screen.findByText('Die KI verbessert keine E-Mail-Texte mehr.')).toBeVisible();
    });
});
