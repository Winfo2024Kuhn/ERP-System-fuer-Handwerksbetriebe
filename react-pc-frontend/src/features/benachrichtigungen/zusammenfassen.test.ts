import { Mail, Package } from 'lucide-react';
import { describe, expect, it } from 'vitest';
import { aufgabe, eintrag, kategorie, stand } from './testdaten';
import { aufgabenListe, glockenText, neuigkeitenListe, nurThema, type AufgabenZeile } from './zusammenfassen';

const ANRUFE = (n: number, teil = {}) => Array.from({ length: n }, (_, i) => aufgabe(`VERPASSTER_ANRUF:${i + 1}`, teil));
const LIEFERSCHEINE = (n: number) => Array.from({ length: n }, (_, i) => eintrag(`LIEFERSCHEIN:${i + 1}`));
const mail = (id: number, ordner: string) => eintrag(`EMAIL:${id}`, { link: `/emails/${ordner}/${id}` });

const kurz = (zeilen: AufgabenZeile[]) => zeilen.map(z => (z.art === 'eintrag' ? z.item.id : `+${z.anzahl}`));

describe('aufgabenListe', () => {
    it('zeigt bis zu fünf Aufgaben einer Art einzeln', () => {
        const { zeilen, reste } = aufgabenListe(stand([kategorie('VERPASSTE_ANRUFE', 5, { zuTunCount: 5 })], ANRUFE(5)), new Set());
        expect(zeilen).toHaveLength(5);
        expect(zeilen.every(z => z.art === 'eintrag')).toBe(true);
        expect(reste).toEqual([]);
    });

    it('ab sechs stehen nur die ersten drei da, der Rest hinter einem Knopf', () => {
        const summary = stand([kategorie('VERPASSTE_ANRUFE', 7, { zuTunCount: 7 })], ANRUFE(7));
        expect(kurz(aufgabenListe(summary, new Set()).zeilen)).toEqual(['VERPASSTER_ANRUF:1', 'VERPASSTER_ANRUF:2', 'VERPASSTER_ANRUF:3', '+4']);

        const offen = aufgabenListe(summary, new Set(['VERPASSTE_ANRUFE'])).zeilen;
        expect(offen.filter(z => z.art === 'eintrag')).toHaveLength(7);
        expect(offen[3]).toMatchObject({ art: 'mehr', schluessel: 'VERPASSTE_ANRUFE', anzahl: 4, offen: true });
    });

    it('versteckt Dringendes nie', () => {
        const rechnungen = Array.from({ length: 8 }, (_, i) => aufgabe(`AUSGANG_UEBERFAELLIG:${i + 1}`, { dringend: i < 6 }));
        const { zeilen } = aufgabenListe(stand([kategorie('AUSGANG_UEBERFAELLIG', 8, { zuTunCount: 8 })], rechnungen), new Set());
        expect(kurz(zeilen)).toEqual([1, 2, 3, 4, 5, 6].map(n => `AUSGANG_UEBERFAELLIG:${n}`).concat('+2'));
    });

    it('behält die Reihenfolge des Servers und klappt nur die Art mit zu vielen ein', () => {
        const items = [aufgabe('SICHERUNG:1', { dringend: true }), ...ANRUFE(6), aufgabe('REKLAMATION:1')];
        expect(kurz(aufgabenListe(stand([], items), new Set()).zeilen))
            .toEqual(['SICHERUNG:1', 'VERPASSTER_ANRUF:1', 'VERPASSTER_ANRUF:2', 'VERPASSTER_ANRUF:3', '+3', 'REKLAMATION:1']);
    });

    it('nennt, was der Server nicht mitgeschickt hat, und zählt dabei nur Aufgaben', () => {
        const gemischt = kategorie('MEIN_URLAUB', 9, { zuTunCount: 4 });
        const { zeilen, reste } = aufgabenListe(stand([gemischt], [aufgabe('ABWESENHEIT_VORSCHLAG:1'), eintrag('MEIN_URLAUB_ENTSCHEIDUNG:1')]), new Set());
        expect(kurz(zeilen)).toEqual(['ABWESENHEIT_VORSCHLAG:1']);
        expect(reste).toEqual([{ kategorie: gemischt, angezeigt: 1, weitere: 3 }]);
    });
});

