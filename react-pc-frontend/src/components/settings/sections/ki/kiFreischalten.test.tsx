import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../../../../auth/AuthContext';
import { KiStilMenue } from '../../../../features/email/KiStilMenue';
import { AntwortSchreiben } from '../../../../features/email/ki/AntwortSchreiben';
import { admin, antwortFunktion, kiEinstellungen, mistral, textFunktion } from '../../../../features/ki/kiTestdaten';
import { KI_AUS_ERKLAERUNG } from '../../../../features/ki/useKiAktiv';
import { antwort, stubbeFetch } from '../../../../features/telefon/telefonTestdaten';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { ToastProvider } from '../../../ui/toast';
import { BereichProbe } from '../../testHilfen';
import { KiSettingsSection } from '../KiSettingsSection';

/** Beide E-Mail-Knöpfe neben den Einstellungen: Was der Admin einschaltet, muss dort ohne neue Anmeldung ankommen. */
function stubbeServer() {
    const zugestimmt = new Set<string>();
    const stand = () => kiEinstellungen({
        anbieter: 'MISTRAL',
        anbieterListe: [mistral({ schluesselGesetzt: true })],
        funktionen: [textFunktion, antwortFunktion].map(baue => baue({ zugestimmt: zugestimmt.has(baue().funktion) })),
    });
    stubbeFetch(
        url => (url.pathname === '/api/auth/me' ? antwort(admin({ kiAktiv: true, kiFunktionen: [...zugestimmt] })) : undefined),
        url => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
        url => (url.pathname === '/api/settings/ki' ? antwort(stand()) : undefined),
        (url, init) => {
            const treffer = /^\/api\/settings\/ki\/funktionen\/([^/]+)\/zustimmung$/.exec(url.pathname);
            if (!treffer) return undefined;
            if (JSON.parse(String(init?.body)).zugestimmt) zugestimmt.add(treffer[1]);
            else zugestimmt.delete(treffer[1]);
            return antwort(stand());
        },
    );
}

afterEach(() => vi.unstubAllGlobals());

describe('KI-Knöpfe im E-Mail-Formular und der Schalter in den Einstellungen', () => {
    it.each([
        ['Text verbessern', 'E-Mail-Texte verbessern'],
        ['Antwort schreiben', 'E-Mail-Antworten vorschlagen'],
    ])('„%s“ ist gesperrt, wird mit dem Einschalten sofort frei und mit dem Ausschalten wieder gesperrt', async (knopfName, funktionsName) => {
        stubbeServer();
        render(<ToastProvider><ConfirmProvider><AuthProvider>
            <BereichProbe Bereich={KiSettingsSection} thema="funktionen" />
            <KiStilMenue isLoading={false} hatVerlauf={() => false} onWaehlen={vi.fn()} />
            <AntwortSchreiben anfrage={vi.fn()} onUebernehmen={vi.fn()} />
        </AuthProvider></ConfirmProvider></ToastProvider>);
        const zeile = await screen.findByRole('listitem', { name: funktionsName });
        const schalter = () => zeile.querySelector<HTMLElement>('[role="switch"]')!;
        const knopf = () => screen.getByRole('button', { name: knopfName });
        expect(knopf()).toBeDisabled();
        expect(knopf()).toHaveAccessibleDescription(KI_AUS_ERKLAERUNG);

        await userEvent.click(schalter());
        await userEvent.click(await screen.findByRole('button', { name: 'Einschalten' }));
        await waitFor(() => expect(knopf()).toBeEnabled());
        expect(knopf()).not.toHaveAccessibleDescription();

        await userEvent.click(schalter());
        await waitFor(() => expect(knopf()).toBeDisabled());
    });
});
