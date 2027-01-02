import { Split, Stethoscope } from 'lucide-react';
import { describe, expect, it } from 'vitest';
import { kategorieFuerEintrag, type NotificationSummary, type RecentItemDto } from '../../components/layout/notification-helpers';
import { EINTRAG_AKTIONEN, EINTRAG_FARBEN, EINTRAG_ICONS, GRUPPEN, gruppeZuId, gruppiere, themaAusAdresse } from './gruppen';

function eintrag(id: string, type: string, link = ''): RecentItemDto {
    return { id, type, title: id, subtitle: '', timestamp: '2026-10-11T02:00:17', link };
}

const SUMMARY: NotificationSummary = {
    totalCount: 1240,
    categories: [
        { type: 'TERMINE', label: 'Bevorstehende Termine', count: 1, icon: 'CalendarClock', link: '/kalender' },
        { type: 'EMAILS', label: 'Ungelesene E-Mails', count: 2, icon: 'Mail', link: '/emails/inbox' },
        { type: 'EMAILS_SUPPLIERS', label: 'Lieferanten', count: 1234, icon: 'Package', link: '/emails/suppliers' },
        { type: 'UPDATE', label: 'Update', count: 1, icon: 'RefreshCw', link: '' },
        { type: 'SICHERUNG', label: 'Sicherung', count: 1, icon: 'HardDrive', link: '' },
        { type: 'RECHNUNGEN', label: 'Neue Lieferantenrechnungen', count: 1, icon: 'Truck', link: '/offeneposten?tab=eingang' },
    ],
    recentItems: [
        eintrag('TERMIN:1', 'TERMIN', '/kalender?date=2026-10-11'),
        eintrag('EMAIL:1', 'EMAIL', '/emails/inbox/1'),
        eintrag('EMAIL:2', 'EMAIL', '/emails/inbox/2'),
        eintrag('EMAIL:3', 'EMAIL', '/emails/suppliers/3'),
        eintrag('SICHERUNG:20261011-020017', 'SICHERUNG'),
        eintrag('UPDATE:20261011-030000', 'UPDATE'),
    ],
};

describe('Meine Anträge', () => {
    const vorschlag = eintrag('ABWESENHEIT_VORSCHLAG:3', 'ABWESENHEIT_VORSCHLAG', '/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10');
    const entscheidung = eintrag('MEIN_URLAUB_ENTSCHEIDUNG:4:ABGELEHNT', 'MEIN_URLAUB_ENTSCHEIDUNG', '/urlaubsantraege?ansicht=meine');

    it('fasst Vorschlag und Entscheidung in einem Thema zusammen, jeweils mit Flugzeug', () => {
        expect(kategorieFuerEintrag(vorschlag)).toBe('MEIN_URLAUB');
        expect(kategorieFuerEintrag(entscheidung)).toBe('MEIN_URLAUB');
        const [gruppe] = gruppiere({ totalCount: 2, categories: [{ type: 'MEIN_URLAUB', label: 'Meine Anträge', count: 2, icon: 'Plane', link: '/urlaubsantraege?ansicht=meine' }], recentItems: [vorschlag, entscheidung] });
        expect(gruppe).toMatchObject({ gruppe: { id: 'mein-urlaub', label: 'Meine Anträge' }, anzahl: 2, reste: [] });
        expect(EINTRAG_ICONS.ABWESENHEIT_VORSCHLAG).toBe(EINTRAG_ICONS.URLAUBSANTRAG);
        expect(EINTRAG_ICONS.MEIN_URLAUB_ENTSCHEIDUNG).toBe(EINTRAG_ICONS.URLAUBSANTRAG);
    });

    it('eine Rückzugsanfrage steht bei den Admins unter Personal, wie ein neuer Antrag', () => {
        const zurueck = eintrag('URLAUBSANTRAG_RUECKZUG:9:2026-12-01T08:00:00', 'URLAUBSANTRAG_RUECKZUG', '/urlaubsantraege?ansicht=genehmigen&antragId=9');
        expect(kategorieFuerEintrag(zurueck)).toBe('URLAUBSANTRAEGE');
        const [gruppe] = gruppiere({ totalCount: 1, categories: [{ type: 'URLAUBSANTRAEGE', label: 'Offene Anträge', count: 1, icon: 'Plane', link: '/urlaubsantraege' }], recentItems: [zurueck] });
        expect(gruppe).toMatchObject({ gruppe: { id: 'personal' }, anzahl: 1, reste: [] });
        expect(EINTRAG_ICONS.URLAUBSANTRAG_RUECKZUG).toBeDefined();
        expect(EINTRAG_FARBEN.URLAUBSANTRAG_RUECKZUG).toBeDefined();
    });

    it('der Vorschlag nennt seine Handlung und bleibt stehen, bis die Abwesenheit gespeichert ist', () => {
        expect(EINTRAG_AKTIONEN.ABWESENHEIT_VORSCHLAG).toEqual({ text: 'Abwesenheit einstellen', wegklicken: 'Nicht nötig', bleibtBeimOeffnen: true });
    });
});

