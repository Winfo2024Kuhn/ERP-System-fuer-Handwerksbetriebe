import { BarChart3, Briefcase, Building2, Calendar, CalendarDays, Clock, Coins, Euro, FileChartColumn, FileCheck, FileJson, FileText, FolderOpen, Globe, Home, Layers, List, Mail, MailPlus, Package, Phone, Plane, Receipt, Settings, Settings2, ShoppingCart, Stethoscope, Truck, User, Voicemail, Wallet } from 'lucide-react';
import type { ComponentType } from 'react';
import { adminPfadeDerErweiterungen, menueMitErweiterungen } from '../../erweiterungen/einsortieren';
import { ERWEITERUNGEN } from '../../erweiterungen/gefunden';
import { BESTELLBEDARF_PFAD } from '../../lib/freigaben';

/**
 * Ein Menüpunkt. Gehört zum Vertrag mit den Erweiterungen (`erweiterungen/typen.ts`), die in anderen Repos liegen:
 * nur freiwillige Felder ergänzen, nie etwas umbenennen oder entfernen.
 */
export interface NavItem {
    name: string;
    href: string;
    icon: ComponentType<{ className?: string }>;
}

export interface NavSubgroup {
    label: string;
    items: NavItem[];
}

export interface NavCategory {
    category: string;
    subgroups: NavSubgroup[];
}

/**
 * Das Menü des Cores. Die Namen der Kategorien und Gruppen sind Teil des Vertrags: Erweiterungen nennen sie wörtlich.
 * Wer einen umbenennt, nimmt ihren Menüpunkten den Platz und in „Finanzen & Controlling“ und „Zeiterfassung“ auch
 * den Bereichsschutz. `navigation.test.ts` hält die Namen fest.
 */
const CORE_MENUE: NavCategory[] = [
    {
        category: 'Vorlagen & Stammdaten',
        subgroups: [
            {
                label: 'Dokumente',
                items: [
                    { name: 'Leistungen & Kategorien', href: '/leistungen', icon: Layers },
                    { name: 'Textvorlagen', href: '/textbausteine', icon: FileText },
                    { name: 'Stundensätze', href: '/arbeitszeitarten', icon: Clock },
                    { name: 'Firmendokumente', href: '/firmendokumente', icon: FolderOpen },
                ]
            },
            {
                label: 'Kontakte',
                items: [
                    { name: 'Kunden', href: '/kunden', icon: User },
                    { name: 'Mitarbeiter', href: '/mitarbeiter', icon: User },
                    { name: 'Lieferanten', href: '/lieferanten', icon: Truck },
                ]
            },
            {
                label: 'Katalog',
                items: [
                    { name: 'Artikel', href: '/artikel', icon: Package },
                ]
            },
            {
                label: 'Administration',
                items: [
                    { name: 'Firma', href: '/firma', icon: Building2 },
                    { name: 'Formularwesen', href: '/formulare', icon: FileJson },
                    { name: 'Arbeitsgänge', href: '/arbeitsgaenge', icon: Clock },
                    { name: 'Einstellungen', href: '/einstellungen', icon: Settings },
                ]
            }
        ]
    },
    {
        category: 'Projektmanagement',
        subgroups: [
            {
                label: 'Aufträge',
                items: [
                    { name: 'Projekte', href: '/projekte', icon: Briefcase },
                    { name: 'Anfragen', href: '/anfragen', icon: FileCheck },
                ]
            },
            {
                label: 'Dokumente',
                items: [
                    { name: 'Dokumente', href: '/dokumentuebersicht', icon: FileText },
                ]
            },
            {
                label: 'Planung',
                items: [
                    { name: 'Kalender', href: '/kalender', icon: Calendar },
                ]
            },
            {
                label: 'Einkauf',
                items: [
                    { name: 'Bestellungen', href: '/bestellungen', icon: ShoppingCart },
                    { name: 'Bedarf', href: BESTELLBEDARF_PFAD, icon: List },
                ]
            }
        ]
    },
    {
        category: 'Zeiterfassung',
        subgroups: [
            {
                label: 'Übersicht',
                items: [
                    { name: 'Kalender', href: '/zeitbuchungen', icon: Calendar },
                    { name: 'Monatsabschluss', href: '/monatsabschluss', icon: FileCheck },
                ]
            },
            {
                label: 'Berichte',
                items: [
                    { name: 'Auswertung', href: '/auswertung', icon: BarChart3 },
                    { name: 'Report Centre', href: '/report-centre', icon: FileChartColumn },
                ]
            },
            {
                label: 'Einstellungen',
                items: [
                    { name: 'Zeitkonten', href: '/zeitkonten', icon: Clock },
                    { name: 'Feiertage', href: '/feiertage', icon: CalendarDays },
                ]
            },
            {
                label: 'Abwesenheiten',
                items: [
                    { name: 'Urlaubsanträge', href: '/urlaubsantraege', icon: Plane },
                    { name: 'Lange Krankheit', href: '/langzeitkrankmeldungen', icon: Stethoscope },
                ]
            }
        ]
    },
    {
        category: 'Kommunikation',
        subgroups: [
            {
                label: 'E-Mail',
                items: [
                    { name: 'E-Mail Center', href: '/emails/inbox', icon: Mail },
                    { name: 'Mailtexte für Dokumente', href: '/email-textvorlagen', icon: MailPlus },
                    { name: 'E-Mail-Einstellungen', href: '/email-einstellungen', icon: Settings2 },
                ]
            },
            {
                label: 'Telefon',
                items: [
                    { name: 'Anrufe', href: '/telefon/anrufe', icon: Phone },
                    { name: 'Anrufbeantworter', href: '/telefon/anrufbeantworter', icon: Voicemail },
                ]
            },
            {
                label: 'Website',
                items: [
                    { name: 'Neuigkeiten', href: '/website', icon: Globe },
                ]
            }
        ]
    },
    {
        category: 'Finanzen & Controlling',
        subgroups: [
            {
                label: 'Buchhaltung',
                items: [
                    { name: 'Offene Posten', href: '/offeneposten', icon: Euro },
                    { name: 'Rechnungen', href: '/rechnungsuebersicht', icon: FileText },
                    { name: 'Kasse', href: '/kasse', icon: Coins },
                    { name: 'Belege', href: '/belege', icon: Receipt },
                    { name: 'Mietabrechnung', href: '/miete', icon: Home },
                ]
            },
            {
                label: 'Auswertung',
                items: [
                    { name: 'Erfolgsanalyse', href: '/analyse', icon: BarChart3 },
                    { name: 'Kostenstellen', href: '/kostenstellen', icon: Wallet },
                ]
            }
        ]
    }
];

