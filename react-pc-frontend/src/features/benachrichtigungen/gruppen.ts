import type { ComponentType } from 'react';
import {
    AlertTriangle, Bell, Briefcase, Building2, CalendarCheck, CalendarClock, CheckCircle2, Clock, FileBadge, FileText,
    Globe, HardDrive, Inbox, Landmark, Mail, Network, Package, Phone, PhoneMissed, Plane, RefreshCw, Split, Stethoscope, Truck, Undo2, Users, Voicemail,
    Wallet,
} from 'lucide-react';
import type { CategoryDto, NotificationSummary, RecentItemDto } from '../../components/layout/notification-helpers';
import { kategorieFuerEintrag } from '../../components/layout/notification-helpers';

/**
 * Themen der Seite „Benachrichtigungen“: welche Kategorien und Einträge
 * zusammengehören, in welcher Reihenfolge sie stehen und wie sie aussehen.
 * Reine Daten und Funktionen ohne JSX, damit sie ohne Seiten-Mount testbar sind.
 */

type IconKomponente = ComponentType<{ className?: string; 'aria-hidden'?: boolean | 'true' | 'false' }>;

export interface BenachrichtigungsGruppe {
    /** Steht in der Adresse (`?thema=<id>`) – nicht umbenennen, sonst brechen Links. */
    id: string;
    label: string;
    icon: IconKomponente;
    accentText: string;
    accentBg: string;
    /** Kategorie-Typen (CategoryDto.type) dieser Gruppe. */
    types: string[];
    /** Eintrags-Typen (RecentItemDto.type) dieser Gruppe. */
    recentTypes: string[];
}

/** id der Gruppe „Sicherung & Updates“ – wird auf der Seite besonders hervorgehoben. */
export const GRUPPE_BETRIEB = 'betrieb';

/** id der Sammelgruppe für Meldungen, die (noch) keinem Thema zugeordnet sind. */
export const GRUPPE_SONSTIGES = 'sonstiges';

