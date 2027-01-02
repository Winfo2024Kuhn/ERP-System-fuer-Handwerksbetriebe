import type { Page } from '@playwright/test';
import { json } from './postfaecher';

/**
 * Stub für „Abwesenheit“ (`/api/email/abwesenheit`), „Urlaubsanträge“ (`/api/mein-urlaub`,
 * `/api/urlaub/antraege/seite`) und die Glocke. Merkt sich, was gespeichert wurde, damit ein ganzer Ablauf läuft.
 * Der Status kommt wie beim echten Server von hier. Nur Dummy-Daten (DSGVO).
 */

/** „Heute“ in den Specs, damit Datum und Bilder immer gleich sind. */
export const HEUTE = '2026-12-01';

type Eintrag = Record<string, unknown> & { id: number; von: string; bis: string; aktiv: boolean };

const SIGNATUR = '<table cellpadding="0" cellspacing="0" style="font-family:Arial,sans-serif;font-size:13px;color:#334155"><tr><td style="border-left:3px solid #e11d48;padding-left:12px"><strong>Max Mustermann</strong><br>Metallbaumeister<br>Musterbetrieb GmbH<br>Musterstraße 1, 12345 Musterstadt<br>Tel. 01234 567890</td></tr></table>';
const VORSCHLAG = {
    betreff: 'Automatische Antwort: {{subject}}',
    nachricht: '<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Ich bin vom {{start}} bis {{ende}} nicht erreichbar. Danach melde ich mich so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>',
};
const VORSCHLAG_BETRIEB = {
    ...VORSCHLAG,
    nachricht: '<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Unser Betrieb ist vom {{start}} bis {{ende}} geschlossen. Danach melden wir uns so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>',
};
const POSTFACH = { id: 7, emailAdresse: 'max.mustermann@example.com', anzeigename: 'Max Mustermann' };
const INFO = { id: 3, emailAdresse: 'info@example.com', anzeigename: 'Musterbetrieb' };
const BEWERBUNG = { id: 4, emailAdresse: 'bewerbung@example.com', anzeigename: 'Bewerbungen' };

const status = (e: { von: string; bis: string; aktiv: boolean }) =>
    (e.bis < HEUTE ? 'ABGELAUFEN' : !e.aktiv ? 'AUS' : e.von <= HEUTE ? 'AKTIV' : 'GEPLANT');
const mitStatus = (e: Eintrag) => ({ ...e, status: status(e) });

export const abwesenheit = (teil: Partial<Eintrag> = {}): Eintrag => ({
    id: 21, von: '2026-12-23', bis: '2027-01-10', aktiv: true, signaturAnhaengen: true, ...VORSCHLAG, ...teil,
});

const BENUTZER = [
    { profilId: 1, name: 'Erika Musterfrau', emailAdresse: 'erika.musterfrau@example.com', postfachHinweis: null, naechste: { von: '2026-11-28', bis: '2026-12-06', status: 'AKTIV' } },
    { profilId: 2, name: 'Max Mustermann', emailAdresse: 'max.mustermann@example.com', postfachHinweis: null, naechste: { von: '2026-12-23', bis: '2027-01-10', status: 'GEPLANT' } },
    { profilId: 3, name: 'Moritz Muster', emailAdresse: 'moritz.muster@example.com', postfachHinweis: null, naechste: null },
    { profilId: 4, name: 'Petra Platzhalter', emailAdresse: null, postfachHinweis: 'KEIN_POSTFACH', naechste: null },
    { profilId: 5, name: 'Rechnungsprüfung', emailAdresse: 'rechnungen@example.com', postfachHinweis: 'ANTWORTET_NICHT', naechste: null },
];

const VORSCHLAG_MELDUNG = {
    id: 'ABWESENHEIT_VORSCHLAG:3', type: 'ABWESENHEIT_VORSCHLAG', title: 'Dein Urlaub ist genehmigt',
    subtitle: '23.12.2026 bis 10.01.2027. Abwesenheit einstellen?', timestamp: '2026-11-30T09:12:00', art: 'ZU_TUN', wegklicken: 'ERLEDIGT',
    link: '/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10',
};
const ENTSCHEIDUNG_MELDUNG = {
    id: 'MEIN_URLAUB_ENTSCHEIDUNG:2:ABGELEHNT', type: 'MEIN_URLAUB_ENTSCHEIDUNG', title: 'Dein Urlaub wurde abgelehnt',
    subtitle: '14.12.2026 bis 18.12.2026', timestamp: '2026-11-27T15:40:00', link: '/urlaubsantraege?ansicht=meine',
};

export interface AbwesenheitStub {
    /** Alles, was geschrieben wurde: „POST /meine“, „DELETE /betrieb/21“ … */
    geschrieben: { weg: string; body: Record<string, unknown> | null }[];
}

