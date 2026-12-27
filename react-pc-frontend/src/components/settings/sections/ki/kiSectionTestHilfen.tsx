import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { AuthProvider } from '../../../../auth/AuthContext';
import { ToastProvider } from '../../../ui/toast';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { BereichProbe } from '../../testHilfen';
import { KiSettingsSection } from '../KiSettingsSection';
import { antwort, aufrufe, stubbeFetch } from '../../../../features/telefon/telefonTestdaten';
import { admin, berechneFunktionen, kiEinstellungen, kiModellListe } from '../../../../features/ki/kiTestdaten';
import type { KiEigeneWahl, KiEinstellungen } from '../../../../features/ki/kiEinstellungenApi';

/** Nur Test-Schlüssel, nie echte. */
export const TEST_SCHLUESSEL = 'test-schluessel-123';

/**
 * Server mit Stand: Die KI-Endpunkte ändern ihn und schicken – wie das echte
 * Backend – den kompletten neuen Stand zurück. `/api/auth/me` meldet
 * „kiAktiv“, sobald irgendein Anbieter einen Schlüssel hat.
 */
export function stubbeServer(start: KiEinstellungen = kiEinstellungen(), modelle: () => Response = () => antwort(kiModellListe())) {
    let stand = start;
    const eigene: Record<string, KiEigeneWahl> = {};
    start.funktionen.forEach((f) => { if (f.eigeneWahl) eigene[f.funktion] = f.eigeneWahl; });
    const neu = (teil: Partial<KiEinstellungen>) => {
        const zwischen = { ...stand, ...teil };
        stand = { ...zwischen, funktionen: berechneFunktionen(zwischen.anbieter, zwischen.ersatzErlaubt, zwischen.anbieterListe, eigene) };
        return antwort(stand);
    };
    const aendereAnbieter = (typ: string, aenderung: (a: KiEinstellungen['anbieterListe'][number]) => KiEinstellungen['anbieterListe'][number]) =>
        neu({ anbieterListe: stand.anbieterListe.map((a) => (a.typ === typ ? aenderung(a) : a)) });

    const mock = stubbeFetch(
        (url) => (url.pathname === '/api/auth/me'
            ? antwort(admin({ kiAktiv: stand.anbieterListe.some((a) => a.schluesselGesetzt) }))
            : undefined),
        (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
        (url) => (url.pathname === '/api/settings/ki/modelle' ? modelle() : undefined),
        (url, init) => {
            if (url.pathname !== '/api/settings/ki') return undefined;
            if (init?.method === 'PUT') {
                const body = JSON.parse(String(init.body));
                if (!stand.anbieterListe.some((a) => a.typ === body.anbieter)) {
                    return antwort({ message: 'Diesen KI-Anbieter gibt es nicht.' }, 400);
                }
                return neu({ anbieter: body.anbieter, ersatzErlaubt: body.ersatzErlaubt });
            }
            return antwort(stand);
        },
        (url, init) => {
            const treffer = /^\/api\/settings\/ki\/funktionen\/([^/]+)$/.exec(url.pathname);
            if (!treffer || init?.method !== 'PUT') return undefined;
            const body = JSON.parse(String(init.body));
            if (body.anbieter) eigene[treffer[1]] = { anbieter: body.anbieter, modell: body.modell || null };
            else delete eigene[treffer[1]];
            return neu({});
        },
        (url, init) => {
            const treffer = /^\/api\/settings\/ki\/anbieter\/([^/]+)\/(schluessel|test|modelle)$/.exec(url.pathname);
            if (!treffer) return undefined;
            const [, typ, was] = treffer;
            const body = init?.body ? JSON.parse(String(init.body)) : null;
            if (was === 'schluessel' && init?.method === 'PUT') return aendereAnbieter(typ, (a) => ({ ...a, schluesselGesetzt: true }));
            if (was === 'schluessel' && init?.method === 'DELETE') return aendereAnbieter(typ, (a) => ({ ...a, schluesselGesetzt: false }));
            if (was === 'test') {
                return antwort(body?.apiKey === 'falsch'
                    ? { success: false, message: 'Der Schlüssel wurde abgelehnt.' }
                    : { success: true, message: 'Verbindung klappt. Alle Modelle gibt es bei Mistral.' });
            }
            if (was === 'modelle') {
                return aendereAnbieter(typ, (a) => ({
                    ...a,
                    modelle: a.modelle.map((m) => ({ ...m, modell: body?.[m.stufe] || m.standardModell })),
                }));
            }
            return undefined;
        },
    );
    return mock;
}

/** Server mit festen Antworten: GET liefert `vorher`, jede Änderung `nachher`. Für Fälle, die `stubbeServer` nicht nachrechnet. */
export function stubbeWechsel(vorher: KiEinstellungen, nachher: KiEinstellungen) {
    return stubbeFetch(
        (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
        (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
        (url, init) => (url.pathname.startsWith('/api/settings/ki') ? antwort(init?.method === 'PUT' ? nachher : vorher) : undefined),
    );
}

export function zeige(thema?: string) {
    return render(<ToastProvider><ConfirmProvider><AuthProvider><BereichProbe Bereich={KiSettingsSection} thema={thema} /></AuthProvider></ConfirmProvider></ToastProvider>);
}

export async function oeffne(thema: 'Anbieter' | 'Funktionen' | 'Webseiten-Anfragen') {
    await userEvent.click(await screen.findByRole('link', { name: new RegExp(`^${thema}`) }));
}

export function karte(typ: string) {
    return screen.getByTestId(`ki-anbieter-${typ}`);
}

export function funktionsZeile(name: string) {
    return within(screen.getByRole('list', { name: 'KI-Funktionen' })).getByRole('listitem', { name });
}

export function letzterBody(mock: ReturnType<typeof stubbeFetch>, pfad: string, methode: string) {
    const liste = aufrufe(mock, pfad, methode);
    return JSON.parse(String(liste[liste.length - 1][1]?.body));
}
