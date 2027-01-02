import { afterEach, describe, it, expect } from 'vitest';
import {
    ALTE_SPEICHER_SCHLUESSEL, enthaeltEmailKategorie, entferneAlteMerker, hatZiel, kategorieFuerEintrag, normalisiere,
    gewaehlterMitarbeiter, ohneEintrag, ohneNeuigkeiten, summaryUrl,
} from './meldungen';
import { eintrag as baueEintrag, kategorie, stand } from './testdaten';

/**
 * Was erledigt ist, merkt sich das Backend pro Benutzer. Die Helfer rechnen nur
 * die optimistische Anzeige bis zur nächsten Server-Antwort aus – sie lesen und
 * schreiben keinen Browser-Speicher mehr.
 */

const eintrag = (id: string, type: string, link: string, title = id) => baueEintrag(id, { type, link, title });

const basis = stand([
    kategorie('EMAILS', 5),
    kategorie('EMAILS_SUPPLIERS', 1),
    kategorie('TERMINE', 2),
    kategorie('URLAUBSANTRAEGE', 1, { zuTunCount: 1 }),
], [
    baueEintrag('URLAUBSANTRAG:7', { link: '/urlaubsantraege?antragId=7', title: 'URLAUB: Max Mustermann', art: 'ZU_TUN', wegklicken: 'SPAETER' }),
    baueEintrag('EMAIL:456', { link: '/emails/inbox/456' }),
    baueEintrag('EMAIL:789', { link: '/emails/suppliers/789' }),
    baueEintrag('TERMIN:123', { link: '/kalender?date=2026-10-11' }),
]);
const [ANTRAG, MAIL, LIEFERANTENMAIL, TERMIN] = basis.recentItems;

describe('normalisiere', () => {
    it('ergänzt fehlende neue Felder, statt sie bis in die Anzeige durchzureichen', () => {
        const alt = { id: 'TERMIN:1', type: 'TERMIN', title: 'Aufmaß', subtitle: '', timestamp: '', link: '/kalender' };
        expect(normalisiere({
            totalCount: 1,
            categories: [{ type: 'TERMINE', label: 'Termine', count: 1, icon: 'X', link: '/kalender' }],
            recentItems: [alt],
        })).toEqual({
            totalCount: 1, zuTunCount: 0, neuigkeitenCount: 1,
            categories: [{ type: 'TERMINE', label: 'Termine', count: 1, zuTunCount: 0, icon: 'X', link: '/kalender' }],
            recentItems: [{ ...alt, art: 'NEUIGKEIT', dringend: false, wegklicken: 'GELESEN' }],
        });
    });

    it.each([[null], [undefined], [{}], [{ totalCount: 0, categories: [], recentItems: [] }], [[]]])('leere Antwort %j ergibt einen leeren Stand', (roh) => {
        expect(normalisiere(roh as never)).toEqual({ totalCount: 0, zuTunCount: 0, neuigkeitenCount: 0, categories: [], recentItems: [] });
    });

    it('lässt vollständige Antworten unverändert', () => {
        expect(normalisiere(basis)).toEqual(basis);
    });

    it('eine Aufgabe ohne Angabe zum Wegklicken wird nur verschoben, nie stillschweigend erledigt', () => {
        const roh = { ...ANTRAG, wegklicken: undefined };
        expect(normalisiere({ ...basis, recentItems: [roh as never] }).recentItems[0].wegklicken).toBe('SPAETER');
    });
});