interface Optionen {
    admin?: boolean;
    eintraege?: Eintrag[];
    vergangene?: Eintrag[];
    betrieb?: Eintrag[];
    firmenurlaub?: { von: string; bis: string; status: string } | null;
    postfachHinweis?: 'KEIN_POSTFACH' | 'ANTWORTET_NICHT' | null;
    /** Meldungen in der Glocke; der Vorschlag verschwindet, sobald eine Abwesenheit gespeichert ist. */
    glocke?: boolean;
    speicherFehler?: string;
    antraege?: Record<string, unknown>[];
    /** Anträge aller, nur für Admins (`/api/urlaub/antraege/seite`). */
    alleAntraege?: Record<string, unknown>[];
    rueckzuege?: Record<string, unknown>[];
    /** Wie bei Chefs: Der Antrag ist sofort genehmigt. */
    sofortGenehmigt?: boolean;
    /** Resturlaub in der Vorschau. */
    verbleibend?: number;
}

export async function stubbeAbwesenheit(page: Page, optionen: Optionen = {}): Promise<AbwesenheitStub> {
    const stub: AbwesenheitStub = { geschrieben: [] };
    const eintraege = [...(optionen.eintraege ?? [])];
    const betrieb = [...(optionen.betrieb ?? [])];
    const antraege = (optionen.antraege ?? []).map((a) => ({ ...a }));
    let rueckzuege = [...(optionen.rueckzuege ?? [])];
    const verbleibend = optionen.verbleibend ?? 20;
    let naechsteId = 100;
    let weggeklickt: string[] = [];
    const seite = (liste: unknown[]) => ({ eintraege: liste, gesamt: liste.length, seite: 0, seitenGroesse: 25 });
    const speichere = (liste: Eintrag[], body: Record<string, unknown>) => {
        const neu = { ...body, id: (body.id as number | null) ?? naechsteId++ } as Eintrag;
        const stelle = liste.findIndex((e) => e.id === neu.id);
        if (stelle >= 0) liste[stelle] = neu; else liste.push(neu);
        return mitStatus(neu);
    };

    await page.clock.setFixedTime(new Date(`${HEUTE}T09:00:00`));
    await page.route('**/api/**', async (route) => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const methode = anfrage.method();
        const body = (methode === 'POST' || methode === 'PUT') && anfrage.postData() ? anfrage.postDataJSON() as Record<string, unknown> : null;
        if (pfad === '/api/auth/me') return json(route, { id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: optionen.admin ? ['ADMIN'] : [], admin: !!optionen.admin, requiresInitialSetup: false });

        if (pfad === '/api/notifications/erledigt') { weggeklickt = [...weggeklickt, ...body!.ids as string[]]; return route.fulfill({ status: 204 }); }
        if (pfad === '/api/notifications/summary') {
            const items = optionen.glocke ? [...(eintraege.length ? [] : [VORSCHLAG_MELDUNG]), ENTSCHEIDUNG_MELDUNG].filter((i) => !weggeklickt.includes(i.id)) : [];
            const zuTunCount = items.filter((i) => i === VORSCHLAG_MELDUNG).length;
            return json(route, { totalCount: items.length, zuTunCount, categories: items.length ? [{ type: 'MEIN_URLAUB', label: 'Meine Anträge', count: items.length, zuTunCount, icon: 'Plane', link: '/urlaubsantraege?ansicht=meine' }] : [], recentItems: items });
        }

        const teil = pfad.replace('/api/email/abwesenheit', '');
        if (teil !== pfad) {
            if (methode !== 'GET') stub.geschrieben.push({ weg: `${methode} ${teil}`, body });
            if (methode === 'DELETE') return route.fulfill({ status: 204 });
            if (methode === 'POST' && optionen.speicherFehler) return json(route, { message: optionen.speicherFehler }, 400);
            if (teil === '/betrieb/vorgaben') return json(route, { allePostfaecherErlaubt: !!optionen.admin, postfaecher: optionen.admin ? [INFO, BEWERBUNG] : [], signaturHtml: SIGNATUR.replace('Max Mustermann', 'Dein Team vom Musterbetrieb').replace('Metallbaumeister<br>', ''), vorschlag: VORSCHLAG_BETRIEB });
            if (teil === '/betrieb') {
                if (methode === 'GET') return json(route, seite([...betrieb].sort((a, b) => b.von.localeCompare(a.von)).map(mitStatus)));
                const ids = body!.postfachIds as number[];
                return json(route, { ...speichere(betrieb, { ...body, titel: body!.titel ?? 'Firmenurlaub' }), postfaecher: [INFO, BEWERBUNG].filter((p) => ids.includes(p.id)) });
            }
            if (teil === '/benutzer') return json(route, seite(BENUTZER.filter((b) => b.name.toLowerCase().includes((url.searchParams.get('suche') ?? '').toLowerCase()))));
            if (teil.endsWith('/vergangene')) return json(route, seite((optionen.vergangene ?? []).map(mitStatus)));
            if (methode === 'POST') return json(route, speichere(eintraege, body!));
            const wer = BENUTZER.find((b) => teil === `/benutzer/${b.profilId}`) ?? BENUTZER[1];
            return json(route, {
                profilId: wer.profilId, name: wer.name, postfach: optionen.postfachHinweis === 'KEIN_POSTFACH' ? null : { ...POSTFACH, emailAdresse: wer.emailAdresse, anzeigename: wer.name },
                postfachHinweis: optionen.postfachHinweis ?? null, mitbenutzer: [], eintraege: eintraege.map(mitStatus), vergangeneAnzahl: optionen.vergangene?.length ?? 0,
                signaturHtml: SIGNATUR.replace('Max Mustermann', wer.name), vorschlag: VORSCHLAG, firmenurlaub: optionen.firmenurlaub ?? null,
            });
        }

        if (pfad === '/api/mein-urlaub') return json(route, { mitarbeiterZugeordnet: true, jahr: 2026, verbleibend, ausVorjahrOffen: 3, verfallen: 0, verfallsdatum: '2027-03-31' });
        if (pfad === '/api/mein-urlaub/vorschau') return json(route, { arbeitstage: 8, verbleibend, reicht: verbleibend >= 8 });
        if (pfad === '/api/mein-urlaub/antraege' && methode === 'POST') {
            const neu = { id: naechsteId++, ...body, status: optionen.sofortGenehmigt ? 'GENEHMIGT' : 'OFFEN', rueckzug: 'SOFORT', abwesenheitVorschlagen: !!optionen.sofortGenehmigt };
            antraege.unshift(neu);
            return json(route, neu);
        }
        if (pfad === '/api/mein-urlaub/antraege') return json(route, seite(antraege.filter((a) => a.status === (url.searchParams.get('status') ?? a.status))));
        if (/^\/api\/mein-urlaub\/antraege\/\d+\/zurueckziehen$/.test(pfad)) {
            const antrag = antraege.find((a) => a.id === Number(pfad.split('/').at(-2)))!;
            Object.assign(antrag, antrag.rueckzug === 'MIT_GENEHMIGUNG' ? { rueckzug: 'BEANTRAGT', abwesenheitVorschlagen: false } : { status: 'STORNIERT', rueckzug: null });
            return json(route, antrag);
        }
        if (pfad === '/api/urlaub/antraege/rueckzuege') return json(route, seite(rueckzuege));
        if (/^\/api\/urlaub\/antraege\/\d+\/rueckzug\/(genehmigen|ablehnen)$/.test(pfad)) {
            stub.geschrieben.push({ weg: `${methode} ${pfad}`, body });
            rueckzuege = rueckzuege.filter((r) => r.id !== Number(pfad.split('/').at(-3)));
            return route.fulfill({ status: 204 });
        }
        if (pfad === '/api/urlaub/antraege/seite') return json(route, seite((optionen.alleAntraege ?? []).filter((a) => a.status === url.searchParams.get('status'))));
        if (pfad.startsWith('/api/langzeitkrankmeldungen')) return json(route, { warnungen: [] });
        if (pfad.startsWith('/api/email/signatures')) return json(route, { message: 'Für dich gibt es kein Benutzerprofil.' }, 404);
        if (pfad.startsWith('/api/telefon')) return json(route, { darfTelefonSehen: false });
        return json(route, []);
    });
    return stub;
}

/** Datum tippen und mit Enter übernehmen, wie es am schnellsten geht. */
export async function datumTippen(page: Page, feld: 'Von' | 'Bis', datum: string) {
    await page.getByRole('button', { name: feld, exact: true }).click();
    const kalender = page.getByRole('dialog', { name: `${feld} auswählen` });
    await kalender.getByLabel('Datum eingeben').fill(datum);
    await kalender.getByLabel('Datum eingeben').press('Enter');
}

/** Zählt echte Mausklicks ab jetzt, für „in wie vielen Klicks ist man fertig?“. */
export async function klickZaehler(page: Page): Promise<() => Promise<number>> {
    await page.evaluate(() => {
        const fenster = window as Window & { klicks?: number };
        fenster.klicks = 0;
        document.addEventListener('pointerdown', () => { fenster.klicks = (fenster.klicks ?? 0) + 1; }, true);
    });
    return () => page.evaluate(() => (window as Window & { klicks?: number }).klicks ?? -1);
}
