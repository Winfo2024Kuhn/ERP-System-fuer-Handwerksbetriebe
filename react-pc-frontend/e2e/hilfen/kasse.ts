import type { Page, Route } from '@playwright/test';
import { listenSeite, stubbeFinanzenSichtbarkeit } from './api';
import { belegBild } from './belegBild';
import { MINI_PDF } from './firmendokumente';

/**
 * Kleiner Server im Speicher für die Seiten „Kasse“ und „Belege“: Belege, Kassenbuch und Bestand
 * ändern sich mit jeder Buchung, damit eine Spec den ganzen Weg bis zum Ende gehen kann.
 * Nur Dummy-Daten.
 */

export type StubBeleg = Record<string, unknown> & { id: number };
type Bewegung = Record<string, unknown> & { belegId: number; datum: string; betrag: number };

export const SACHKONTEN = [
    { id: 1, nummer: '4930', bezeichnung: 'Bürobedarf', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 1 },
    { id: 2, nummer: '4980', bezeichnung: 'Werkzeug und Kleinteile', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 2 },
    { id: 3, nummer: '4530', bezeichnung: 'Tanken', kontoTyp: 'AUFWAND', aktiv: true, sortierung: 3 },
    { id: 4, nummer: '8400', bezeichnung: 'Erlöse Leistungen', kontoTyp: 'ERTRAG', aktiv: true, sortierung: 1 },
];

/** Erika hat einen festen Monatslohn, Max Stundenlohn. */
const MITARBEITER = [
    { id: 7, vorname: 'Erika', nachname: 'Mustermann', aktiv: true, lohnart: 'MINIJOB_GRENZE', monatslohnAktuell: 603 },
    { id: 3, vorname: 'Max', nachname: 'Mustermann', aktiv: true, lohnart: 'STUNDENLOHN', monatslohnAktuell: null },
];

export const beleg = (teil: Partial<StubBeleg> & { id: number }): StubBeleg => ({
    belegKategorie: 'KASSE_AUSGABE', dokumentTyp: 'BELEG', istUmbuchung: false, status: 'NEU', kiAnalyseStatus: 'DONE',
    belegDatum: '2026-12-10', belegNummer: null, beschreibung: null, betragBrutto: 20, betragNetto: 16.81, mwstSatz: 19, zahlungsart: 'Bar',
    lieferantId: null, lieferantName: null, gegenpartei: 'Baumarkt Beispiel', sachkontoId: null, uploadDatum: '2026-12-10T08:00:00',
    originalDateiname: `bon-${teil.id}.png`, mimeType: 'image/png', festgeschrieben: false, anhaenge: [], platz: 'KASSE', seite: 'KASSE', ...teil,
});

export const bewegung = (teil: Partial<Bewegung> & { belegId: number }): Bewegung => ({
    datum: '2026-12-04', kategorie: 'KASSE_AUSGABE', beschreibung: 'Schrauben', lieferantName: 'Baumarkt Beispiel', betrag: -20, saldoNachher: 280, ...teil,
});

export interface KasseStub {
    belege: StubBeleg[];
    bewegungen: Bewegung[];
    bestand: number;
    mindestbestand: number;
    letzterAbschluss: string | null;
    letzteZaehlung: { am: string; differenz: number } | null;
    gehalt: Record<string, unknown> | null;
    einstellung: Record<string, unknown>;
    /** Alles, was gespeichert wurde, in der Reihenfolge. */
    gespeichert: { pfad: string; body: Record<string, unknown> }[];
    /** Eigene Antwort je Pfad; hat Vorrang. */
    sonst?: (route: Route, pfad: string) => Promise<void> | undefined;
}

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
const istBar = (b: StubBeleg) => b.zahlungsart === 'Bar';
const PAPIERE = ['RECHNUNG', 'GUTSCHRIFT'];

function ansicht(b: StubBeleg): string {
    if (b.status === 'NEU') return istBar(b) ? 'bar' : PAPIERE.includes(String(b.dokumentTyp)) ? 'rechnungen' : 'bons';
    return b.platz === 'KASSENBONS' ? 'kassenbons' : '';
}