/** Das ganze Menü. Erweiterungen kommen hier dazu, vor den Pfadlisten unten: So erben sie den Schutz ihrer Kategorie. */
export const NAVIGATION: NavCategory[] = menueMitErweiterungen(CORE_MENUE, ERWEITERUNGEN);

/** Alle Seiten einer Menü-Gruppe – direkt aus dem Menü abgeleitet, damit Menü und Seitenschutz nie auseinanderlaufen. */
function pfadeDerKategorie(name: string): ReadonlySet<string> {
    return new Set(
        NAVIGATION
            .filter((kategorie) => kategorie.category === name)
            .flatMap((kategorie) => kategorie.subgroups.flatMap((untergruppe) => untergruppe.items.map((eintrag) => eintrag.href))),
    );
}

/** Ist `pfad` diese Seite oder eine Unterseite davon? `/planung` gehört nicht zu `/plan`. */
export function liegtUnter(seite: string, pfad: string): boolean {
    return pfad === seite || pfad.startsWith(`${seite}/`);
}

/** Gehört `pfad` (oder eine Unterseite davon) zu einer der `seiten`? */
function liegtIn(seiten: ReadonlySet<string>, pfad: string): boolean {
    for (const seite of seiten) {
        if (liegtUnter(seite, pfad)) return true;
    }
    return false;
}

/** Seiten, die nur Admins im Menü sehen; gilt für die Menüleiste und die Handy-Leiste. Die Routen sperrt `RequireAdmin`. */
export const NUR_ADMIN_PFADE: ReadonlySet<string> = new Set([
    '/firma', '/formulare', '/einstellungen', '/benutzer', '/website', '/arbeitsgaenge',
    '/monatsabschluss', '/report-centre', '/zeitkonten', '/feiertage', '/langzeitkrankmeldungen',
    ...adminPfadeDerErweiterungen(ERWEITERUNGEN),
]);

/** Name der Menü-Gruppe, deren Seiten bis auf die Urlaubsanträge das Abteilungs-Recht „Zeiterfassung im Menü sehen“ brauchen. */
export const ZEITERFASSUNG_KATEGORIE = 'Zeiterfassung';

/** Steht in der Gruppe, ist aber für jeden da: Hier beantragt man den eigenen Urlaub. */
const URLAUBSANTRAEGE_PFAD = '/urlaubsantraege';

/** Alle Seiten dieser Gruppe, die das Recht brauchen. */
export const ZEITERFASSUNG_PFADE: ReadonlySet<string> = new Set([...pfadeDerKategorie(ZEITERFASSUNG_KATEGORIE)].filter((pfad) => pfad !== URLAUBSANTRAEGE_PFAD));

/** Braucht dieser Pfad (oder eine Unterseite davon) das Recht „Zeiterfassung im Menü sehen“? */
export function istZeiterfassungPfad(pfad: string): boolean {
    return liegtIn(ZEITERFASSUNG_PFADE, pfad);
}

/** Name der Menü-Gruppe, die nur mit dem Abteilungs-Recht „Darf „Finanzen & Controlling“ sehen“ erscheint. */
export const FINANZEN_KATEGORIE = 'Finanzen & Controlling';

/** Bis Dezember 2026 eine gemeinsame Seite; die Adresse leitet nur noch weiter (Lesezeichen, alte Links). */
export const ALTE_BELEGE_ADRESSE = '/belege-kasse';

/** Alle Seiten dieser Gruppe (Offene Posten, Rechnungen, Kasse, Belege, Mietabrechnung, Erfolgsanalyse, Kostenstellen). */
export const FINANZEN_PFADE: ReadonlySet<string> = new Set([...pfadeDerKategorie(FINANZEN_KATEGORIE), ALTE_BELEGE_ADRESSE]);

/** Gehört dieser Pfad (oder eine Unterseite davon) zu „Finanzen & Controlling“? */
export function istFinanzenPfad(pfad: string): boolean {
    return liegtIn(FINANZEN_PFADE, pfad);
}
