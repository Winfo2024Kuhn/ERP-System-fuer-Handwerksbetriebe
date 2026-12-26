import type { Page } from '@playwright/test';
import { json, stubbeEmailCenter } from './postfaecher';

/**
 * Stub für `/api/email/signatures/**`. Baut einfache, aber echte Signaturen aus den
 * gesendeten Daten, damit Vorschau und Screenshots stimmen. Nur Dummy-Daten (DSGVO).
 */

type Daten = Record<string, unknown> & Record<'vorlage' | 'name' | 'position' | 'abteilung' | 'firma' | 'telefon' | 'mobil' | 'email' | 'website' | 'adresse' | 'slogan' | 'zusatz' | 'fotoUrl' | 'logoUrl' | 'akzentfarbe' | 'eigenesHtml', string>;
type Person = Record<'name' | 'position' | 'abteilung' | 'telefon' | 'mobil' | 'email' | 'fotoUrl', string | null>;

const LOGO = 'data:image/svg+xml;utf8,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="150" height="44"><rect width="44" height="44" rx="6" fill="#7c2d12"/><path d="M11 32V13l11 12 11-12v19" fill="none" stroke="#fff" stroke-width="4"/><text x="52" y="28" font-family="Arial" font-size="15" font-weight="700" fill="#334155">Mustermann</text></svg>');

const FIRMA = {
    version: 1, vorlage: 'klassisch-foto', name: '', position: '', abteilung: '', firma: 'Mustermann Metallbau GmbH', telefon: '0931 123456', mobil: '', fax: '',
    email: 'info@example.com', website: 'www.mustermann-metallbau.example', adresse: 'Musterstraße 1, 12345 Musterstadt', slogan: '', zusatz: '', fotoUrl: '', logoUrl: '',
    bannerUrl: '', bannerLink: '', social: { facebook: '', instagram: '', linkedin: '', whatsapp: '' }, akzentfarbe: '#7c2d12', schriftart: 'Arial', eigenesHtml: '',
} as unknown as Daten;

const OHNE_EIGENE: Person = { name: null, position: null, abteilung: null, telefon: null, mobil: null, email: null, fotoUrl: null };
const VORGABE = { name: 'Max Mustermann', position: '', abteilung: 'Werkstatt', telefon: '0931 123456', mobil: '', email: 'max.mustermann@example.com', fotoUrl: '' };

const PLATZHALTER_AUFBAU = '<table cellpadding="0" cellspacing="0"><tr><td><b style="color:{{FARBE}}">{{NAME}}</b><br>{{POSITION}}<br><b>{{FIRMA}}</b><br>Tel. {{TELEFON}}</td></tr></table>';

function rendere(d: Daten): string {
    if (d.vorlage === 'eigenes-html') {
        return d.eigenesHtml.replace(/\{\{([A-Z_]+)\}\}/g, (_, name: string) =>
            ({ NAME: d.name, POSITION: d.position, FIRMA: d.firma, TELEFON: d.telefon, FARBE: d.akzentfarbe, EMAIL: d.email, LOGO })[name] ?? '');
    }
    const zeile = (inhalt: string) => (inhalt ? `<div>${inhalt}</div>` : '');
    const foto = ['klassisch-foto', 'modern-balken'].includes(d.vorlage) && d.fotoUrl ? `<td style="padding-right:16px;vertical-align:top"><img src="${d.fotoUrl}" width="96" alt=""></td>` : '';
    const rand = d.vorlage === 'modern-balken' ? `border-left:4px solid ${d.akzentfarbe};padding-left:14px;` : '';
    return `<table cellpadding="0" cellspacing="0" style="font-family:Arial;font-size:13px;line-height:1.5;color:#334155"><tr>${foto}<td style="${rand}vertical-align:top">`
        + `<div style="font-size:16px;font-weight:700;color:${d.akzentfarbe}">${d.name}</div>${zeile([d.position, d.abteilung].filter(Boolean).join(' · '))}`
        + `<div style="margin-top:6px;font-weight:700">${d.firma}</div>${zeile(d.adresse)}${zeile(d.telefon && `Tel. ${d.telefon}`)}${zeile(d.mobil && `Handy ${d.mobil}`)}`
        + `${zeile(d.email)}${zeile(d.website)}${zeile(d.slogan && `<i>${d.slogan}</i>`)}<img src="${LOGO}" height="36" alt="Logo" style="margin-top:8px">`
        + `${d.vorlage === 'banner' ? `<div style="margin-top:8px;padding:14px 20px;background:${d.akzentfarbe};color:#fff">Tag der offenen Tür</div>` : ''}${zeile(d.zusatz && `<small>${d.zusatz}</small>`)}</td></tr></table>`;
}

const mitPerson = (standard: Daten, eigene: Person): Daten => ({
    ...standard, ...Object.fromEntries(Object.entries(VORGABE).map(([feld, wert]) => [feld, eigene[feld as keyof Person] ?? wert])),
} as Daten);

export interface SignaturStub {
    gesendet: { weg: string; body: Record<string, unknown> }[];
}