function platz(b: StubBeleg): string {
    const rechnung = PAPIERE.includes(String(b.dokumentTyp)) && Boolean(b.lieferantId);
    if (istBar(b)) return rechnung ? 'KASSE_UND_RECHNUNGEN' : 'KASSE';
    if (!rechnung) return 'KASSENBONS';
    // Ohne Wahl entscheidet wie im Server der Vorschlag.
    const offen = b.zahlungsstatus ? b.zahlungsstatus === 'OFFEN' : b.zahlungsart === 'Rechnung' && !b.zahlstandVorschlag;
    return offen ? 'RECHNUNGEN_UND_OFFENE_POSTEN' : 'RECHNUNGEN';
}

const ZEICHEN: Record<string, number> = { GELD_AUSGEGEBEN: -1, ZUR_BANK_GEBRACHT: -1, GELD_PRIVAT_ENTNOMMEN: -1, GELD_EINGENOMMEN: 1, VON_BANK_GEHOLT: 1, EIGENES_GELD_EINGELEGT: 1 };
const KATEGORIE: Record<string, string> = { GELD_AUSGEGEBEN: 'KASSE_AUSGABE', ZUR_BANK_GEBRACHT: 'KASSE_AUSGABE', GELD_PRIVAT_ENTNOMMEN: 'PRIVATENTNAHME', EIGENES_GELD_EINGELEGT: 'PRIVATEINLAGE' };

function inhalt(route: Route): Record<string, unknown> {
    const text = route.request().postData() ?? '{}';
    const teil = text.startsWith('{') ? text : text.match(/\r?\n\r?\n({.*})\r?\n--/)?.[1] ?? '{}';
    return JSON.parse(teil) as Record<string, unknown>;
}