// Reihenfolge bestimmt die Anzeige: Was den ganzen Betrieb betrifft
// (Datensicherung, Update), steht ganz oben, danach der eigene Urlaub und Webseiten-Anfragen.
export const GRUPPEN: BenachrichtigungsGruppe[] = [
    {
        // Nur Admins bekommen diese Meldungen vom Server. Sie erscheinen nur,
        // wenn die nächtliche Sicherung oder das Update gescheitert ist.
        id: GRUPPE_BETRIEB,
        label: 'Sicherung & Updates',
        icon: HardDrive,
        accentText: 'text-red-700',
        accentBg: 'bg-red-50',
        types: ['SICHERUNG', 'UPDATE'],
        recentTypes: ['SICHERUNG', 'UPDATE'],
    },
    {
        // Nur die eigenen Anträge: der Vorschlag, eine automatische Antwort
        // einzustellen, und was die Admins entschieden haben.
        id: 'mein-urlaub',
        label: 'Meine Anträge',
        icon: Plane,
        accentText: 'text-emerald-700',
        accentBg: 'bg-emerald-50',
        types: ['MEIN_URLAUB'],
        recentTypes: ['ABWESENHEIT_VORSCHLAG', 'MEIN_URLAUB_ENTSCHEIDUNG'],
    },
    {
        id: 'webseite',
        label: 'Neu von der Webseite',
        icon: Globe,
        accentText: 'text-rose-700',
        accentBg: 'bg-rose-100',
        types: ['ANFRAGEN_WEBSEITE'],
        recentTypes: ['ANFRAGE_WEBSEITE'],
    },
    {
        // Wer angerufen hat, wartet meist auf einen Rückruf. Nur für Benutzer
        // mit dem Telefon-Recht befüllt.
        id: 'telefon',
        label: 'Telefon',
        icon: Phone,
        accentText: 'text-sky-700',
        accentBg: 'bg-sky-50',
        types: ['SPRACHNACHRICHTEN', 'VERPASSTE_ANRUFE'],
        recentTypes: ['SPRACHNACHRICHT', 'VERPASSTER_ANRUF'],
    },
    {
        // Hier steht geschätzte statt gestempelter Arbeitszeit in den
        // Zeitkonten – oder eine Handy-Buchung hat einen Büro-Eintrag gekürzt
        // (Überschneidung). Das muss auffallen, bevor der Monat abgerechnet wird.
        id: 'zeiterfassung',
        label: 'Zeiten prüfen',
        icon: Clock,
        accentText: 'text-amber-700',
        accentBg: 'bg-amber-100',
        types: ['ZEITEN_AUTO_BEENDET', 'ZEITEN_UEBERSCHNEIDUNG', 'MONATSABSCHLUSS'],
        recentTypes: ['ZEIT_AUTO_BEENDET', 'ZEIT_UEBERSCHNEIDUNG', 'MONATSABSCHLUSS'],
    },
    {
        id: 'posteingaenge',
        label: 'Posteingänge',
        icon: Inbox,
        accentText: 'text-blue-600',
        accentBg: 'bg-blue-50',
        // Spam und Newsletter klingeln nie (#386); der Server kennt die Kategorien nicht mehr.
        // „Vielleicht Spam“ (#387) klingelt: Da muss jemand entscheiden. Link: /emails/inbox?verdacht=true.
        types: ['EMAILS', 'EMAILS_PROJECTS', 'EMAILS_OFFERS', 'EMAILS_SUPPLIERS', 'EMAILS_SPAM_VERDACHT'],
        recentTypes: ['EMAIL'],
    },
    {
        id: 'geschaeft',
        label: 'Geschäft',
        icon: Briefcase,
        accentText: 'text-emerald-600',
        accentBg: 'bg-emerald-50',
        types: ['FREIGABEN_ANGENOMMEN', 'BAUTAGEBUCH'],
        recentTypes: ['FREIGABE_ANGENOMMEN', 'BAUTAGEBUCH'],
    },
    {
        id: 'finanzen',
        label: 'Finanzen',
        icon: Wallet,
        accentText: 'text-orange-600',
        accentBg: 'bg-orange-50',
        // EHEGATTENGEHALT_FEHLT: ein Monat ohne Ehegattengehalt-Buchung – das
        // Finanzamt erkennt das Gehalt nur an, wenn es jeden Monat gezahlt wird.
        // BANKVERBINDUNG_NEU: neue IBAN von einer Rechnung, vor dem Überweisen telefonisch prüfen.
        types: ['EINGANG_FAELLIG', 'AUSGANG_UEBERFAELLIG', 'RECHNUNGEN', 'EHEGATTENGEHALT_FEHLT', 'BANKVERBINDUNG_NEU'],
        recentTypes: ['EINGANG_FAELLIG', 'AUSGANG_UEBERFAELLIG', 'RECHNUNG', 'EHEGATTENGEHALT_FEHLT', 'BANKVERBINDUNG_NEU'],
    },
    {
        id: 'termine',
        label: 'Termine',
        icon: CalendarClock,
        accentText: 'text-rose-600',
        accentBg: 'bg-rose-50',
        types: ['TERMINE'],
        recentTypes: ['TERMIN'],
    },
    {
        id: 'personal',
        label: 'Personal',
        icon: Users,
        accentText: 'text-emerald-600',
        accentBg: 'bg-emerald-50',
        types: ['URLAUBSANTRAEGE', 'LANGE_KRANKHEIT', 'ORGANIGRAMM'],
        recentTypes: ['URLAUBSANTRAG', 'URLAUBSANTRAG_RUECKZUG', 'LK_VIER_WOCHEN', 'LK_LOHNFORTZAHLUNG_ENDET', 'LK_UMSTELLEN', 'LK_URLAUB', 'LK_GESPRAECH', 'ORGANIGRAMM'],
    },
    {
        id: 'lieferanten',
        label: 'Lieferanten',
        icon: Building2,
        accentText: 'text-cyan-600',
        accentBg: 'bg-cyan-50',
        // WERKSTOFFZEUGNISSE_PRUEFEN: konnte nicht gelesen oder aufgeteilt werden, das geht dann von Hand.
        // RECHNUNGEN_NEU_AUFTEILEN: neu ausgelesen, und nicht jede Position war sicher wiederzuerkennen.
        types: ['LIEFERSCHEINE', 'REKLAMATIONEN', 'WERKSTOFFZEUGNISSE_PRUEFEN', 'RECHNUNGEN_NEU_AUFTEILEN'],
        recentTypes: ['LIEFERSCHEIN', 'REKLAMATION', 'WERKSTOFFZEUGNIS_PRUEFEN', 'RECHNUNG_NEU_AUFTEILEN'],
    },
];

/**
 * Sammelgruppe am Ende: Liefert der Server einen Typ, den die Seite noch nicht
 * kennt, steht er hier – sonst zählte die Glocke Meldungen, die nirgends zu
 * sehen sind.
 */
const SONSTIGES: Omit<BenachrichtigungsGruppe, 'types' | 'recentTypes'> = {
    id: GRUPPE_SONSTIGES,
    label: 'Weitere Meldungen',
    icon: Bell,
    accentText: 'text-slate-600',
    accentBg: 'bg-slate-100',
};