export async function stubbeSignaturen(page: Page, optionen: { admin?: boolean; ohneStandard?: boolean; ohneAutomatische?: boolean; kiAus?: boolean } = {}): Promise<SignaturStub> {
    await stubbeEmailCenter(page);
    const stub: SignaturStub = { gesendet: [] };
    const alsAdmin = optionen.admin ?? false;
    let standard = {
        vorhanden: !optionen.ohneStandard, daten: FIRMA, handyAusMitarbeiter: false, festnetzAusMitarbeiter: false,
        geaendertAm: optionen.ohneStandard ? null : '2026-12-12T10:15:00', geaendertVon: optionen.ohneStandard ? null : 'Erika Admin', version: optionen.ohneStandard ? null : 1,
    };
    let automatisch = {
        eingerichtet: !optionen.ohneAutomatische, mitFormular: !optionen.ohneAutomatische,
        daten: { ...FIRMA, vorlage: 'schlicht', name: optionen.ohneAutomatische ? '' : 'Ihr Team von Mustermann Metallbau' } as Daten, html: null,
    };
    let eigene = OHNE_EIGENE;

    await page.route('**/api/auth/me', (route) => json(route, {
        id: 1, displayName: alsAdmin ? 'Erika Admin' : 'Max Mustermann', username: 'test', active: true, roles: [alsAdmin ? 'ADMIN' : 'USER'], admin: alsAdmin,
        requiresInitialSetup: false,
    }));
    await page.route('**/api/email/signatures/**', (route) => {
        const anfrage = route.request();
        const weg = `${anfrage.method()} ${new URL(anfrage.url()).pathname.replace('/api/email/signatures', '')}`;
        const body = (anfrage.postData() ? anfrage.postDataJSON() : {}) as Record<string, unknown>;
        if (weg.startsWith('PUT') || weg === 'POST /ki') stub.gesendet.push({ weg, body });
        const person = { profilId: 7, firmenstandardVorhanden: standard.vorhanden, mitarbeiterZugewiesen: true, fotoMoeglich: true, vorgabe: VORGABE, eigene, html: null };
        switch (weg.replace(/\/benutzer\/\d+/, '/meine')) {
            case 'GET /firmenstandard': return json(route, standard);
            case 'PUT /firmenstandard':
                standard = { ...standard, ...body, vorhanden: true, geaendertAm: '2026-12-26T09:00:00', geaendertVon: 'Erika Admin', version: 2 } as typeof standard;
                return json(route, { standard, aktualisiert: 12 });
            case 'GET /automatische-mails': return json(route, automatisch);
            case 'PUT /automatische-mails':
                automatisch = { eingerichtet: true, mitFormular: true, daten: body.daten as Daten, html: null };
                return json(route, automatisch);
            case 'GET /layouts': return json(route, ['klassisch-foto', 'modern-balken', 'kompakt', 'banner', 'schlicht'].map((vorlage) => ({
                id: vorlage, html: rendere({ ...FIRMA, vorlage, name: 'Max Mustermann', position: 'Metallbaumeister', fotoUrl: LOGO } as Daten),
            })));
            case 'POST /vorschau': return json(route, { html: rendere(body.daten as Daten) });
            case 'POST /eigenes-html/pruefen': {
                const html = String(body.html);
                const hinweise = [...(html.includes('<script') ? ['Skripte wurden entfernt.'] : []), ...(html.includes('{{NAME}}') ? [] : ['{{NAME}} fehlt: In der Signatur steht dann kein Name.'])];
                return json(route, { html: html.split('<script')[0], hinweise });
            }
            case 'POST /eigenes-html/aus-aufbau': return json(route, { html: PLATZHALTER_AUFBAU });
            case 'GET /ki/stand': return json(route, { verfuegbar: !optionen.kiAus, bilderMoeglich: !optionen.kiAus, hinweis: optionen.kiAus ? 'Ausgeschaltet. Signaturen gestaltest du dann ohne KI. Schaltest du das ein, gehen dein Wunsch, der Aufbau der Signatur und deine Musterbilder an die KI.' : null });
            case 'POST /ki': return json(route, {
                html: PLATZHALTER_AUFBAU.replace('</td></tr>', '</td><td style="padding-left:24px"><img src="{{LOGO}}" alt="Logo" height="44"></td></tr>'),
                antwort: 'Das Logo steht jetzt rechts neben den Kontaktdaten.', hinweise: [],
            });
            case 'GET /meine': return json(route, person);
            case 'PUT /meine': eigene = body as unknown as Person; return json(route, { ...person, eigene });
            case 'POST /meine/vorschau': return json(route, { html: rendere(mitPerson(standard.daten, body as unknown as Person)) });
            case 'GET /benutzer': return json(route, {
                gesamt: 31, seite: 0, seitenGroesse: 25,
                eintraege: [
                    { profilId: 1, name: 'Erika Admin', mitarbeiterZugewiesen: true, hatPosition: true, hatFoto: true, angepasst: true, email: 'erika.admin@example.com' },
                    { profilId: 7, name: 'Max Mustermann', mitarbeiterZugewiesen: true, hatPosition: false, hatFoto: true, angepasst: false, email: 'max.mustermann@example.com' },
                    { profilId: 8, name: 'Friederike-Charlotte von Musterhausen-Beispielheim', mitarbeiterZugewiesen: true, hatPosition: false, hatFoto: false, angepasst: true, email: 'friederike-charlotte.von.musterhausen@example.com' },
                    { profilId: 9, name: 'Moritz Muster', mitarbeiterZugewiesen: false, hatPosition: false, hatFoto: false, angepasst: false, email: 'info@example.com' },
                ],
            });
            default: return route.fulfill({ status: 204, body: '' });
        }
    });
    return stub;
}