describe('Werkstoffzeugnisse prüfen', () => {
    it('steht unter Lieferanten, nennt die Handlung und bleibt, bis das Zeugnis erledigt ist', () => {
        const nichtGelesen = eintrag('WERKSTOFFZEUGNIS_PRUEFEN:42', 'WERKSTOFFZEUGNIS_PRUEFEN', '/lieferanten?lieferantId=7&tab=dokumente&dokument=42');
        expect(kategorieFuerEintrag(nichtGelesen)).toBe('WERKSTOFFZEUGNISSE_PRUEFEN');
        const [gruppe] = gruppiere({ totalCount: 1, categories: [{ type: 'WERKSTOFFZEUGNISSE_PRUEFEN', label: 'Werkstoffzeugnisse prüfen', count: 1, icon: 'FileBadge', link: '/lieferanten' }], recentItems: [nichtGelesen] });
        expect(gruppe).toMatchObject({ gruppe: { id: 'lieferanten' }, anzahl: 1, reste: [] });
        expect(EINTRAG_ICONS.WERKSTOFFZEUGNIS_PRUEFEN).toBeDefined();
        expect(EINTRAG_FARBEN.WERKSTOFFZEUGNIS_PRUEFEN).toBeDefined();
        expect(EINTRAG_AKTIONEN.WERKSTOFFZEUGNIS_PRUEFEN).toEqual({ text: 'Zeugnis prüfen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true });
    });
});

describe('Rechnungen neu aufteilen', () => {
    it('steht unter Lieferanten, nennt die Handlung und bleibt, bis die Aufteilung gespeichert ist', () => {
        const offen = eintrag('RECHNUNG_NEU_AUFTEILEN:42', 'RECHNUNG_NEU_AUFTEILEN', '/lieferanten?lieferantId=7&tab=dokumente&dokument=42');
        expect(kategorieFuerEintrag(offen)).toBe('RECHNUNGEN_NEU_AUFTEILEN');
        const [gruppe] = gruppiere({ totalCount: 1, categories: [{ type: 'RECHNUNGEN_NEU_AUFTEILEN', label: 'Rechnungen neu aufteilen', count: 1, icon: 'Split', link: '/lieferanten' }], recentItems: [offen] });
        expect(gruppe).toMatchObject({ gruppe: { id: 'lieferanten' }, anzahl: 1, reste: [] });
        expect(EINTRAG_ICONS.RECHNUNG_NEU_AUFTEILEN).toBe(Split);
        expect(EINTRAG_FARBEN.RECHNUNG_NEU_AUFTEILEN).toBe('text-amber-600');
        expect(EINTRAG_AKTIONEN.RECHNUNG_NEU_AUFTEILEN).toEqual({ text: 'Neu aufteilen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true });
    });
});

describe('Lange Krankheit', () => {
    const TYPEN = ['LK_VIER_WOCHEN', 'LK_LOHNFORTZAHLUNG_ENDET', 'LK_UMSTELLEN', 'LK_URLAUB', 'LK_GESPRAECH'];

    it('steht unter Personal, mit Stethoskop und Farbe', () => {
        const eintraege = TYPEN.map((typ) => eintrag(`${typ}:12`, typ, '/langzeitkrankmeldungen?meldungId=12'));
        const gruppen = gruppiere({ totalCount: 5, categories: [{ type: 'LANGE_KRANKHEIT', label: 'Lange Krankheit', count: 5, icon: 'Stethoscope', link: '/langzeitkrankmeldungen' }], recentItems: eintraege });
        expect(gruppen).toHaveLength(1);
        expect(gruppen[0]).toMatchObject({ gruppe: { id: 'personal' }, anzahl: 5, reste: [] });
        for (const typ of TYPEN) {
            expect(EINTRAG_ICONS[typ]).toBe(Stethoscope);
            expect(EINTRAG_FARBEN[typ]).toBeDefined();
        }
    });

    it('bleibt beim Öffnen stehen, bis es wirklich getan ist', () => {
        for (const typ of ['LK_VIER_WOCHEN', 'LK_UMSTELLEN', 'LK_URLAUB', 'LK_GESPRAECH']) expect(EINTRAG_AKTIONEN[typ]?.bleibtBeimOeffnen).toBe(true);
        expect(EINTRAG_AKTIONEN.LK_LOHNFORTZAHLUNG_ENDET).toBeUndefined();
    });
});

describe('GRUPPEN', () => {
    it('„Sicherung & Updates“ steht ganz oben, danach die bisherige Reihenfolge', () => {
        expect(GRUPPEN.map(g => g.id)).toEqual([
            'betrieb', 'mein-urlaub', 'webseite', 'telefon', 'zeiterfassung', 'posteingaenge', 'geschaeft', 'finanzen', 'termine', 'personal', 'lieferanten',
        ]);
        expect(GRUPPEN[0]).toMatchObject({
            label: 'Sicherung & Updates',
            types: ['SICHERUNG', 'UPDATE'],
            recentTypes: ['SICHERUNG', 'UPDATE'],
            accentText: 'text-red-700',
            accentBg: 'bg-red-50',
        });
    });

    it('kennt alle Kategorie-Typen des Servers genau einmal', () => {
        const alle = GRUPPEN.flatMap(g => g.types);
        expect(new Set(alle).size).toBe(alle.length);
        expect([...alle].sort()).toEqual([
            'ANFRAGEN_WEBSEITE', 'AUSGANG_UEBERFAELLIG', 'BANKVERBINDUNG_NEU', 'BAUTAGEBUCH', 'EHEGATTENGEHALT_FEHLT', 'EINGANG_FAELLIG', 'EMAILS',
            'EMAILS_OFFERS', 'EMAILS_PROJECTS', 'EMAILS_SPAM_VERDACHT', 'EMAILS_SUPPLIERS', 'FREIGABEN_ANGENOMMEN', 'LANGE_KRANKHEIT', 'LIEFERSCHEINE',
            'MEIN_URLAUB', 'MONATSABSCHLUSS', 'ORGANIGRAMM', 'RECHNUNGEN', 'RECHNUNGEN_NEU_AUFTEILEN', 'REKLAMATIONEN', 'SICHERUNG', 'SPRACHNACHRICHTEN', 'TERMINE', 'UPDATE',
            'URLAUBSANTRAEGE', 'VERPASSTE_ANRUFE', 'WERKSTOFFZEUGNISSE_PRUEFEN', 'ZEITEN_AUTO_BEENDET', 'ZEITEN_UEBERSCHNEIDUNG',
        ]);
    });

    it('„Posteingänge erledigen“ schickt weder Spam noch Newsletter mit (beide klingeln nicht, #386)', () => {
        const post = GRUPPEN.find(g => g.id === 'posteingaenge');
        expect(post?.types).toEqual(['EMAILS', 'EMAILS_PROJECTS', 'EMAILS_OFFERS', 'EMAILS_SUPPLIERS', 'EMAILS_SPAM_VERDACHT']);
    });

    it('stellt „Vielleicht Spam“ zu den Posteingängen, mit Link in den gefilterten Posteingang', () => {
        const gruppen = gruppiere({
            totalCount: 2,
            categories: [{ type: 'EMAILS_SPAM_VERDACHT', label: 'Vielleicht Spam', count: 2, icon: 'ShieldAlert', link: '/emails/inbox?verdacht=true' }],
            recentItems: [],
        });
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['posteingaenge']);
        expect(gruppen[0].reste[0]).toMatchObject({ weitere: 2, kategorie: { link: '/emails/inbox?verdacht=true' } });
    });

    it('ordnet eine einzelne „Vielleicht Spam“-Mail in der Form des Backends den Posteingängen zu', () => {
        const gruppen = gruppiere({
            totalCount: 1,
            categories: [{ type: 'EMAILS_SPAM_VERDACHT', label: 'Vielleicht Spam', count: 1, icon: 'ShieldAlert', link: '/emails/inbox?verdacht=true' }],
            recentItems: [{
                id: 'EMAIL:7', type: 'EMAIL', title: 'Konto gesperrt', subtitle: 'service@example.com',
                timestamp: '2026-12-13T09:00:00', link: '/emails/inbox/7?verdacht=true',
            }],
        });
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['posteingaenge']);
        expect(gruppen[0].eintraege.map(e => e.id)).toEqual(['EMAIL:7']);
        expect(gruppen[0].reste).toEqual([]);
    });

    it('hat für Sicherung und Update eigene Symbole', () => {
        expect(EINTRAG_ICONS.SICHERUNG).toBeDefined();
        expect(EINTRAG_ICONS.UPDATE).toBeDefined();
        expect(EINTRAG_ICONS.SICHERUNG).not.toBe(EINTRAG_ICONS.UPDATE);
    });
});

describe('gruppiere', () => {
    it('sortiert in Themen, leere Themen fallen weg, „Sicherung & Updates“ zuerst', () => {
        const gruppen = gruppiere(SUMMARY);
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['betrieb', 'posteingaenge', 'finanzen', 'termine']);
        expect(gruppen[0].eintraege.map(e => e.id)).toEqual(['SICHERUNG:20261011-020017', 'UPDATE:20261011-030000']);
        expect(gruppen[0].kategorien.map(k => k.type)).toEqual(['UPDATE', 'SICHERUNG']);
        expect(gruppen[0].anzahl).toBe(2);
    });

    it('zählt die offenen Meldungen, nicht nur die mitgeschickten', () => {
        const post = gruppiere(SUMMARY).find(g => g.gruppe.id === 'posteingaenge');
        expect(post?.anzahl).toBe(1236);
        expect(post?.eintraege).toHaveLength(3);
    });

    it('merkt sich, wo mehr offen ist als mitgeschickt – je Kategorie', () => {
        const gruppen = gruppiere(SUMMARY);
        const post = gruppen.find(g => g.gruppe.id === 'posteingaenge');
        expect(post?.reste).toEqual([
            { kategorie: SUMMARY.categories[2], angezeigt: 1, weitere: 1233 },
        ]);
        // Kategorie ganz ohne mitgeschickte Einträge: alles ist „Rest“.
        const finanzen = gruppen.find(g => g.gruppe.id === 'finanzen');
        expect(finanzen?.reste).toEqual([{ kategorie: SUMMARY.categories[5], angezeigt: 0, weitere: 1 }]);
        expect(gruppen.find(g => g.gruppe.id === 'betrieb')?.reste).toEqual([]);
    });

    it('zählt eine Gruppe ohne Kategorien über ihre Einträge', () => {
        const gruppen = gruppiere({ totalCount: 0, categories: [], recentItems: [eintrag('TERMIN:9', 'TERMIN', '/kalender')] });
        expect(gruppen).toHaveLength(1);
        expect(gruppen[0].anzahl).toBe(1);
        expect(gruppen[0].reste).toEqual([]);
    });

    it('stellt unbekannte Typen in „Weitere Meldungen“ ans Ende, statt sie zu verschlucken', () => {
        const gruppen = gruppiere({
            totalCount: 3,
            categories: [
                { type: 'NEUES_THEMA', label: 'Neues Thema', count: 2, icon: 'Star', link: '/neu' },
                { type: 'TERMINE', label: 'Termine', count: 1, icon: 'CalendarClock', link: '/kalender' },
            ],
            recentItems: [eintrag('NEU:1', 'NEU', '/neu/1'), eintrag('NEU:2', 'NEU', '/neu/2')],
        });
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['termine', 'sonstiges']);
        const sonstiges = gruppen[1];
        expect(sonstiges.gruppe.label).toBe('Weitere Meldungen');
        expect(sonstiges.gruppe.types).toEqual(['NEUES_THEMA']);
        expect(sonstiges.gruppe.recentTypes).toEqual(['NEU']);
        expect(sonstiges.anzahl).toBe(2);
    });

    it('liefert für eine leere Antwort keine Themen', () => {
        expect(gruppiere({ totalCount: 0, categories: [], recentItems: [] })).toEqual([]);
    });
});

