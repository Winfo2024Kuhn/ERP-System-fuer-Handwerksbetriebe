import { describe, expect, it } from 'vitest';
import {
    bildeAbwesenheitsBloecke, filtereNachArten, ganztagsEintraege, monatsWoche, segmenteDerWoche, tagesEintraege, terminDetail, termineJeTag,
    zeitTermine,
} from './kalenderModell';
import type { AbwesenheitBlock, Geburtstag, TeamAbwesenheit, Termin } from './kalenderTypen';
import { tageImZeitraum } from './kalenderZeit';

/** Dummy-Daten (DSGVO): nur Mustermann-Namen. */
const tag = (datum: string, teil: Partial<TeamAbwesenheit> = {}): TeamAbwesenheit => ({
    id: Number(datum.replaceAll('-', '')), datum, typ: 'URLAUB', stunden: 8, mitarbeiterId: 3, mitarbeiterName: 'Max Mustermann',
    zeitraumVon: '2026-12-22', zeitraumBis: '2027-01-02', tageImBlock: 7, urlaubsantragId: 5, antragStatus: 'GENEHMIGT', notiz: 'Skiurlaub',
    ...teil,
});

const termin = (teil: Partial<Termin> = {}): Termin => ({
    id: 1, titel: 'Montage', beschreibung: null, datum: '2026-12-14', startZeit: '09:00:00', endeZeit: '10:00:00', ganztaegig: false,
    farbe: null, projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null, lieferantName: null,
    anfrageId: null, anfrageBetreff: null, erstellerId: 1, erstellerName: 'Max Mustermann', teilnehmer: [], darfBearbeiten: true, ...teil,
});

const geburtstag = (teil: Partial<Geburtstag> = {}): Geburtstag => ({
    datum: '2026-12-17', art: 'KUNDE', name: 'Max Mustermann', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null, ...teil,
});

const frist = (teil: Partial<Termin> = {}): Termin => termin({
    id: 50, titel: 'Rückmeldung: Max Mustermann – Carport', ganztaegig: true, startZeit: null, endeZeit: null, farbe: null,
    art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 9, anfrageBetreff: 'Carport', ...teil,
});

const woche = (montag: string) => tageImZeitraum({ von: montag, bis: addiere(montag, 6) });
function addiere(datum: string, tage: number): string {
    const d = new Date(`${datum}T12:00:00`);
    d.setDate(d.getDate() + tage);
    return d.toISOString().slice(0, 10);
}

describe('Abwesenheitstage werden zu Blöcken', () => {
    it('fasst Tage derselben Person mit gleichem Zeitraum zu einem Block zusammen', () => {
        // Urlaub 22.12.–02.01.: Arbeitstage ohne Wochenende und Feiertage.
        const tage = ['2026-12-22', '2026-12-23', '2026-12-28', '2026-12-29', '2026-12-30', '2027-01-01', '2027-01-02'].map(d => tag(d));
        const bloecke = bildeAbwesenheitsBloecke(tage);
        expect(bloecke).toHaveLength(1);
        expect(bloecke[0]).toMatchObject({
            art: 'URLAUB', mitarbeiterName: 'Max Mustermann', von: '2026-12-22', bis: '2027-01-02', tage: 7,
            antragStatus: 'GENEHMIGT', notiz: 'Skiurlaub', urlaubsantragId: 5,
        });
    });

    it('trennt Personen und Arten', () => {
        const bloecke = bildeAbwesenheitsBloecke([
            tag('2026-12-22'),
            tag('2026-12-22', { mitarbeiterId: 4, mitarbeiterName: 'Erika Musterfrau' }),
            tag('2026-12-22', { typ: 'ABWESEND', zeitraumVon: '2026-12-22', zeitraumBis: '2026-12-22', notiz: null, tageImBlock: 1 }),
        ]);
        expect(bloecke).toHaveLength(3);
        expect(bloecke.map(b => b.art)).toEqual(['URLAUB', 'URLAUB', 'ABWESEND']);
    });

    it('nimmt ohne Zeitraum vom Server jeden Tag für sich', () => {
        const bloecke = bildeAbwesenheitsBloecke([
            tag('2026-12-22', { zeitraumVon: null, zeitraumBis: null, tageImBlock: null }),
            tag('2026-12-23', { zeitraumVon: undefined, zeitraumBis: undefined, tageImBlock: undefined }),
        ]);
        expect(bloecke.map(b => [b.von, b.bis, b.tage])).toEqual([['2026-12-22', '2026-12-22', 1], ['2026-12-23', '2026-12-23', 1]]);
    });

    it('zeigt unbekannte Arten als „Abwesend“', () => {
        expect(bildeAbwesenheitsBloecke([tag('2026-12-22', { typ: 'NEU' })])[0].art).toBe('ABWESEND');
    });
});