describe('neuigkeitenListe', () => {
    it('macht aus allen E-Mail-Ordnern eine Zeile und nennt die Ordner', () => {
        const summary = stand(
            [kategorie('EMAILS', 8, { link: '/emails' }), kategorie('EMAILS_PROJECTS', 4, { link: '/emails/projects' })],
            [mail(1, 'inbox'), mail(2, 'projects')],
        );
        const [zeile, ...weitere] = neuigkeitenListe(summary);
        expect(weitere).toEqual([]);
        expect(zeile).toMatchObject({
            art: 'sammel', schluessel: 'EMAILS', titel: '12 ungelesene E-Mails', untertitel: 'Posteingang 8, Projekte 4',
            icon: Mail, link: '/emails', kategorien: ['EMAILS', 'EMAILS_PROJECTS'],
        });
        if (zeile.art !== 'sammel') throw new Error('Sammelzeile erwartet');
        expect(zeile.items.map(i => i.id)).toEqual(['EMAIL:1', 'EMAIL:2']);
        expect(zeile.reste.map(r => [r.kategorie.type, r.weitere])).toEqual([['EMAILS', 7], ['EMAILS_PROJECTS', 3]]);
    });

    it('fasst andere Arten erst ab drei Einträgen zusammen', () => {
        const zwei = neuigkeitenListe(stand([kategorie('LIEFERSCHEINE', 2)], LIEFERSCHEINE(2)));
        expect(zwei.map(z => z.art)).toEqual(['eintrag', 'eintrag']);
        const [drei] = neuigkeitenListe(stand([kategorie('LIEFERSCHEINE', 3, { link: '/lieferanten' })], LIEFERSCHEINE(3)));
        expect(drei).toMatchObject({ art: 'sammel', titel: '3 neue Lieferscheine', icon: Package, kategorien: ['LIEFERSCHEINE'] });
    });

    it('zählt die Anzahl des Servers, nicht nur das Mitgeschickte', () => {
        const [zeile] = neuigkeitenListe(stand([kategorie('LIEFERSCHEINE', 140)], LIEFERSCHEINE(1)));
        expect(zeile).toMatchObject({ art: 'sammel', titel: '140 neue Lieferscheine' });
    });

    it('bleibt bei der Reihenfolge des Servers: Termine vor den übrigen', () => {
        const zeilen = neuigkeitenListe(stand(
            [kategorie('EMAILS', 1), kategorie('TERMINE', 1)],
            [eintrag('TERMIN:1'), mail(1, 'inbox')],
        ));
        expect(zeilen.map(z => z.schluessel)).toEqual(['TERMIN:1', 'EMAILS']);
    });

    it('ohne mitgeschickte Einträge bleibt der Weg zur Übersicht', () => {
        const rechnungen = kategorie('RECHNUNGEN', 2, { link: '/offeneposten?tab=eingang' });
        expect(neuigkeitenListe(stand([rechnungen]))).toEqual([
            { art: 'rest', schluessel: 'rest-RECHNUNGEN', rest: { kategorie: rechnungen, angezeigt: 0, weitere: 2 } },
        ]);
    });

    it('lässt Aufgaben weg, auch in gemischten Kategorien', () => {
        const zeilen = neuigkeitenListe(stand(
            [kategorie('MEIN_URLAUB', 2, { zuTunCount: 1 }), kategorie('VERPASSTE_ANRUFE', 3, { zuTunCount: 3 })],
            [aufgabe('ABWESENHEIT_VORSCHLAG:1'), ...ANRUFE(3), eintrag('MEIN_URLAUB_ENTSCHEIDUNG:1')],
        ));
        expect(zeilen.map(z => z.schluessel)).toEqual(['MEIN_URLAUB_ENTSCHEIDUNG:1']);
    });

    it('zeigt Arten, die es noch nicht kennt, mit dem Namen vom Server', () => {
        const [zeile] = neuigkeitenListe(stand([kategorie('NEUES_THEMA', 4, { label: 'Neues Thema' })], [eintrag('NEU:1')]));
        expect(zeile).toMatchObject({ art: 'eintrag', schluessel: 'NEU:1' });
        expect(neuigkeitenListe(stand([], [1, 2, 3].map(n => eintrag(`NEU:${n}`))))[0]).toMatchObject({ art: 'sammel', titel: '3 weitere Meldungen', kategorien: [] });
    });
});

describe('nurThema', () => {
    const summary = stand(
        [kategorie('AUSGANG_UEBERFAELLIG', 1, { zuTunCount: 1 }), kategorie('RECHNUNGEN', 4), kategorie('EMAILS', 12)],
        [aufgabe('AUSGANG_UEBERFAELLIG:1'), mail(1, 'inbox'), eintrag('RECHNUNG:1')],
    );

    it('ohne Thema bleibt alles', () => {
        expect(nurThema(summary, null)).toBe(summary);
    });

    it('filtert Kategorien, Einträge und Zahlen', () => {
        const finanzen = nurThema(summary, 'finanzen');
        expect(finanzen).toMatchObject({ totalCount: 5, zuTunCount: 1, neuigkeitenCount: 4 });
        expect(finanzen.recentItems.map(i => i.id)).toEqual(['AUSGANG_UEBERFAELLIG:1', 'RECHNUNG:1']);
    });

    it('ein Thema ohne Meldungen ist leer', () => {
        expect(nurThema(summary, 'termine')).toEqual({ totalCount: 0, zuTunCount: 0, neuigkeitenCount: 0, categories: [], recentItems: [] });
    });
});

describe('glockenText', () => {
    it.each([
        [3, 14, 'Benachrichtigungen: 3 zu tun, 14 Neuigkeiten'],
        [0, 1, 'Benachrichtigungen: 0 zu tun, 1 Neuigkeit'],
        [1234, 0, 'Benachrichtigungen: 1.234 zu tun, 0 Neuigkeiten'],
        [0, 0, 'Benachrichtigungen'],
    ])('%i Aufgaben, %i Neuigkeiten', (zuTunCount, neuigkeitenCount, text) => {
        expect(glockenText({ zuTunCount, neuigkeitenCount })).toBe(text);
    });
});
