import { afterEach, describe, expect, it, vi } from 'vitest';
import { beleg, ersetztDurch, VIELE_BELEGE } from './ketteBeispiele.testdaten';
import type { KetteDokument } from './ketteTypen';
import { lieferstand } from './lieferung';

const HEUTE = new Date(2026, 9, 10, 23, 30); // Samstag, spät am Abend: UTC wäre bei uns noch derselbe, westlich schon der nächste Tag

const ab = (liefertermin: string | null, id = 1, nummer = `AB-${id}`, datum = '2026-09-20') => beleg(id, 'AUFTRAGSBESTAETIGUNG', nummer, datum, { liefertermin });
const ls = (id: number, datum: string | null, extra: Partial<KetteDokument> = {}) => beleg(id, 'LIEFERSCHEIN', `LS-${id}`, datum, extra);
const re = (id: number) => beleg(id, 'RECHNUNG', `RE-${id}`, '2026-10-01');
/** [von, zu]-Paare als Verbindungen. */
const stand = (dokumente: KetteDokument[], kanten: [number, number][] = [], heute = HEUTE) => lieferstand({ dokumente, verbindungen: kanten.map(([vonId, zuId]) => ({ vonId, zuId })) }, heute);
const satz = (...a: Parameters<typeof stand>) => { const { art, vorspann, wert, zusatz, dazu } = stand(...a); return [art, vorspann, wert, zusatz, dazu]; };