const block = (von: string, bis: string, key = `${von}-${bis}`): AbwesenheitBlock => ({
    key, art: 'URLAUB', mitarbeiterId: 3, mitarbeiterName: 'Max Mustermann', von, bis, tage: 1,
    urlaubsantragId: null, antragStatus: null, notiz: null,
});

describe('Balken je Wochenzeile', () => {
    it('läuft durchgehend über das Wochenende und teilt sich am Monats- und Wochenwechsel', () => {
        const urlaub = block('2026-12-22', '2027-01-02');
        // Woche 21.–27.12.: beginnt Dienstag, läuft bis Sonntag weiter.
        expect(segmenteDerWoche([urlaub], woche('2026-12-21'))).toEqual([
            { eintrag: urlaub, startSpalte: 1, spannweite: 6, beginntHier: true, endetHier: false, spur: 0 },
        ]);
        // Woche 28.12.–03.01.: über den Jahres- und Monatswechsel, endet Samstag.
        expect(segmenteDerWoche([urlaub], woche('2026-12-28'))).toEqual([
            { eintrag: urlaub, startSpalte: 0, spannweite: 6, beginntHier: false, endetHier: true, spur: 0 },
        ]);
        expect(segmenteDerWoche([urlaub], woche('2027-01-04'))).toEqual([]);
    });

    it('legt überlappende Balken in eigene Spuren und füllt Lücken wieder auf', () => {
        const a = block('2026-12-14', '2026-12-16', 'a');
        const b = block('2026-12-15', '2026-12-18', 'b');
        const c = block('2026-12-17', '2026-12-17', 'c');
        const spuren = Object.fromEntries(segmenteDerWoche([c, b, a], woche('2026-12-14')).map(s => [s.eintrag.key, s.spur]));
        expect(spuren).toEqual({ a: 0, b: 1, c: 0 });
    });
});

describe('Monatswoche: was in eine Zelle passt', () => {
    it('zeigt ohne Balken bis zu drei Termine und zählt den Rest als „weitere“', () => {
        const termine = termineJeTag([1, 2, 3, 4].map(i => termin({ id: i, titel: `T${i}`, startZeit: `0${i + 5}:00:00` })));
        const ergebnis = monatsWoche(woche('2026-12-14'), [], termine);
        expect(ergebnis.sichtbareSpuren).toBe(0);
        expect(ergebnis.tage[0].termine.map(t => t.titel)).toEqual(['T1', 'T2', 'T3']);
        expect(ergebnis.tage[0].weitere).toBe(1);
        expect(ergebnis.tage[1].weitere).toBe(0);
    });

    it('zeigt höchstens zwei Balkenspuren, mindestens einen Termin, und zählt versteckte Balken mit', () => {
        const bloecke = [block('2026-12-14', '2026-12-14', 'a'), block('2026-12-14', '2026-12-15', 'b'), block('2026-12-14', '2026-12-14', 'c')];
        const termine = termineJeTag([termin({ id: 1 }), termin({ id: 2, titel: 'Aufmaß' })]);
        const ergebnis = monatsWoche(woche('2026-12-14'), bloecke, termine);
        expect(ergebnis.sichtbareSpuren).toBe(2);
        expect(ergebnis.segmente.filter(s => s.spur < 2)).toHaveLength(2);
        expect(ergebnis.tage[0].termine).toHaveLength(1);
        // Montag: ein Termin und ein Balken (dritte Spur) verdeckt.
        expect(ergebnis.tage[0].weitere).toBe(2);
        expect(ergebnis.tage[1].weitere).toBe(0);
    });
});

describe('Termine je Tag und Filter', () => {
    it('sortiert ganztägige zuerst, dann nach Uhrzeit', () => {
        const karte = termineJeTag([
            termin({ id: 1, titel: 'Spät', startZeit: '15:00:00' }),
            termin({ id: 2, titel: 'Ganztags', ganztaegig: true, startZeit: null }),
            termin({ id: 3, titel: 'Früh', startZeit: '07:00:00' }),
        ]);
        expect(karte.get('2026-12-14')?.map(t => t.titel)).toEqual(['Ganztags', 'Früh', 'Spät']);
    });

    it('blendet ausgeblendete Arten aus', () => {
        const daten = {
            termine: [termin()],
            bloecke: [block('2026-12-14', '2026-12-14'), { ...block('2026-12-15', '2026-12-15'), art: 'KRANKHEIT' as const }],
            feiertage: [{ datum: '2026-12-25', bezeichnung: '1. Weihnachtstag' }],
            geburtstage: [],
        };
        const gefiltert = filtereNachArten(daten, new Set(['URLAUB', 'FEIERTAG']));
        expect(gefiltert.termine).toHaveLength(1);
        expect(gefiltert.bloecke.map(b => b.art)).toEqual(['KRANKHEIT']);
        expect(gefiltert.feiertage).toEqual([]);

        expect(filtereNachArten(daten, new Set(['TERMIN'])).termine).toEqual([]);
        expect(filtereNachArten(daten, new Set())).toEqual(daten);
    });

    it('blendet Website-Anfragen und Geburtstage getrennt von Terminen aus', () => {
        const daten = { termine: [termin(), frist()], bloecke: [], feiertage: [], geburtstage: [geburtstag()] };
        expect(filtereNachArten(daten, new Set(['ANFRAGE_FRIST'])).termine.map(t => t.id)).toEqual([1]);
        expect(filtereNachArten(daten, new Set(['TERMIN'])).termine.map(t => t.id)).toEqual([50]);
        expect(filtereNachArten(daten, new Set(['GEBURTSTAG'])).geburtstage).toEqual([]);
        expect(filtereNachArten(daten, new Set(['TERMIN'])).geburtstage).toHaveLength(1);
    });
});

