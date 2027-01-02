import { describe, expect, it, vi } from 'vitest';
import {
    FINANZEN_KATEGORIE, FINANZEN_PFADE, NAVIGATION, ZEITERFASSUNG_KATEGORIE, ZEITERFASSUNG_PFADE, istFinanzenPfad, istZeiterfassungPfad,
} from './navigation';

// Hier geht es um das Menü des Cores, auch wenn beim Bau eines Betriebs Erweiterungen danebenliegen.
vi.mock('../../erweiterungen/gefunden', () => ({ ERWEITERUNGEN: [] }));

describe('Namen der Kategorien und Gruppen', () => {
    // Erweiterungen von Betrieben liegen in anderen Repos und nennen diese Namen wörtlich.
    it('bleiben fest, neue sind erlaubt', () => {
        const versprochen: Record<string, string[]> = {
            'Vorlagen & Stammdaten': ['Dokumente', 'Kontakte', 'Katalog', 'Administration'],
            'Projektmanagement': ['Aufträge', 'Dokumente', 'Planung', 'Einkauf'],
            'Zeiterfassung': ['Übersicht', 'Berichte', 'Einstellungen', 'Abwesenheiten'],
            'Kommunikation': ['E-Mail', 'Telefon', 'Website'],
            'Finanzen & Controlling': ['Buchhaltung', 'Auswertung'],
        };
        const grund = 'Name aus dem Core-Menü fehlt. Er gehört zum Vertrag mit den Erweiterungen: Wer ihn umbenennt, nimmt ihren Menüpunkten den Platz und bei Finanzen und Zeiterfassung den Bereichsschutz. Siehe FRONTEND_UI.md, „Erweiterungen“.';
        for (const [kategorie, gruppen] of Object.entries(versprochen)) {
            const gefunden = NAVIGATION.find((eine) => eine.category === kategorie);
            expect(gefunden, `${kategorie}: ${grund}`).toBeDefined();
            expect(gefunden!.subgroups.map((gruppe) => gruppe.label), `${kategorie}: ${grund}`).toEqual(expect.arrayContaining(gruppen));
        }
        expect([ZEITERFASSUNG_KATEGORIE, FINANZEN_KATEGORIE], grund).toEqual(['Zeiterfassung', 'Finanzen & Controlling']);
    });
});

describe('Reiter „Vorlagen & Stammdaten“', () => {
    const gruppen = NAVIGATION.find((kategorie) => kategorie.category === 'Vorlagen & Stammdaten')!.subgroups;
    const namenIn = (label: string) => gruppen.find((gruppe) => gruppe.label === label)!.items.map((eintrag) => eintrag.name);

    it('zeigt Leistungen & Kategorien unter Dokumente links vor den Textvorlagen und die Firmendokumente zuletzt', () => {
        expect(namenIn('Dokumente')).toEqual(['Leistungen & Kategorien', 'Textvorlagen', 'Stundensätze', 'Firmendokumente']);
        expect(namenIn('Katalog')).toEqual(['Artikel']);
    });

    it('führt Arbeitsgänge unter Administration', () => {
        expect(namenIn('Administration')).toContain('Arbeitsgänge');
    });
});

describe('Zeiterfassungs-Seiten', () => {
    it('stammen aus der Menü-Gruppe „Zeiterfassung“, nur die Urlaubsanträge sind für jeden frei', () => {
        const ausMenue = NAVIGATION
            .find((kategorie) => kategorie.category === ZEITERFASSUNG_KATEGORIE)!
            .subgroups.flatMap((gruppe) => gruppe.items.map((eintrag) => eintrag.href));
        expect(ausMenue).toContain('/urlaubsantraege');
        expect([...ZEITERFASSUNG_PFADE].sort()).toEqual(ausMenue.filter((pfad) => pfad !== '/urlaubsantraege').sort());
        expect(ZEITERFASSUNG_PFADE.size).toBeGreaterThanOrEqual(7);
        expect(istZeiterfassungPfad('/urlaubsantraege')).toBe(false);
    });

    it('erkennt alle Menü-Seiten der Gruppe und ihre Unterseiten', () => {
        for (const pfad of ZEITERFASSUNG_PFADE) {
            expect(istZeiterfassungPfad(pfad)).toBe(true);
            expect(istZeiterfassungPfad(`${pfad}/unterseite`)).toBe(true);
        }
    });

    it('lässt Seiten anderer Bereiche und ähnlich klingende Adressen frei', () => {
        expect(istZeiterfassungPfad('/projekte')).toBe(false);
        expect(istZeiterfassungPfad('/kalender')).toBe(false);
        expect(istZeiterfassungPfad('/telefon/anrufe')).toBe(false);
        expect(istZeiterfassungPfad('/zeitbuchungen-extra')).toBe(false);
        expect(istZeiterfassungPfad('/')).toBe(false);
    });
});

describe('Seiten von „Finanzen & Controlling“', () => {
    it('stammen aus der Menü-Gruppe, dazu die alte Adresse der Belege', () => {
        expect(FINANZEN_KATEGORIE).toBe('Finanzen & Controlling');
        expect([...FINANZEN_PFADE].sort()).toEqual(
            ['/analyse', '/belege', '/belege-kasse', '/kasse', '/kostenstellen', '/miete', '/offeneposten', '/rechnungsuebersicht'],
        );
    });

    it('erkennt die Seiten und Unterseiten, lässt andere frei', () => {
        expect(istFinanzenPfad('/analyse')).toBe(true);
        expect(istFinanzenPfad('/kostenstellen/7')).toBe(true);
        expect(istFinanzenPfad('/analyse-alt')).toBe(false);
        expect(istFinanzenPfad('/stundensatz-rechner')).toBe(false);
        expect(istFinanzenPfad('/projekte')).toBe(false);
    });
});