export const EINTRAG_FARBEN: Record<string, string> = {
    SICHERUNG: 'text-red-600',
    UPDATE: 'text-red-600',
    EMAIL: 'text-blue-500',
    URLAUBSANTRAG: 'text-emerald-500',
    URLAUBSANTRAG_RUECKZUG: 'text-amber-600',
    LK_VIER_WOCHEN: 'text-amber-600',
    LK_LOHNFORTZAHLUNG_ENDET: 'text-amber-600',
    LK_UMSTELLEN: 'text-amber-600',
    LK_URLAUB: 'text-amber-600',
    LK_GESPRAECH: 'text-amber-600',
    ABWESENHEIT_VORSCHLAG: 'text-emerald-600',
    MEIN_URLAUB_ENTSCHEIDUNG: 'text-emerald-600',
    BAUTAGEBUCH: 'text-amber-500',
    EINGANG_FAELLIG: 'text-orange-500',
    AUSGANG_UEBERFAELLIG: 'text-red-500',
    RECHNUNG: 'text-violet-500',
    TERMIN: 'text-rose-500',
    LIEFERSCHEIN: 'text-cyan-500',
    REKLAMATION: 'text-pink-500',
    WERKSTOFFZEUGNIS_PRUEFEN: 'text-amber-600',
    RECHNUNG_NEU_AUFTEILEN: 'text-amber-600',
    FREIGABE_ANGENOMMEN: 'text-emerald-500',
    ANFRAGE_WEBSEITE: 'text-rose-600',
    ZEIT_AUTO_BEENDET: 'text-amber-600',
    ZEIT_UEBERSCHNEIDUNG: 'text-amber-600',
    MONATSABSCHLUSS: 'text-rose-600',
    SPRACHNACHRICHT: 'text-amber-600',
    VERPASSTER_ANRUF: 'text-red-600',
    EHEGATTENGEHALT_FEHLT: 'text-amber-600',
    BANKVERBINDUNG_NEU: 'text-amber-600',
    ORGANIGRAMM: 'text-amber-600',
};

export const EINTRAG_ICONS: Record<string, IconKomponente> = {
    SICHERUNG: HardDrive,
    UPDATE: RefreshCw,
    EMAIL: Mail,
    URLAUBSANTRAG: Plane,
    URLAUBSANTRAG_RUECKZUG: Undo2,
    LK_VIER_WOCHEN: Stethoscope,
    LK_LOHNFORTZAHLUNG_ENDET: Stethoscope,
    LK_UMSTELLEN: Stethoscope,
    LK_URLAUB: Stethoscope,
    LK_GESPRAECH: Stethoscope,
    ABWESENHEIT_VORSCHLAG: Plane,
    MEIN_URLAUB_ENTSCHEIDUNG: Plane,
    BAUTAGEBUCH: FileText,
    EINGANG_FAELLIG: AlertTriangle,
    AUSGANG_UEBERFAELLIG: AlertTriangle,
    RECHNUNG: Truck,
    TERMIN: CalendarClock,
    LIEFERSCHEIN: Package,
    REKLAMATION: AlertTriangle,
    WERKSTOFFZEUGNIS_PRUEFEN: FileBadge,
    RECHNUNG_NEU_AUFTEILEN: Split,
    FREIGABE_ANGENOMMEN: CheckCircle2,
    ANFRAGE_WEBSEITE: Globe,
    ZEIT_AUTO_BEENDET: Clock,
    ZEIT_UEBERSCHNEIDUNG: CalendarClock,
    MONATSABSCHLUSS: CalendarCheck,
    SPRACHNACHRICHT: Voicemail,
    VERPASSTER_ANRUF: PhoneMissed,
    EHEGATTENGEHALT_FEHLT: Wallet,
    BANKVERBINDUNG_NEU: Landmark,
    ORGANIGRAMM: Network,
};

/** Meldung, bei der es etwas Bestimmtes zu tun gibt: Der Knopf nennt es, statt nur „Öffnen“ zu heißen. */
export interface EintragAktion {
    text: string;
    /** Beschriftung zum Wegklicken, wenn „Erledigt“ hier falsch klänge. */
    wegklicken: string;
    /** Klick markiert nicht als erledigt: Der Server nimmt die Meldung selbst weg, sobald es getan ist. */
    bleibtBeimOeffnen: boolean;
}