describe('kategorieFuerEintrag', () => {
    it.each([
        ['inbox', 'EMAILS'],
        ['projects', 'EMAILS_PROJECTS'],
        ['offers', 'EMAILS_OFFERS'],
        ['suppliers', 'EMAILS_SUPPLIERS'],
    ])('E-Mail im Ordner %s gehört zu %s', (ordner, kategorie) => {
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: `/emails/${ordner}/42` })).toBe(kategorie);
    });

    it('E-Mail ohne erkennbaren Ordner oder aus Spam und Newsletter hat keine Kategorie', () => {
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: '/emails' })).toBeUndefined();
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: '/emails/unbekannt/1' })).toBeUndefined();
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: '/emails/spam/1' })).toBeUndefined();
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: '/emails/newsletter/1' })).toBeUndefined();
    });

    it('E-Mail mit Hinweis „Vielleicht Spam“ gehört zu EMAILS_SPAM_VERDACHT', () => {
        expect(kategorieFuerEintrag({ type: 'EMAIL', link: '/emails/inbox/42?verdacht=true' })).toBe('EMAILS_SPAM_VERDACHT');
    });

    it('andere Einträge gehören fest zu ihrer Kategorie', () => {
        expect(kategorieFuerEintrag({ type: 'TERMIN', link: '/kalender' })).toBe('TERMINE');
        expect(kategorieFuerEintrag({ type: 'MONATSABSCHLUSS', link: '/zeitbuchungen' })).toBe('MONATSABSCHLUSS');
        expect(kategorieFuerEintrag({ type: 'VERPASSTER_ANRUF', link: '/telefon/anrufe' })).toBe('VERPASSTE_ANRUFE');
        expect(kategorieFuerEintrag({ type: 'GIBT_ES_NICHT', link: '/' })).toBeUndefined();
    });

    it('Sicherung und Update gehören zu ihren eigenen Kategorien – auch ohne Link', () => {
        expect(kategorieFuerEintrag({ type: 'SICHERUNG', link: '' })).toBe('SICHERUNG');
        expect(kategorieFuerEintrag({ type: 'UPDATE', link: '' })).toBe('UPDATE');
    });
});

describe('summaryUrl', () => {
    afterEach(() => localStorage.removeItem('frontendUserSelection'));

    it('Glocke: ohne alle, ohne Mitarbeiter', () => {
        expect(summaryUrl(false)).toBe('/api/notifications/summary');
    });

    it('Seite: mit alle=true', () => {
        expect(summaryUrl(true)).toBe('/api/notifications/summary?alle=true');
    });

    it('nimmt den gewählten Mitarbeiter mit', () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ mitarbeiterId: 12 }));
        expect(summaryUrl(true)).toBe('/api/notifications/summary?mitarbeiterId=12&alle=true');
        localStorage.setItem('frontendUserSelection', JSON.stringify({ mitarbeiterId: '5' }));
        expect(summaryUrl(false)).toBe('/api/notifications/summary?mitarbeiterId=5');
    });

    it('übergeht kaputte oder unsinnige Mitarbeiter-Angaben', () => {
        for (const wert of ['{kaputt', JSON.stringify({ mitarbeiterId: 0 }), JSON.stringify({ mitarbeiterId: -3 }),
            JSON.stringify({ mitarbeiterId: '1&alle=false' }), JSON.stringify({ mitarbeiterId: true }), 'null']) {
            localStorage.setItem('frontendUserSelection', wert);
            expect(summaryUrl(false)).toBe('/api/notifications/summary');
            expect(gewaehlterMitarbeiter()).toBeNull();
        }
    });
});

describe('hatZiel', () => {
    it('nur Wege innerhalb der Anwendung', () => {
        expect(hatZiel('/kalender?date=2026-10-11')).toBe(true);
        expect(hatZiel('')).toBe(false);
        expect(hatZiel('   ')).toBe(false);
        expect(hatZiel(null)).toBe(false);
        expect(hatZiel(undefined)).toBe(false);
        expect(hatZiel('//fremde-seite.example')).toBe(false);
        expect(hatZiel('https://fremde-seite.example')).toBe(false);
        expect(hatZiel('javascript:alert(1)')).toBe(false);
    });
});

