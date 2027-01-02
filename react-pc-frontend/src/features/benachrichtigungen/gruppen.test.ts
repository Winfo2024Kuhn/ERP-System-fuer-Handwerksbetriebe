import { Split, Stethoscope } from 'lucide-react';
import { describe, expect, it } from 'vitest';
import { iconFuerEintrag, iconFuerKategorie, knopfText, wegklickTexte } from './eintragArten';
import { GRUPPEN, gruppeZuId, themaAusAdresse, themaVonEintrag, themaVonKategorie, themenMitAnzahl } from './gruppen';
import { kategorieFuerEintrag } from './meldungen';
import { aufgabe, eintrag, kategorie, stand } from './testdaten';

describe('GRUPPEN', () => {
    it('„Sicherung & Updates“ steht ganz oben, danach die feste Reihenfolge', () => {
        expect(GRUPPEN.map(g => g.id)).toEqual([
            'betrieb', 'mein-urlaub', 'webseite', 'telefon', 'zeiterfassung', 'posteingaenge', 'geschaeft', 'finanzen', 'termine', 'personal', 'lieferanten',
        ]);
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

    it('kennt weder Spam noch Newsletter (beide klingeln nicht, #386), „Vielleicht Spam“ (#387) schon', () => {
        expect(GRUPPEN.find(g => g.id === 'posteingaenge')?.types)
            .toEqual(['EMAILS', 'EMAILS_PROJECTS', 'EMAILS_OFFERS', 'EMAILS_SUPPLIERS', 'EMAILS_SPAM_VERDACHT']);
    });

    it('jeder Eintrag gehört zum selben Thema wie seine Kategorie', () => {
        for (const type of GRUPPEN.flatMap(g => g.recentTypes)) {
            const kat = kategorieFuerEintrag({ type, link: '/emails/inbox/1' });
            expect(kat, type).toBeDefined();
            expect(themaVonKategorie(kat!), type).toBe(themaVonEintrag(type));
        }
    });
});

describe('themenMitAnzahl', () => {
    it('leere Themen fallen weg, Reihenfolge bleibt fest, gezählt wird alles Offene', () => {
        const themen = themenMitAnzahl(stand([
            kategorie('TERMINE', 1), kategorie('EMAILS', 2), kategorie('EMAILS_SUPPLIERS', 1234), kategorie('UPDATE', 1, { zuTunCount: 1 }),
        ], [eintrag('TERMIN:1')]));
        expect(themen.map(t => [t.gruppe.id, t.anzahl])).toEqual([['betrieb', 1], ['posteingaenge', 1236], ['termine', 1]]);
    });

    it('zählt ein Thema ohne Kategorien über seine Einträge', () => {
        expect(themenMitAnzahl(stand([], [eintrag('TERMIN:9')])).map(t => [t.gruppe.id, t.anzahl])).toEqual([['termine', 1]]);
    });

    it('stellt Unbekanntes in „Weitere Meldungen“ ans Ende, statt es zu verschlucken', () => {
        const themen = themenMitAnzahl(stand([kategorie('NEUES_THEMA', 2), kategorie('TERMINE', 1)], [eintrag('NEU:1')]));
        expect(themen.map(t => [t.gruppe.label, t.anzahl])).toEqual([['Termine', 1], ['Weitere Meldungen', 2]]);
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

describe('Symbole und Knöpfe je Art', () => {
    it('jede bekannte Art hat ein eigenes Symbol, Unbekanntes die Glocke', () => {
        const unbekannt = iconFuerEintrag('GIBT_ES_NICHT');
        for (const type of GRUPPEN.flatMap(g => g.recentTypes)) expect(iconFuerEintrag(type), type).not.toBe(unbekannt);
        for (const type of GRUPPEN.flatMap(g => g.types)) expect(iconFuerKategorie(type), type).not.toBe(unbekannt);
        expect(iconFuerEintrag('LK_URLAUB')).toBe(Stethoscope);
        expect(iconFuerEintrag('RECHNUNG_NEU_AUFTEILEN')).toBe(Split);
        expect(iconFuerEintrag('SICHERUNG')).not.toBe(iconFuerEintrag('UPDATE'));
    });

    it.each([
        ['AUSGANG_UEBERFAELLIG', 'Rechnung ansehen'], ['VERPASSTER_ANRUF', 'Anruf ansehen'], ['URLAUBSANTRAG', 'Antrag prüfen'],
        ['MONATSABSCHLUSS', 'Monat abschließen'], ['ABWESENHEIT_VORSCHLAG', 'Abwesenheit einstellen'], ['LK_VIER_WOCHEN', 'Eintragen'],
        ['WERKSTOFFZEUGNIS_PRUEFEN', 'Zeugnis prüfen'], ['RECHNUNG_NEU_AUFTEILEN', 'Neu aufteilen'], ['ORGANIGRAMM', 'Organigramm prüfen'],
        ['GIBT_ES_NICHT', 'Ansehen'],
    ])('%s heißt am Knopf „%s“', (type, text) => {
        expect(knopfText(type)).toBe(text);
    });

    it('Wegklicken sagt, was danach passiert', () => {
        expect(wegklickTexte(aufgabe('AUSGANG_UEBERFAELLIG:1'))).toMatchObject({ text: 'Später erinnern', danach: 'Erinnerung in 7 Tagen.' });
        expect(wegklickTexte(aufgabe('VERPASSTER_ANRUF:1', { wegklicken: 'ERLEDIGT' }))).toMatchObject({ text: 'Erledigt', danach: 'Als erledigt markiert.' });
        expect(wegklickTexte(eintrag('TERMIN:1'))).toMatchObject({ text: 'Als gelesen markieren', danach: 'Als gelesen markiert.' });
        expect(wegklickTexte(aufgabe('ABWESENHEIT_VORSCHLAG:1')).text).toBe('Nicht nötig');
    });

    it.each(['SICHERUNG', 'UPDATE'])('%s meldet sich beim nächsten Fehler sofort wieder', type => {
        const satz = 'Kommt beim nächsten Fehler wieder, spätestens in 7 Tagen.';
        expect(wegklickTexte(aufgabe(`${type}:1`))).toEqual({ text: 'Später erinnern', tooltip: satz, danach: satz });
    });
});