describe('Einträge je Tag für die Monatsansicht', () => {
    it('Geburtstage zuerst, dann die Termine sortiert; Website-Anfragen behalten ihre Art', () => {
        const karte = tagesEintraege({
            termine: [termin({ id: 1, datum: '2026-12-17', startZeit: '15:00:00' }), frist({ datum: '2026-12-17' })],
            bloecke: [], feiertage: [],
            geburtstage: [geburtstag(), geburtstag({ datum: '2026-12-18', name: 'Erika Musterfrau' })],
        });
        expect(karte.get('2026-12-17')?.map(e => e.art)).toEqual(['GEBURTSTAG', 'ANFRAGE_FRIST', 'TERMIN']);
        expect(karte.get('2026-12-18')?.map(e => e.art)).toEqual(['GEBURTSTAG']);
    });

    it('terminDetail ordnet nach Art zu', () => {
        expect(terminDetail(termin())).toEqual({ art: 'TERMIN', termin: termin() });
        expect(terminDetail(frist()).art).toBe('ANFRAGE_FRIST');
    });
});

describe('Ganztägiges für Woche und Tag', () => {
    it('macht aus Abwesenheiten, Feiertagen und ganztägigen Terminen Spannen mit Farbe und Beschriftung', () => {
        const eintraege = ganztagsEintraege({
            bloecke: [block('2026-12-22', '2027-01-02')],
            feiertage: [{ datum: '2026-12-25', bezeichnung: '1. Weihnachtstag' }],
            termine: [termin({ id: 4, titel: 'Inventur', ganztaegig: true, startZeit: null, farbe: '#dc2626' }), termin({ id: 5 })],
            geburtstage: [],
        });
        expect(eintraege.map(e => [e.key, e.von, e.bis, e.text, e.farbe, e.detail.art])).toEqual([
            ['a-2026-12-22-2027-01-02', '2026-12-22', '2027-01-02', 'Max Mustermann', '#0ea5e9', 'URLAUB'],
            ['f-2026-12-25-0', '2026-12-25', '2026-12-25', '1. Weihnachtstag', '#f43f5e', 'FEIERTAG'],
            ['t-4', '2026-12-14', '2026-12-14', 'Inventur', '#7c3aed', 'TERMIN'],
        ]);
        expect(eintraege[0].beschriftung).toBe('Max Mustermann, Urlaub, 22.12.2026 – 02.01.2027');
        expect(eintraege[1].beschriftung).toBe('1. Weihnachtstag, Feiertag, 25.12.2026');
    });

    it('Website-Anfragen sind pink und merken „erledigt“; Geburtstage stehen mit Namen in Indigo', () => {
        const eintraege = ganztagsEintraege({
            bloecke: [], feiertage: [],
            termine: [frist({ erledigtAm: '2026-12-15T10:12:00' })],
            geburtstage: [geburtstag()],
        });
        expect(eintraege.map(e => [e.key, e.von, e.text, e.farbe, e.detail.art, e.erledigt])).toEqual([
            ['g-2026-12-17-KUNDE-7-0', '2026-12-17', 'Max Mustermann', '#6366f1', 'GEBURTSTAG', false],
            ['t-50', '2026-12-14', 'Rückmeldung: Max Mustermann – Carport', '#d946ef', 'ANFRAGE_FRIST', true],
        ]);
        expect(eintraege[0].beschriftung).toBe('Max Mustermann, Geburtstag, 17.12.2026');
        expect(eintraege[1].beschriftung).toBe('Rückmeldung: Max Mustermann – Carport, Website-Anfrage, 14.12.2026, erledigt');
    });

    it('zeitTermine sind nur die mit Uhrzeit', () => {
        const liste = [termin({ id: 1 }), termin({ id: 2, ganztaegig: true }), termin({ id: 3, startZeit: null })];
        expect(zeitTermine(liste).map(t => t.id)).toEqual([1]);
    });
});