describe('ohneEintrag', () => {
    it('blendet die Neuigkeit aus und senkt nur Zähler ihrer Kategorie und der Neuigkeiten', () => {
        const ergebnis = ohneEintrag(basis, TERMIN);
        expect(ergebnis.recentItems.map(i => i.id)).not.toContain('TERMIN:123');
        expect(ergebnis.categories.find(c => c.type === 'TERMINE')?.count).toBe(1);
        expect(ergebnis.categories.find(c => c.type === 'EMAILS')?.count).toBe(5);
        expect(ergebnis).toMatchObject({ totalCount: 8, zuTunCount: 1, neuigkeitenCount: 7 });
    });

    it('senkt bei einer Aufgabe die Zahl der Aufgaben und lässt die Kategorie bei 0 wegfallen', () => {
        const ergebnis = ohneEintrag(basis, ANTRAG);
        expect(ergebnis).toMatchObject({ totalCount: 8, zuTunCount: 0, neuigkeitenCount: 8 });
        expect(ergebnis.categories.map(c => c.type)).not.toContain('URLAUBSANTRAEGE');
    });

    it('senkt bei E-Mails den Zähler des Ordners aus dem Link', () => {
        expect(ohneEintrag(basis, MAIL).categories.find(c => c.type === 'EMAILS')?.count).toBe(4);
        expect(ohneEintrag(basis, LIEFERANTENMAIL).categories.map(c => c.type)).not.toContain('EMAILS_SUPPLIERS');
    });

    it('senkt den Zähler bei einem Doppelklick nicht zweimal', () => {
        const einmal = ohneEintrag(basis, TERMIN);
        expect(ohneEintrag(einmal, TERMIN)).toBe(einmal);
    });

    it('lässt die Kategorien stehen, wenn keine bestimmbar ist', () => {
        const fremd = eintrag('NEU:1', 'NEU', '/irgendwo');
        const ergebnis = ohneEintrag({ ...basis, recentItems: [...basis.recentItems, fremd] }, fremd);
        expect(ergebnis.recentItems).toHaveLength(4);
        expect(ergebnis.categories).toEqual(basis.categories);
    });
});

describe('ohneNeuigkeiten', () => {
    it('leert nur die Neuigkeiten der Kategorien, Aufgaben derselben Kategorie bleiben', () => {
        const entscheidung = baueEintrag('MEIN_URLAUB_ENTSCHEIDUNG:1');
        const vorschlag = baueEintrag('ABWESENHEIT_VORSCHLAG:1', { art: 'ZU_TUN', wegklicken: 'ERLEDIGT' });
        const gemischt = stand([kategorie('MEIN_URLAUB', 3, { zuTunCount: 1 }), kategorie('EMAILS', 1)], [vorschlag, entscheidung, MAIL]);
        const ergebnis = ohneNeuigkeiten(gemischt, ['MEIN_URLAUB']);
        expect(ergebnis.recentItems.map(i => i.id)).toEqual(['ABWESENHEIT_VORSCHLAG:1', 'EMAIL:456']);
        expect(ergebnis.categories.map(c => [c.type, c.count, c.zuTunCount])).toEqual([['MEIN_URLAUB', 1, 1], ['EMAILS', 1, 0]]);
        expect(ergebnis).toMatchObject({ totalCount: 2, zuTunCount: 1, neuigkeitenCount: 1 });
    });

    it('nimmt Einträge ohne Kategorie über ihre Kennung mit', () => {
        const fremd = eintrag('NEU:1', 'NEU', '/irgendwo');
        expect(ohneNeuigkeiten(stand([], [fremd]), [], ['NEU:1']).recentItems).toEqual([]);
    });
});

describe('enthaeltEmailKategorie', () => {
    it('erkennt E-Mail-Ordner', () => {
        expect(enthaeltEmailKategorie(['TERMINE', 'EMAILS_SUPPLIERS'])).toBe(true);
        expect(enthaeltEmailKategorie(['EMAILS_SPAM_VERDACHT'])).toBe(true);
        // Spam und Newsletter klingeln nicht mehr (#386): keine Mail-Kategorie der Glocke.
        expect(enthaeltEmailKategorie(['EMAILS_SPAM', 'EMAILS_NEWSLETTER'])).toBe(false);
        expect(enthaeltEmailKategorie(['TERMINE', 'URLAUBSANTRAEGE'])).toBe(false);
        expect(enthaeltEmailKategorie([])).toBe(false);
    });
});

describe('entferneAlteMerker', () => {
    it('räumt die alten Browser-Merker weg und lässt anderes stehen', () => {
        localStorage.setItem(ALTE_SPEICHER_SCHLUESSEL.eintraege, '["EMAIL::/emails/inbox/1"]');
        sessionStorage.setItem(ALTE_SPEICHER_SCHLUESSEL.kategorien, '{"EMAILS":5}');
        localStorage.setItem('frontendUserSelection', '{"mitarbeiterId":1}');

        entferneAlteMerker();

        expect(localStorage.getItem(ALTE_SPEICHER_SCHLUESSEL.eintraege)).toBeNull();
        expect(sessionStorage.getItem(ALTE_SPEICHER_SCHLUESSEL.kategorien)).toBeNull();
        expect(localStorage.getItem('frontendUserSelection')).toBe('{"mitarbeiterId":1}');
        localStorage.removeItem('frontendUserSelection');
    });
});
