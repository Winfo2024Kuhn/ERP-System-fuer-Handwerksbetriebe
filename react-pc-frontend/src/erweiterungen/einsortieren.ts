import type { NavCategory, NavItem, NavSubgroup } from '../components/layout/navigation';
import { seiteFuer } from './seitenSuche';
import type { Erweiterung, ErweiterungsMenuepunkt } from './typen';

/** Hängt den Eintrag hinten an die Gruppe mit diesem Namen; fehlt sie, kommt sie hinten dazu. */
function mitEintrag(gruppen: NavSubgroup[], label: string, eintrag: NavItem): NavSubgroup[] {
    if (!gruppen.some((gruppe) => gruppe.label === label)) return [...gruppen, { label, items: [eintrag] }];
    return gruppen.map((gruppe) => (gruppe.label === label ? { ...gruppe, items: [...gruppe.items, eintrag] } : gruppe));
}

function mitMenuepunkt(menue: NavCategory[], { kategorie, gruppe, eintrag }: ErweiterungsMenuepunkt): NavCategory[] {
    if (!menue.some((eine) => eine.category === kategorie)) {
        return [...menue, { category: kategorie, subgroups: mitEintrag([], gruppe, eintrag) }];
    }
    return menue.map((eine) => (eine.category === kategorie ? { ...eine, subgroups: mitEintrag(eine.subgroups, gruppe, eintrag) } : eine));
}

/** Menü samt den Einträgen der Erweiterungen. Das übergebene Menü bleibt unverändert. */
export function menueMitErweiterungen(menue: NavCategory[], erweiterungen: Erweiterung[]): NavCategory[] {
    return erweiterungen.flatMap((erweiterung) => erweiterung.menue).reduce(mitMenuepunkt, menue);
}

/** Für die Handy-Leiste, die keine Gruppen kennt: Jede Kategorie ist dort ein Abschnitt unter „Mehr“. */
export function abschnitteMitErweiterungen(abschnitte: NavSubgroup[], erweiterungen: Erweiterung[]): NavSubgroup[] {
    return erweiterungen
        .flatMap((erweiterung) => erweiterung.menue)
        .reduce((bisher, { kategorie, eintrag }) => mitEintrag(bisher, kategorie, eintrag), abschnitte);
}

/** Pfade der Admin-Seiten und alle Menüziele, die auf einer solchen Seite landen (`liste/offen` auf `liste/:art`). */
export function adminPfadeDerErweiterungen(erweiterungen: Erweiterung[]): string[] {
    return erweiterungen.flatMap(({ seiten, menue }) => [
        ...seiten.filter((seite) => seite.nurAdmin).map((seite) => seite.pfad),
        ...menue.map(({ eintrag }) => eintrag.href).filter((href) => seiteFuer(seiten, href)?.nurAdmin),
    ]);
}