describe('themaAusAdresse / gruppeZuId', () => {
    it('nimmt nur bekannte Themen an', () => {
        expect(themaAusAdresse('betrieb')).toBe('betrieb');
        expect(themaAusAdresse('sonstiges')).toBe('sonstiges');
        expect(themaAusAdresse('<script>')).toBeNull();
        expect(themaAusAdresse('')).toBeNull();
        expect(themaAusAdresse(null)).toBeNull();
    });

    it('findet die Anzeige-Infos eines Themas', () => {
        expect(gruppeZuId('betrieb')?.label).toBe('Sicherung & Updates');
        expect(gruppeZuId('sonstiges')?.label).toBe('Weitere Meldungen');
        expect(gruppeZuId('gibt-es-nicht')).toBeUndefined();
    });
});

describe('Überschneidungen Handy/Büro', () => {
    it('landen unter „Zeiten prüfen“ mit eigenem Symbol und gehören zu ihrer Kategorie', () => {
        const summary: NotificationSummary = {
            totalCount: 1,
            categories: [{
                type: 'ZEITEN_UEBERSCHNEIDUNG', label: 'Überschneidungen Handy/Büro', count: 1,
                icon: 'CalendarClock', link: '/zeitbuchungen',
            }],
            recentItems: [eintrag('ZEIT_UEBERSCHNEIDUNG:3', 'ZEIT_UEBERSCHNEIDUNG', '/zeitbuchungen?mitarbeiterId=7')],
        };

        const gruppen = gruppiere(summary);

        expect(gruppen.map(g => g.gruppe.id)).toEqual(['zeiterfassung']);
        expect(gruppen[0].eintraege.map(e => e.id)).toEqual(['ZEIT_UEBERSCHNEIDUNG:3']);
        expect(EINTRAG_ICONS.ZEIT_UEBERSCHNEIDUNG).toBeDefined();
        expect(kategorieFuerEintrag({ type: 'ZEIT_UEBERSCHNEIDUNG', link: '' })).toBe('ZEITEN_UEBERSCHNEIDUNG');
    });
});

