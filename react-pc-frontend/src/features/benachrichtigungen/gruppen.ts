import { Bell, Briefcase, Building2, CalendarClock, Clock, Globe, HardDrive, Inbox, Phone, Plane, Users, Wallet } from 'lucide-react';
import type { IconKomponente } from './eintragArten';
import type { NotificationSummary } from './meldungen';

/**
 * Themen der Seite „Benachrichtigungen“: welche Kategorien und Einträge
 * zusammengehören, in welcher Reihenfolge sie stehen und wie sie aussehen.
 * Reine Daten und Funktionen ohne JSX, damit sie ohne Seiten-Mount testbar sind.
 */

export interface BenachrichtigungsGruppe {
    /** Steht in der Adresse (`?thema=<id>`) – nicht umbenennen, sonst brechen Links. */
    id: string;
    label: string;
    icon: IconKomponente;
    /** Kategorie-Typen (CategoryDto.type) dieser Gruppe. */
    types: string[];
    /** Eintrags-Typen (RecentItemDto.type) dieser Gruppe. */
    recentTypes: string[];
}

/** id der Sammelgruppe für Meldungen, die (noch) keinem Thema zugeordnet sind. */
const GRUPPE_SONSTIGES = 'sonstiges';

// Reihenfolge bestimmt die Anzeige: Was den ganzen Betrieb betrifft
// (Datensicherung, Update), steht ganz oben, danach der eigene Urlaub und Webseiten-Anfragen.
export const GRUPPEN: BenachrichtigungsGruppe[] = [
    {
        // Nur Admins bekommen diese Meldungen vom Server. Sie erscheinen nur,
        // wenn die nächtliche Sicherung oder das Update gescheitert ist.
        id: 'betrieb',
        label: 'Sicherung & Updates',
        icon: HardDrive,
        types: ['SICHERUNG', 'UPDATE'],
        recentTypes: ['SICHERUNG', 'UPDATE'],
    },
    {
        // Nur die eigenen Anträge: der Vorschlag, eine automatische Antwort
        // einzustellen, und was die Admins entschieden haben.
        id: 'mein-urlaub',
        label: 'Meine Anträge',
        icon: Plane,
        types: ['MEIN_URLAUB'],
        recentTypes: ['ABWESENHEIT_VORSCHLAG', 'MEIN_URLAUB_ENTSCHEIDUNG'],
    },
    {
        id: 'webseite',
        label: 'Neu von der Webseite',
        icon: Globe,
        types: ['ANFRAGEN_WEBSEITE'],
        recentTypes: ['ANFRAGE_WEBSEITE'],
    },
    {
        // Wer angerufen hat, wartet meist auf einen Rückruf. Nur für Benutzer
        // mit dem Telefon-Recht befüllt.
        id: 'telefon',
        label: 'Telefon',
        icon: Phone,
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
        types: ['ZEITEN_AUTO_BEENDET', 'ZEITEN_UEBERSCHNEIDUNG', 'MONATSABSCHLUSS'],
        recentTypes: ['ZEIT_AUTO_BEENDET', 'ZEIT_UEBERSCHNEIDUNG', 'MONATSABSCHLUSS'],
    },
    {
        id: 'posteingaenge',
        label: 'Posteingänge',
        icon: Inbox,
        // Spam und Newsletter klingeln nie (#386); der Server kennt die Kategorien nicht mehr.
        // „Vielleicht Spam“ (#387) klingelt: Da muss jemand entscheiden. Link: /emails/inbox?verdacht=true.
        types: ['EMAILS', 'EMAILS_PROJECTS', 'EMAILS_OFFERS', 'EMAILS_SUPPLIERS', 'EMAILS_SPAM_VERDACHT'],
        recentTypes: ['EMAIL'],
    },
    {
        id: 'geschaeft',
        label: 'Geschäft',
        icon: Briefcase,
        types: ['FREIGABEN_ANGENOMMEN', 'BAUTAGEBUCH'],
        recentTypes: ['FREIGABE_ANGENOMMEN', 'BAUTAGEBUCH'],
    },
    {
        id: 'finanzen',
        label: 'Finanzen',
        icon: Wallet,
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
        types: ['TERMINE'],
        recentTypes: ['TERMIN'],
    },
    {
        id: 'personal',
        label: 'Personal',
        icon: Users,
        types: ['URLAUBSANTRAEGE', 'LANGE_KRANKHEIT', 'ORGANIGRAMM'],
        recentTypes: ['URLAUBSANTRAG', 'URLAUBSANTRAG_RUECKZUG', 'LK_VIER_WOCHEN', 'LK_LOHNFORTZAHLUNG_ENDET', 'LK_UMSTELLEN', 'LK_URLAUB', 'LK_GESPRAECH', 'ORGANIGRAMM'],
    },
    {
        id: 'lieferanten',
        label: 'Lieferanten',
        icon: Building2,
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
const SONSTIGES: BenachrichtigungsGruppe = {
    id: GRUPPE_SONSTIGES, label: 'Weitere Meldungen', icon: Bell, types: [], recentTypes: [],
};

/** id des Themas, zu dem eine Kategorie gehört. */
export function themaVonKategorie(type: string): string {
    return GRUPPEN.find(g => g.types.includes(type))?.id ?? GRUPPE_SONSTIGES;
}

/** id des Themas, zu dem ein Eintrag gehört. */
export function themaVonEintrag(type: string): string {
    return GRUPPEN.find(g => g.recentTypes.includes(type))?.id ?? GRUPPE_SONSTIGES;
}

export interface ThemaMitAnzahl {
    gruppe: BenachrichtigungsGruppe;
    /** Alles, was offen ist (Aufgaben und Neuigkeiten), nicht nur das Mitgeschickte. */
    anzahl: number;
}

/** Themen mit offenen Meldungen in fester Reihenfolge; Unbekanntes landet in „Weitere Meldungen“ am Ende. */
export function themenMitAnzahl({ categories, recentItems }: NotificationSummary): ThemaMitAnzahl[] {
    return [...GRUPPEN, SONSTIGES]
        .map(gruppe => {
            const kategorien = categories.filter(c => themaVonKategorie(c.type) === gruppe.id);
            // Ohne Kategorie-Zähler zählt das Thema seine Einträge.
            const anzahl = kategorien.length > 0
                ? kategorien.reduce((summe, k) => summe + k.count, 0)
                : recentItems.filter(i => themaVonEintrag(i.type) === gruppe.id).length;
            return { gruppe, anzahl };
        })
        .filter(t => t.anzahl > 0);
}

/** Bekanntes Thema aus der Adresse, sonst `null` (= alle Themen). */
export function themaAusAdresse(wert: string | null): string | null {
    return wert && gruppeZuId(wert) ? wert : null;
}

/** Anzeige-Infos eines Themas, auch wenn es gerade keine Daten hat. */
export function gruppeZuId(id: string): BenachrichtigungsGruppe | undefined {
    return [...GRUPPEN, SONSTIGES].find(g => g.id === id);
}
