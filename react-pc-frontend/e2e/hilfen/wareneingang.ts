import type { Page, Route } from '@playwright/test';
import { geklaert, nachweis, zeile } from '../../src/features/bestellungen/wareneingang/wareneingang.testdaten';
import type { LieferungsZeile, Nachweis } from '../../src/features/bestellungen/wareneingang/wareneingangTypen';
import { listenSeite } from './api';

const BASIS = '/api/bestellungen-uebersicht/wareneingang';
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

interface Optionen {
    lieferungen?: LieferungsZeile[];
    /** Antwort für die Lieferung 71. */
    nachweis?: Nachweis;
    /** Eine zweite Lieferung, zu der ein Link führt. */
    andere?: Nachweis;
    nachKlaerung?: Nachweis;
    /** Jemand anders war schneller: Das erste Speichern scheitert mit 409, danach gilt dieser Stand. */
    kollege?: Nachweis;
    /** Ältere Einträge des Verlaufs, jede weitere Seite dieselben. */
    aeltererVerlauf?: Nachweis['verlauf'];
    erweitert?: boolean;
    /** Status, mit dem die Liste scheitert. */
    listeFehler?: number;
    keinRecht?: boolean;
}

/**
 * Reiter „Wareneingang“ in Bestellungen und im Projekt. Standard: keine Lieferungen, dann stört der Reiter
 * andere Specs nicht (ein Auffangnetz mit `[]` ergäbe bei der Suche einen Fehler). „Mangel klären“ ändert Stand
 * und Zahl wie der Server. NACH dem Auffangnetz aufrufen. Gibt mit, was geschickt wurde.
 */
export async function stubbeWareneingang(page: Page, optionen: Optionen = {}) {
    const { nachKlaerung = geklaert(), erweitert = true, listeFehler, keinRecht = false } = optionen;
    let lieferungen = optionen.lieferungen ?? [];
    let aktuell = optionen.nachweis ?? nachweis();
    let { kollege } = optionen;
    const geschickt: { pfad: string; body: unknown }[] = [];
    const gesucht: URLSearchParams[] = [];
    await page.route(url => url.pathname.startsWith(BASIS), route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname.slice(BASIS.length);
        if (keinRecht) return json(route, { message: 'Du darfst keine Lieferscheine sehen.' }, 403);
        if (pfad === '/zahl') return json(route, { zuTun: lieferungen.filter(l => l.stand === 'REKLAMATION_OFFEN').length, erweitert });
        if (pfad === '') {
            gesucht.push(url.searchParams);
            if (listeFehler) return json(route, { message: 'Der Server antwortet gerade nicht.' }, listeFehler);
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
            const stand = url.searchParams.get('stand');
            return json(route, listenSeite(lieferungen
                .filter(l => `${l.lieferantName} ${l.nummer}`.toLowerCase().includes(suche))
                .filter(l => !stand || l.stand === stand), url));
        }
        if (pfad === '/71/verlauf') return json(route, { eintraege: optionen.aeltererVerlauf ?? [], gesamt: aktuell.verlaufGesamt });
        if (anfrage.method() !== 'GET') {
            geschickt.push({ pfad, body: anfrage.postDataJSON() });
            if (kollege) {
                aktuell = kollege;
                kollege = undefined;
                return json(route, { message: 'Jemand anders hat die Kontrolle gerade geändert.' }, 409);
            }
            aktuell = nachKlaerung;
            lieferungen = lieferungen.map(l => (l.id === aktuell.lieferung.id ? { ...l, ...aktuell.lieferung, stand: aktuell.lieferung.stand ?? l.stand } : l));
            return json(route, aktuell);
        }
        if (optionen.andere && pfad === `/${optionen.andere.lieferung.id}`) return json(route, optionen.andere);
        return pfad === '/71' ? json(route, { ...aktuell, nurTeil: url.searchParams.has('projektId') }) : json(route, { message: 'Diese Lieferung gibt es nicht mehr.' }, 404);
    });
    return { geschickt, gesucht };
}

/** Eine Liste mit jedem Stand, das Dringende oben wie vom Server. */
export const LIEFERUNGEN: LieferungsZeile[] = [
    zeile(),
    zeile({ id: 72, nummer: '2026-88123', stand: 'NICHT_KONTROLLIERT', lieferantName: 'Beispiel Schrauben AG', kontrolliertAm: null, kontrolliertVon: null, projekte: [], anzahlFotos: 0 }),
    zeile({ id: 73, nummer: 'LS-900', stand: 'TEILLIEFERUNG', lieferantName: 'Musterblech KG', projekte: [{ id: 6, name: 'Balkon Beispielweg' }], anzahlFotos: 3 }),
    zeile({ id: 74, nummer: null, stand: 'GEKLAERT', lieferantName: 'Beispiel Schrauben AG', anzahlFotos: 0 }),
    zeile({ id: 75, nummer: '5000', stand: 'IN_ORDNUNG', kontrolliertVon: 'Erika Musterfrau', anzahlFotos: 0 }),
];