describe('Ehegattengehalt nicht gebucht', () => {
    it('landet unter „Finanzen“ mit eigenem Symbol und gehört zu seiner Kategorie', () => {
        const summary: NotificationSummary = {
            totalCount: 1,
            categories: [{ type: 'EHEGATTENGEHALT_FEHLT', label: 'Ehegattengehalt nicht gebucht', count: 1, icon: 'Wallet', link: '/buchhaltung' }],
            recentItems: [eintrag('EHEGATTENGEHALT_FEHLT:2026-11', 'EHEGATTENGEHALT_FEHLT', '/buchhaltung')],
        };
        const gruppen = gruppiere(summary);
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['finanzen']);
        expect(gruppen[0].eintraege.map(e => e.id)).toEqual(['EHEGATTENGEHALT_FEHLT:2026-11']);
        expect(EINTRAG_ICONS.EHEGATTENGEHALT_FEHLT).toBeDefined();
        expect(EINTRAG_FARBEN.EHEGATTENGEHALT_FEHLT).toBeDefined();
        expect(kategorieFuerEintrag({ type: 'EHEGATTENGEHALT_FEHLT', link: '' })).toBe('EHEGATTENGEHALT_FEHLT');
    });
});

describe('Neue Bankverbindung beim Lieferanten', () => {
    it('landet unter „Finanzen“ als Warnung mit eigenem Symbol und Link in den Reiter', () => {
        const link = '/lieferanten?lieferantId=31&tab=bankverbindungen';
        const summary: NotificationSummary = {
            totalCount: 1,
            categories: [{ type: 'BANKVERBINDUNG_NEU', label: 'Neue Bankverbindungen prüfen', count: 1, icon: 'Landmark', link: '/lieferanten' }],
            recentItems: [eintrag('BANKVERBINDUNG_NEU:5', 'BANKVERBINDUNG_NEU', link)],
        };
        const gruppen = gruppiere(summary);
        expect(gruppen.map(g => g.gruppe.id)).toEqual(['finanzen']);
        expect(gruppen[0].eintraege.map(e => e.link)).toEqual([link]);
        expect(gruppen[0].reste).toEqual([]);
        expect(EINTRAG_ICONS.BANKVERBINDUNG_NEU).toBeDefined();
        expect(EINTRAG_FARBEN.BANKVERBINDUNG_NEU).toBe('text-amber-600');
        expect(kategorieFuerEintrag({ type: 'BANKVERBINDUNG_NEU', link })).toBe('BANKVERBINDUNG_NEU');
    });
});

describe('Organigramm', () => {
    const meldung = eintrag('ORGANIGRAMM:7-M-4', 'ORGANIGRAMM', '/organigramm-editor');

    it('steht unter „Personal“ mit eigenem Symbol und zählt zur Kategorie', () => {
        expect(kategorieFuerEintrag(meldung)).toBe('ORGANIGRAMM');
        const [gruppe] = gruppiere({ totalCount: 1, categories: [{ type: 'ORGANIGRAMM', label: 'Organigramm prüfen', count: 1, icon: 'Network', link: '/organigramm-editor' }], recentItems: [meldung] });
        expect(gruppe.gruppe.id).toBe('personal');
        expect(EINTRAG_ICONS.ORGANIGRAMM).toBeDefined();
        expect(EINTRAG_FARBEN.ORGANIGRAMM).toBeDefined();
    });

    it('sagt, was zu tun ist, und bleibt beim Öffnen stehen, weil sie erst mit dem Speichern verschwindet', () => {
        expect(EINTRAG_AKTIONEN.ORGANIGRAMM).toEqual({ text: 'Organigramm prüfen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true });
    });
});