export const EINTRAG_AKTIONEN: Partial<Record<string, EintragAktion>> = {
    ABWESENHEIT_VORSCHLAG: { text: 'Abwesenheit einstellen', wegklicken: 'Nicht nötig', bleibtBeimOeffnen: true },
    LK_VIER_WOCHEN: { text: 'Eintragen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    LK_UMSTELLEN: { text: 'Umstellen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    LK_URLAUB: { text: 'Urlaub prüfen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    LK_GESPRAECH: { text: 'Gespräch vermerken', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    // Verschwindet, sobald das Zeugnis von Hand aufgeteilt oder ergänzt ist.
    WERKSTOFFZEUGNIS_PRUEFEN: { text: 'Zeugnis prüfen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    // Verschwindet, sobald die Aufteilung gespeichert ist.
    RECHNUNG_NEU_AUFTEILEN: { text: 'Neu aufteilen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
    // Verschwindet, sobald das Organigramm gespeichert ist.
    ORGANIGRAMM: { text: 'Organigramm prüfen', wegklicken: 'Ausblenden', bleibtBeimOeffnen: true },
};

/** Eine Kategorie, von der der Server mehr meldet, als er Einträge mitschickt. */
export interface Rest {
    kategorie: CategoryDto;
    /** So viele Einträge der Kategorie stehen in der Liste. */
    angezeigt: number;
    /** So viele fehlen in der Liste (count − angezeigt). */
    weitere: number;
}

export interface GefuellteGruppe {
    gruppe: BenachrichtigungsGruppe;
    kategorien: CategoryDto[];
    eintraege: RecentItemDto[];
    /** Summe der Zähler aller Kategorien – das, was offen ist, nicht nur das Mitgeschickte. */
    anzahl: number;
    /** Kategorien mit mehr offenen Meldungen als mitgeschickten Einträgen. */
    reste: Rest[];
}

function restAus(kategorien: CategoryDto[], eintraege: RecentItemDto[]): Rest[] {
    return kategorien
        .map(kategorie => {
            const angezeigt = eintraege.filter(e => kategorieFuerEintrag(e) === kategorie.type).length;
            return { kategorie, angezeigt, weitere: kategorie.count - angezeigt };
        })
        .filter(r => r.weitere > 0);
}

function fuelle(gruppe: BenachrichtigungsGruppe, kategorien: CategoryDto[], eintraege: RecentItemDto[]): GefuellteGruppe {
    // Ohne Kategorie-Zähler zählt die Gruppe ihre Einträge.
    const anzahl = kategorien.length > 0 ? kategorien.reduce((summe, k) => summe + k.count, 0) : eintraege.length;
    return { gruppe, kategorien, eintraege, anzahl, reste: restAus(kategorien, eintraege) };
}

/**
 * Sortiert die Antwort des Servers in die Themen. Themen ohne Daten fallen
 * weg; unbekannte Typen landen in „Weitere Meldungen“ ganz am Ende.
 */
export function gruppiere(summary: NotificationSummary): GefuellteGruppe[] {
    const bekannteKategorien = new Set(GRUPPEN.flatMap(g => g.types));
    const bekannteEintraege = new Set(GRUPPEN.flatMap(g => g.recentTypes));

    const ergebnis = GRUPPEN
        .map(gruppe => fuelle(
            gruppe,
            summary.categories.filter(c => gruppe.types.includes(c.type)),
            summary.recentItems.filter(i => gruppe.recentTypes.includes(i.type)),
        ))
        .filter(g => g.kategorien.length > 0 || g.eintraege.length > 0);

    const fremdeKategorien = summary.categories.filter(c => !bekannteKategorien.has(c.type));
    const fremdeEintraege = summary.recentItems.filter(i => !bekannteEintraege.has(i.type));
    if (fremdeKategorien.length > 0 || fremdeEintraege.length > 0) {
        ergebnis.push(fuelle(
            {
                ...SONSTIGES,
                types: fremdeKategorien.map(c => c.type),
                recentTypes: [...new Set(fremdeEintraege.map(i => i.type))],
            },
            fremdeKategorien,
            fremdeEintraege,
        ));
    }
    return ergebnis;
}

/** Bekanntes Thema aus der Adresse, sonst `null` (= alle Themen). */
export function themaAusAdresse(wert: string | null): string | null {
    if (!wert) return null;
    return wert === GRUPPE_SONSTIGES || GRUPPEN.some(g => g.id === wert) ? wert : null;
}

/** Anzeige-Infos eines Themas, auch wenn es gerade keine Daten hat. */
export function gruppeZuId(id: string): Pick<BenachrichtigungsGruppe, 'id' | 'label' | 'icon' | 'accentText' | 'accentBg'> | undefined {
    if (id === GRUPPE_SONSTIGES) return SONSTIGES;
    return GRUPPEN.find(g => g.id === id);
}
