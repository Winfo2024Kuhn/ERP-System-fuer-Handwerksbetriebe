import { describe, expect, it } from 'vitest';
import { Hammer, Home } from 'lucide-react';
import type { NavCategory } from '../components/layout/navigation';
import { beispielErweiterung, beispielMenuepunkt } from '../test/beispielErweiterung';
import { adminPfadeDerErweiterungen, menueMitErweiterungen } from './einsortieren';

const MENUE: NavCategory[] = [
    { category: 'Projektmanagement', subgroups: [
        { label: 'Aufträge', items: [{ name: 'Projekte', href: '/projekte', icon: Home }] },
        { label: 'Planung', items: [{ name: 'Kalender', href: '/kalender', icon: Home }] },
    ] },
    { category: 'Kommunikation', subgroups: [{ label: 'Planung', items: [{ name: 'Anrufe', href: '/anrufe', icon: Home }] }] },
];

const mitMenue = (...menue: ReturnType<typeof beispielMenuepunkt>[]) => [beispielErweiterung({ menue })];
const kurz = (menue: NavCategory[]) => menue.map((k) => [k.category, k.subgroups.map((g) => [g.label, g.items.map((e) => e.name)])]);

describe('menueMitErweiterungen', () => {
    it('gibt ohne Erweiterung genau dasselbe Menü zurück', () => {
        expect(menueMitErweiterungen(MENUE, [])).toBe(MENUE);
    });

    it('hängt in einer bestehenden Gruppe hinten an, nur in der genannten Kategorie', () => {
        expect(kurz(menueMitErweiterungen(MENUE, mitMenue(beispielMenuepunkt())))).toEqual([
            ['Projektmanagement', [['Aufträge', ['Projekte']], ['Planung', ['Kalender', 'Werkplanung']]]],
            ['Kommunikation', [['Planung', ['Anrufe']]]],
        ]);
    });

    it('legt eine neue Gruppe hinten in der Kategorie an', () => {
        const [projekt] = menueMitErweiterungen(MENUE, mitMenue(beispielMenuepunkt({ gruppe: 'Werkstatt' })));
        expect(projekt.subgroups.map((g) => g.label)).toEqual(['Aufträge', 'Planung', 'Werkstatt']);
    });

    it('legt eine neue Kategorie hinten an und sammelt weitere Einträge darin', () => {
        const neu = { kategorie: 'Werkstatt', gruppe: 'Maschinen' };
        const menue = menueMitErweiterungen(MENUE, mitMenue(beispielMenuepunkt(neu), beispielMenuepunkt(neu, 'liste', 'Liste')));
        expect(kurz(menue).slice(2)).toEqual([['Werkstatt', [['Maschinen', ['Werkplanung', 'Liste']]]]]);
    });

    it('verändert das Ausgangsmenü nicht', () => {
        const vorher = kurz(MENUE);
        menueMitErweiterungen(MENUE, mitMenue(beispielMenuepunkt(), beispielMenuepunkt({ gruppe: 'Neu' })));
        expect(kurz(MENUE)).toEqual(vorher);
    });
});

describe('adminPfadeDerErweiterungen', () => {
    const seite = () => null;

    it('nennt nur Seiten mit nurAdmin', () => {
        expect(adminPfadeDerErweiterungen([beispielErweiterung({ seiten: [
            { pfad: '/erweiterungen/beispiel/planung', seite },
            { pfad: '/erweiterungen/beispiel/zahlen', seite, nurAdmin: true },
        ] })])).toEqual(['/erweiterungen/beispiel/zahlen']);
    });

    it('nimmt auch Menüziele auf, die auf einer Admin-Seite mit Parameter landen', () => {
        const pfade = adminPfadeDerErweiterungen([beispielErweiterung({
            seiten: [
                { pfad: '/erweiterungen/beispiel/liste/:art', seite, nurAdmin: true },
                { pfad: '/erweiterungen/beispiel/liste/frei', seite },
            ],
            menue: ['offen', 'frei'].map((art) => ({ kategorie: 'A', gruppe: 'B', eintrag: { name: art, href: `/erweiterungen/beispiel/liste/${art}`, icon: Hammer } })),
        })]);
        expect(pfade).toContain('/erweiterungen/beispiel/liste/offen');
        expect(pfade).not.toContain('/erweiterungen/beispiel/liste/frei');
    });
});