/** Stubbt alles für „Kasse“ und „Belege“ und liefert den veränderlichen Stand. */
export async function stubbeKasse(page: Page, anfang: Partial<KasseStub> = {}): Promise<KasseStub> {
    const s: KasseStub = {
        belege: [], bewegungen: [], bestand: 300, mindestbestand: 0, letzterAbschluss: '2026-10', letzteZaehlung: { am: '2026-12-01', differenz: 0 }, gehalt: null, gespeichert: [],
        einstellung: { mindestbestand: 0, ehegattengehaltAktiv: false, ehegattengehaltZahlweg: 'BAR', wirtschaftsjahrBeginnMonat: 1 }, ...anfang,
    };
    let naechsteId = 900;
    const offen = (art: string) => s.belege.filter((b) => art === 'ohnedatum' ? !b.belegDatum && b.status !== 'VERWORFEN' : ansicht(b) === art);
    const bewege = (b: Partial<Bewegung> & { belegId: number; betrag: number }) => {
        s.bestand = Math.round((s.bestand + b.betrag) * 100) / 100;
        s.bewegungen.push(bewegung({ ...b, saldoNachher: s.bestand }));
    };
    const vorschau = (url: URL) => {
        // Ohne Datum liegt ein Beleg in keinem Zeitraum; er zählt für sich.
        const mitDatum = (art: string) => offen(art).filter((b) => b.belegDatum).length;
        const bar = mitDatum('bar');
        const sonstige = mitDatum('rechnungen') + mitDatum('bons');
        const ohne = offen('ohnedatum');
        const monat = `${url.searchParams.get('jahr')}-${String(url.searchParams.get('monat')).padStart(2, '0')}`;
        return { jahr: Number(url.searchParams.get('jahr')), monat: Number(url.searchParams.get('monat')), zeitraumVon: `${monat}-01`, zeitraumBis: `${monat}-30`, bereitsAbgeschlossen: false,
            anzahlFestzuschreiben: 12, anzahlUngeprueft: bar + sonstige, anzahlUngeprueftBar: bar, anzahlUngeprueftSonstige: sonstige, anzahlOhneDatum: ohne.length, anzahlOhneDatumBar: ohne.filter(istBar).length, anfangsbestand: 200, endbestand: s.bestand,
            hindernisse: [...(bar + sonstige ? [`Es warten noch ${bar + sonstige} ungeprüfte Belege in diesem Zeitraum.`] : []), ...(ohne.length ? [`${ohne.length} Belege haben kein Datum und gehören damit in keinen Monat.`] : [])],
            abschlussMoeglich: bar + sonstige + ohne.length === 0 };
    };

    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const methode = anfrage.method();
        const eigene = s.sonst?.(route, pfad);
        if (eigene) return eigene;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'max.mustermann', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        const schreibt = methode !== 'GET' && pfad.startsWith('/api/buchhaltung/');
        const body = schreibt ? inhalt(route) : {};
        if (schreibt) s.gespeichert.push({ pfad, body });

        switch (pfad) {
            case '/api/buchhaltung/sachkonten': return json(route, SACHKONTEN);
            case '/api/buchhaltung/zahlungsarten': return json(route, [{ id: 1, bezeichnung: 'Bar', aktiv: true, sortierung: 1 }, { id: 2, bezeichnung: 'EC-Karte', aktiv: true, sortierung: 2 }, { id: 3, bezeichnung: 'Überweisung', aktiv: true, sortierung: 3 }]);
            case '/api/buchhaltung/kasse/saldo': return json(route, { saldo: s.bestand, mindestbestand: s.mindestbestand });
            case '/api/buchhaltung/kasse/einstellung':
                if (methode === 'PUT') Object.assign(s.einstellung, body);
                return json(route, s.einstellung);
            case '/api/buchhaltung/kasse/uebersicht': {
                const bar = offen('bar');
                return json(route, { bestand: s.bestand, mindestbestand: s.mindestbestand, mindestbestandUnterschritten: s.bestand < s.mindestbestand, letzteZaehlung: s.letzteZaehlung,
                    barOffen: { anzahl: bar.length, summe: bar.reduce((summe, b) => summe + Number(b.betragBrutto), 0) }, ehegattengehalt: s.gehalt });
            }
            case '/api/buchhaltung/kassenbuch': {
                const zeilen = s.bewegungen.filter((b) => b.datum >= url.searchParams.get('von')! && b.datum <= url.searchParams.get('bis')!);
                const summe = (vorzeichen: number) => zeilen.filter((b) => b.betrag * vorzeichen > 0).reduce((n, b) => n + Math.abs(b.betrag), 0);
                return json(route, { saldoStart: s.bestand - summe(1) + summe(-1), saldoEnde: s.bestand, summeEinnahmen: summe(1), summeAusgaben: summe(-1), summePrivatentnahmen: 0, summePrivateinlagen: 0, bewegungen: zeilen, letzterAbschluss: s.letzterAbschluss });
            }
            case '/api/buchhaltung/kassenbuch/buchungen': {
                const art = String(body.art);
                const betrag = ZEICHEN[art] * Number(body.betragBrutto);
                const neu = beleg({ id: naechsteId++, status: 'VALIDIERT', betragBrutto: Number(body.betragBrutto), belegDatum: body.belegDatum, gegenpartei: body.gegenpartei, beschreibung: body.beschreibung });
                s.belege.push(neu);
                bewege({ belegId: neu.id, datum: String(body.belegDatum), kategorie: KATEGORIE[art] ?? 'KASSE_EINNAHME', beschreibung: (body.beschreibung ?? undefined) as string | undefined, lieferantName: body.gegenpartei, betrag });
                return json(route, neu);
            }
            case '/api/buchhaltung/kassenbuch/abschluss/vorschau': return json(route, vorschau(url));
            case '/api/buchhaltung/kassenbuch/abschluss':
                s.letzterAbschluss = `${String(body.jahr)}-${String(body.monat).padStart(2, '0')}`;
                return json(route, {});
            case '/api/buchhaltung/kassenbuch/zaehlungen/erwartet': return json(route, { stichtag: url.searchParams.get('stichtag'), rechnerischerBestand: s.bestand });
            case '/api/buchhaltung/kassenbuch/zaehlungen':
                s.letzteZaehlung = { am: String(body.stichtag), differenz: 0 };
                return json(route, {});
            case '/api/buchhaltung/belege/anzahl-eingang':
                return json(route, { bar: offen('bar').length, barSumme: 0, rechnungen: offen('rechnungen').length, bons: offen('bons').length });
            case '/api/buchhaltung/belege': {
                const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
                return json(route, listenSeite(offen(url.searchParams.get('ansicht') ?? '').filter((b) => JSON.stringify([b.lieferantName, b.gegenpartei, b.beschreibung]).toLowerCase().includes(suche)), url));
            }
            case '/api/buchhaltung/kasse/ehegattengehalt/uebergabe': {
                const betrag = Number(s.gehalt!.betrag);
                const lohn = beleg({ id: naechsteId++, status: 'VALIDIERT', dokumentTyp: 'LOHNQUITTUNG', betragBrutto: betrag, gegenpartei: String(s.gehalt!.name), beschreibung: 'Ehegattengehalt', belegDatum: body.datum, mimeType: 'application/pdf', originalDateiname: 'lohnquittung.pdf' });
                s.belege.push(lohn);
                if (body.fehlbetragQuelle) bewege({ belegId: naechsteId++, datum: String(body.datum), kategorie: 'PRIVATEINLAGE', beschreibung: 'Eigenes Geld eingelegt', betrag: Number(s.gehalt!.fehlbetrag) });
                bewege({ belegId: lohn.id, datum: String(body.datum), beschreibung: 'Ehegattengehalt', lieferantName: String(s.gehalt!.name), betrag: -betrag });
                s.gehalt = null;
                return json(route, { lohnBeleg: lohn, ausgleichBeleg: null, neuerBestand: s.bestand });
            }
            case '/api/buchhaltung/kasse/ehegattengehalt/ueberweisung':
                s.gehalt = null;
                return json(route, { monat: body.monat, datum: body.datum });
            case '/api/mitarbeiter': return json(route, MITARBEITER);
            case '/api/bestellungen-uebersicht/kostenstellen': return json(route, [{ id: 4, bezeichnung: 'Werkstatt' }, { id: 5, bezeichnung: 'Fuhrpark' }]);
            case '/api/projekte/simple': return json(route, [{ id: 11, bauvorhaben: 'Treppe Beispielweg', auftragsnummer: 'A-2026-0011', kunde: 'Max Mustermann' }]);
        }

        const anhang = /^\/api\/buchhaltung\/belege\/(\d+)\/anhaenge$/.exec(pfad);
        if (anhang && methode === 'POST') {
            const neu = { id: naechsteId++, dateiname: 'quittung-unterschrieben.png', mimeType: 'image/png', hochgeladenAm: '2026-12-10T10:05:00' };
            const ziel = s.belege.find((b) => b.id === Number(anhang[1]))!;
            ziel.anhaenge = [...(ziel.anhaenge as unknown[]), neu];
            return json(route, neu);
        }
        const datei = /\/(?:belege\/(\d+)\/datei|anhaenge\/\d+)$/.exec(pfad);
        if (datei && s.belege.find((b) => b.id === Number(datei[1]))?.mimeType === 'application/pdf') return route.fulfill({ contentType: 'application/pdf', body: MINI_PDF });
        if (datei) return route.fulfill({ contentType: 'image/png', body: belegBild() });
        const einzeln = /^\/api\/buchhaltung\/(?:kassenbuch\/)?belege\/(\d+)(\/storno)?$/.exec(pfad);
        const treffer = einzeln && s.belege.find((b) => b.id === Number(einzeln[1]));
        if (!treffer) return json(route, []);
        if (einzeln[2]) {
            const alt = s.bewegungen.find((b) => b.belegId === treffer.id)!;
            const gegen = naechsteId++;
            Object.assign(treffer, { storniertDurchBelegId: gegen, stornoGrund: body.grund });
            Object.assign(alt, { storniertDurchBelegId: gegen });
            bewege({ belegId: gegen, datum: alt.datum, beschreibung: `Storno ${String(alt.beschreibung)}`, betrag: -alt.betrag, stornoFuerBelegId: treffer.id });
            return json(route, treffer);
        }
        if (methode === 'DELETE') { treffer.status = 'VERWORFEN'; return route.fulfill({ status: 204, body: '' }); }
        if (methode === 'PUT') {
            const warBar = istBar(treffer);
            const vorher = treffer.status;
            Object.assign(treffer, body);
            const bar = istBar(treffer);
            // Ein Bar-Bon, der auf Karte oder Bank wechselt, wartet unter Belege noch einmal.
            Object.assign(treffer, { platz: platz(treffer), seite: bar ? 'KASSE' : 'BELEGE', status: vorher === 'NEU' && (body.status !== 'VALIDIERT' || (warBar && !bar)) ? 'NEU' : 'VALIDIERT' });
            // Was der Server erst beim Speichern feststellt, z. B. dass es die Rechnung schon gibt.
            Object.assign(treffer, body.zahlungsstatus && { eingangsrechnungBezahlt: body.zahlungsstatus === 'BEZAHLT', eingangsrechnungBezahltAm: body.bezahltAm ?? null }, treffer.nachSpeichern);
            if (bar && vorher === 'NEU' && treffer.status === 'VALIDIERT') bewege({ belegId: treffer.id, datum: String(treffer.belegDatum), beschreibung: (treffer.beschreibung ?? treffer.gegenpartei) as string, lieferantName: treffer.gegenpartei, betrag: -Number(treffer.betragBrutto) });
        }
        return json(route, treffer);
    });
    await stubbeFinanzenSichtbarkeit(page);
    return s;
}
