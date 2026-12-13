import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { SpamTagesgrenze } from './SpamTagesgrenze';
import { kiEinstellungen, spamFunktion } from '../../../../features/ki/kiTestdaten';
import type { KiFunktion } from '../../../../features/ki/kiEinstellungenApi';
import { antwort } from '../../../../features/telefon/telefonTestdaten';

function zeichne(f: KiFunktion = spamFunktion({ zugestimmt: true })) {
    const onAenderung = vi.fn();
    render(<ToastProvider><SpamTagesgrenze funktion={f} onAenderung={onAenderung} /></ToastProvider>);
    return { onAenderung };
}

const feld = () => screen.getByRole('textbox', { name: 'Höchstens so viele Prüfungen pro Tag' });

afterEach(() => vi.unstubAllGlobals());

describe('SpamTagesgrenze', () => {
    it('zeigt die Grenze und wie viel heute schon geprüft wurde', () => {
        zeichne(spamFunktion({ tageslimit: 1000, heuteVerbraucht: 12 }));
        expect(feld()).toHaveValue('1000');
        expect(screen.getByText('Heute geprüft: 12 von 1.000')).toBeInTheDocument();
    });

    it('sagt, wenn die Grenze für heute erreicht ist', () => {
        zeichne(spamFunktion({ tageslimit: 200, heuteVerbraucht: 200 }));
        expect(screen.getByText('Heute geprüft: 200 von 200')).toBeInTheDocument();
        expect(screen.getByText('Grenze für heute erreicht. Unklare E-Mails bleiben bis morgen mit Hinweis im Posteingang.')).toBeInTheDocument();
    });

    it('speichert eine neue Grenze und übernimmt den Stand des Servers', async () => {
        const stand = kiEinstellungen();
        const fetchMock = vi.fn(async () => antwort(stand));
        vi.stubGlobal('fetch', fetchMock);
        const { onAenderung } = zeichne();
        expect(screen.getByRole('button', { name: 'Grenze speichern' })).toBeDisabled();
        await userEvent.clear(feld());
        await userEvent.type(feld(), '500{Enter}');
        expect(fetchMock).toHaveBeenCalledWith('/api/settings/ki/funktionen/SPAM_PRUEFUNG/tageslimit',
            expect.objectContaining({ method: 'PUT', body: JSON.stringify({ tageslimit: 500 }) }));
        expect(onAenderung).toHaveBeenCalledWith(stand);
        expect(await screen.findByText('Höchstens 500 Prüfungen pro Tag gespeichert.')).toBeInTheDocument();
    });

    it('prüft vor dem Senden und erklärt den Fehler am Feld', async () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        zeichne();
        await userEvent.clear(feld());
        await userEvent.type(feld(), '9000');
        await userEvent.click(screen.getByRole('button', { name: 'Grenze speichern' }));
        expect(fetchMock).not.toHaveBeenCalled();
        expect(feld()).toHaveAttribute('aria-invalid', 'true');
        expect(feld()).toHaveAccessibleDescription(expect.stringContaining('Bitte eine ganze Zahl zwischen 0 und 5000 eingeben.'));
    });

    it('zeigt die Meldung des Servers, wenn er ablehnt', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ message: 'Bitte eine ganze Zahl zwischen 0 und 5000 eingeben.' }, 400)));
        const { onAenderung } = zeichne();
        await userEvent.clear(feld());
        await userEvent.type(feld(), '300{Enter}');
        expect(await screen.findAllByText('Bitte eine ganze Zahl zwischen 0 und 5000 eingeben.')).not.toHaveLength(0);
        expect(onAenderung).not.toHaveBeenCalled();
        expect(feld()).toHaveValue('300');
    });

    it('erklärt per Info-Knopf die Kosten und was bei erreichter Grenze passiert', async () => {
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Tagesgrenze' }));
        const popover = await screen.findByRole('dialog', { name: 'Tagesgrenze' });
        expect(popover).toHaveTextContent('Jede Prüfung kostet beim KI-Anbieter einen sehr kleinen Betrag, deutlich unter einem Cent. Die Grenze deckelt die Kosten pro Tag.');
        expect(popover).toHaveTextContent('Ist die Grenze erreicht, wird bis zum nächsten Tag keine E-Mail mehr an die KI geschickt. '
            + 'Unklare E-Mails bleiben dann mit dem Hinweis „Vielleicht Spam“ im Posteingang. Mit 0 wird die KI nie gefragt.');
    });
});