describe('lieferstand', () => {
    afterEach(() => vi.unstubAllEnvs());

    it('kommt noch: Wochentag, Datum und wie bald', () => {
        expect(satz([ab('2026-10-15')])).toEqual(['kommt', 'Kommt voraussichtlich', 'Do, 15.10.2026', 'in 5 Tagen', null]);
        expect(stand([ab('2026-10-10')]).zusatz).toBe('heute');
        expect(stand([ab('2026-10-11')]).zusatz).toBe('morgen');
        expect(stand([ab('2026-10-15T08:00:00')]).wert).toBe('Do, 15.10.2026');
    });
    it('zwei ABs mit verschiedenen Nummern: der nächste Termin und der weitere, ab drei die Anzahl', () => {
        expect(satz([ab('2026-10-22', 1), ab('2026-10-15', 2)])).toEqual(['kommt', 'Kommt voraussichtlich', 'Do, 15.10.2026', 'weiterer Termin 22.10.2026', null]);
        expect(stand([ab('2026-10-22', 1), ab('2026-10-15', 2), ab('2026-10-29', 3)]).zusatz).toBe('2 weitere Termine');
        expect(stand([ab('2026-10-15', 1), ab('2026-10-15', 2)]).zusatz).toBe('in 5 Tagen');
    });
    it('neue Fassung mit verschobenem Termin: nur die neue Fassung gilt, egal in welche Richtung', () => {
        expect(satz([ersetztDurch(ab('2026-10-15', 1, 'AB 7', '2026-09-01'), 2), ab('2026-10-22', 2, 'AB 8', '2026-09-08')])).toEqual(['kommt', 'Kommt voraussichtlich', 'Do, 22.10.2026', 'in 12 Tagen', null]);
        expect(stand([ersetztDurch(ab('2026-10-22', 1, 'AB 7', '2026-09-01'), 2), ab('2026-10-15', 2, 'AB 7', '2026-09-08')]).wert).toBe('Do, 15.10.2026');
    });
    it('eine AB geliefert, eine kommt noch: Was kommt, steht vorne', () => {
        const belege = [ab('2026-09-30', 1), ab('2026-10-22', 2), ls(3, '2026-09-30')];
        expect(satz(belege, [[3, 1]])).toEqual(['kommt', 'Kommt voraussichtlich', 'Do, 22.10.2026', 'in 12 Tagen', 'ein Teil kam am 30.09.2026']);
        expect(satz(belege, [[1, 3]])).toEqual(satz(belege, [[3, 1]]));
    });
    it('Lieferschein an der alten Version zählt für die neue mit', () => {
        expect(satz([ersetztDurch(ab('2026-10-15', 1, 'AB 7', '2026-09-01'), 2), ab('2026-10-22', 2, 'AB 7', '2026-09-08'), ls(3, '2026-09-30')], [[3, 1]]))
            .toEqual(['geliefert', 'Geliefert am', '30.09.2026', null, null]);
    });
    it('überfällig: seit wann, bei mehreren die älteste', () => {
        expect(satz([ab('2026-10-05')])).toEqual(['ueberfaellig', 'Sollte da sein seit', 'Mo, 05.10.2026', 'überfällig', null]);
        expect(stand([ab('2026-10-06')]).zusatz).toBe('4 Tage überfällig');
        expect(stand([ab('2026-10-09')]).zusatz).toBe('1 Tag überfällig');
        expect(stand([ab('2026-10-09', 1), ab('2026-10-05', 2)]).wert).toBe('Mo, 05.10.2026');
        expect(satz([ab('2026-09-30', 1), ab('2026-10-05', 2), ls(3, '2026-09-30')], [[3, 1]])).toEqual(['ueberfaellig', 'Sollte da sein seit', 'Mo, 05.10.2026', 'überfällig', 'ein Teil kam am 30.09.2026']);
    });
    it('Lieferschein ohne Verbindung zu einer AB: nie „überfällig“ behaupten', () => {
        expect(satz([ab('2026-10-05'), ls(2, '2026-09-30')])).toEqual(['geliefert', 'Geliefert am', '30.09.2026', null, null]);
        expect(stand([ab('2026-09-30', 1), ab('2026-10-05', 2), ls(3, '2026-09-30'), ls(4, '2026-10-01')], [[3, 1]]).art).toBe('geliefert');
    });
    it('Rechnung macht „überfällig“ zweifelhaft, außer sie gehört klar zu einer anderen AB', () => {
        expect(satz([ab('2026-09-01'), re(2)])).toEqual(['unbekannt', 'Termin war', 'Di, 01.09.2026', null, null]);
        const belege = [ab('2026-09-30', 1), ab('2026-10-05', 2), ls(3, '2026-09-30'), re(4)];
        expect(stand(belege, [[3, 1], [4, 3]]).art).toBe('ueberfaellig');
        expect(stand(belege, [[3, 1], [4, 1]]).art).toBe('ueberfaellig');
        expect(stand(belege, [[3, 1]]).art).toBe('geliefert');
        expect(stand(belege, [[3, 1], [4, 1], [4, 2]]).art).toBe('geliefert');
    });
    it('geliefert: einer mit Datum, mehrere als „zuletzt“ mit Anzahl; der Eingang im Programm ist kein Liefertag', () => {
        expect(satz([ab('2026-10-20'), ls(2, '2026-09-30')], [[2, 1]])).toEqual(['geliefert', 'Geliefert am', '30.09.2026', null, null]);
        expect(satz([ls(2, '2026-09-22'), ls(3, '2026-09-30'), ls(4, null, { eingangsDatum: '2026-10-02' })])).toEqual(['geliefert', 'Zuletzt geliefert am', '30.09.2026', '3 Lieferscheine', null]);
        expect(satz([ls(2, null, { eingangsDatum: '2026-09-30' })])).toEqual(['geliefert', 'Lieferung', 'Geliefert', null, null]);
    });
    it('Kette mit drei Angeboten, zwei ABs, drei Lieferscheinen, zwei Rechnungen', () => {
        expect(lieferstand(VIELE_BELEGE, HEUTE)).toEqual({ art: 'geliefert', vorspann: 'Zuletzt geliefert am', wert: '30.09.2026', zusatz: '3 Lieferscheine', dazu: null, fehlt: null });
    });
    it('alte AB und Lieferschein abgelegt, neue Fassung offen: Der Lieferschein zählt für die neue mit', () => {
        const alt = { ...ersetztDurch(ab('2026-10-01', 1, 'AB 7', '2026-09-01'), 2), ausgeblendet: true };
        const lieferschein = ls(3, '2026-10-01', { ausgeblendet: true });
        expect(stand([alt, lieferschein, ab('2026-10-01', 2, 'AB 7', '2026-09-08')], [[3, 1]]).art).toBe('geliefert');
        const neuAbgelegt = { ...ab('2026-10-01', 2, 'AB 7', '2026-09-08'), ausgeblendet: true };
        expect(stand([ersetztDurch(ab('2026-10-20', 1, 'AB 7', '2026-09-01'), 2), lieferschein, neuAbgelegt], [[3, 2]]).art).toBe('geliefert');
    });
    describe('Montag kann eine Kalenderwoche sein', () => {
        const am = (tag: number, termin = '2026-10-12') => satz([ab(termin)], [], new Date(2026, 9, tag));
        it('Montag heute, Dienstag bis Freitag neutral, ab Samstag überfällig', () => {
            expect(am(12)).toEqual(['kommt', 'Kommt voraussichtlich', 'Mo, 12.10.2026', 'heute', null]);
            for (const tag of [13, 16]) expect(am(tag)).toEqual(['erwartet', 'Erwartet seit', 'Mo, 12.10.2026', 'evtl. im Lauf der Woche', null]);
            expect(am(17)).toEqual(['ueberfaellig', 'Sollte da sein seit', 'Mo, 12.10.2026', 'überfällig', null]);
        });
        it('andere Wochentage sind sofort überfällig', () => {
            expect(am(14, '2026-10-13')[0]).toBe('ueberfaellig');
        });
        it('mit weiterem Termin; unklare Lieferscheine behaupten auch hier nichts', () => {
            expect(satz([ab('2026-10-12', 1), ab('2026-10-22', 2)], [], new Date(2026, 9, 14))).toEqual(['erwartet', 'Erwartet seit', 'Mo, 12.10.2026', 'weiterer Termin 22.10.2026', null]);
            expect(stand([ab('2026-10-12'), ls(3, '2026-10-01')], [], new Date(2026, 9, 14)).art).toBe('geliefert');
        });
    });
    it('neue Fassung nach dem letzten Lieferschein mit späterem Termin: steht aus, ein Teil ist da', () => {
        const kette = (datum: string, termin: string) => [ersetztDurch(ab('2026-09-30', 1, 'AB 7', '2026-09-01'), 2), ab(termin, 2, 'AB 7', datum), ls(3, '2026-09-30')];
        expect(satz(kette('2026-10-02', '2026-10-22'), [[3, 1]])).toEqual(['kommt', 'Kommt voraussichtlich', 'Do, 22.10.2026', 'in 12 Tagen', 'ein Teil kam am 30.09.2026']);
        expect(stand(kette('2026-10-02', '2026-10-08'), [[3, 1]]).art).toBe('ueberfaellig');
        // Vor oder am Tag der Lieferung geschrieben, oder der Termin lag schon davor: erledigt
        expect(stand(kette('2026-09-30', '2026-10-22'), [[3, 1]]).art).toBe('geliefert');
        expect(stand(kette('2026-10-02', '2026-09-30'), [[3, 1]]).art).toBe('geliefert');
    });
    it('einzelne AB, die erst nach dem Lieferschein geschrieben ist: geliefert, nie wieder offen', () => {
        const belege = [ab('2026-10-13', 1, 'AB-1', '2026-10-05'), ls(2, '2026-10-02')];
        for (const tag of [10, 14]) expect(satz(belege, [[2, 1]], new Date(2026, 9, tag))).toEqual(['geliefert', 'Geliefert am', '02.10.2026', null, null]);
    });
    it('hängt ein Lieferschein direkt an der neuen Fassung, ist sie geliefert', () => {
        const belege = [ersetztDurch(ab('2026-09-30', 1, 'AB 7', '2026-09-01'), 2), ab('2026-10-22', 2, 'AB 7', '2026-10-02'), ls(3, '2026-09-30')];
        expect(stand(belege, [[3, 1], [3, 2]]).art).toBe('geliefert');
    });
    it('eine kommt, eine andere fehlt: Das Kommende bleibt vorne, das Fehlende steht dabei', () => {
        const belege = [ab('2026-10-22', 1), ab('2026-10-05', 2)];
        expect(stand(belege)).toEqual({ art: 'kommt', vorspann: 'Nächster Termin', wert: 'Do, 22.10.2026', zusatz: 'in 12 Tagen', dazu: null, fehlt: '1 Lieferung fehlt seit 05.10.2026' });
        expect(stand([...belege, ab('2026-10-08', 3)]).fehlt).toBe('2 Lieferungen fehlen seit 05.10.2026');
        // Nicht eindeutig: Der Lieferschein könnte zur zweiten AB gehören
        expect(stand([...belege, ls(4, '2026-10-05')]).fehlt).toBeNull();
        expect(stand([ab('2026-10-05')]).fehlt).toBeNull();
    });
    it('AB und Lieferschein nur über dieselbe Rechnung verbunden: geliefert, wenn genau eine AB an ihr hängt', () => {
        const belege = [ab('2026-10-20', 1), ls(3, '2026-09-30'), re(4)];
        expect(satz(belege, [[4, 1], [4, 3]])).toEqual(['geliefert', 'Geliefert am', '30.09.2026', null, null]);
        expect(stand([...belege, ab('2026-10-22', 2)], [[4, 1], [3, 4], [4, 2]]).wert).toBe('Di, 20.10.2026');
        // Zwei Fassungen derselben AB sind eine
        expect(stand([ersetztDurch(belege[0], 2), ...belege.slice(1), ab('2026-10-22', 2, 'AB-1', '2026-09-25')], [[4, 1], [3, 4], [4, 2]]).art).toBe('geliefert');
    });
    it('nur Auftragsbestätigungen nennen einen Termin; keiner oder ein kaputter heißt unbekannt', () => {
        expect(satz([ab(null)])).toEqual(['unbekannt', 'Lieferung', 'Kein Termin bekannt', null, null]);
        expect(stand([ab('KW 42')]).art).toBe('unbekannt');
        expect(stand([beleg(1, 'ANGEBOT', 'AN-1', '2026-09-01', { liefertermin: '2026-10-20' })]).art).toBe('unbekannt');
    });
    it('geliefert, aber die Reklamation ist offen: nicht mehr „alles gut“', () => {
        const mangel = ls(3, '2026-09-30', { lieferungStand: 'REKLAMATION_OFFEN' });
        expect(stand([mangel])).toEqual({ art: 'reklamation', vorspann: 'Geliefert am', wert: '30.09.2026', zusatz: null, dazu: null, fehlt: 'Reklamation offen' });
        expect(stand([mangel, ls(4, '2026-10-02', { lieferungStand: 'IN_ORDNUNG' })]).art).toBe('reklamation');
        for (const lieferungStand of ['IN_ORDNUNG', 'GEKLAERT', 'NICHT_KONTROLLIERT', 'TEILLIEFERUNG', null] as const) {
            expect(stand([ls(3, '2026-09-30', { lieferungStand })])).toMatchObject({ art: 'geliefert', fehlt: null });
        }
    });
    it('es kommt noch etwas und die erste Lieferung ist reklamiert: Der Termin bleibt vorne, die Reklamation steht dabei', () => {
        const belege = [ab('2026-09-30', 1), ab('2026-10-22', 2), ls(3, '2026-09-30', { lieferungStand: 'REKLAMATION_OFFEN' })];
        expect(stand(belege, [[3, 1]])).toMatchObject({ art: 'kommt', wert: 'Do, 22.10.2026', fehlt: 'Reklamation offen', dazu: 'ein Teil kam am 30.09.2026' });
        expect(stand([...belege, ab('2026-10-05', 5)], [[3, 1]])).toMatchObject({ fehlt: 'Reklamation offen', dazu: '1 Lieferung fehlt seit 05.10.2026, ein Teil kam am 30.09.2026' });
    });
    it('zählt Kalendertage auch über die Zeitumstellung', () => {
        vi.stubEnv('TZ', 'Europe/Berlin');
        expect(stand([ab('2026-10-26')], [], new Date(2026, 9, 24, 0, 30)).zusatz).toBe('in 2 Tagen');
        expect(stand([ab('2026-03-28')], [], new Date(2026, 2, 30, 23, 30)).zusatz).toBe('2 Tage überfällig');
    });
});
