import type { ComponentType } from 'react';
import {
    AlertTriangle, Bell, CalendarCheck, CalendarClock, CheckCircle2, Clock, FileBadge, FileText, Globe, HardDrive, Landmark,
    Mail, Network, Package, PhoneMissed, Plane, RefreshCw, Split, Stethoscope, Truck, Undo2, Voicemail, Wallet,
} from 'lucide-react';
import { EMAIL_KATEGORIEN, ITEM_ZU_KATEGORIE, type CategoryDto, type RecentItemDto } from './meldungen';

/** Wie jede Art von Meldung aussieht und heißt: Symbol, Knopf und Wortlaut, wenn mehrere zusammenstehen. */

/** Anzahl in deutscher Schreibweise: „1.240“. */
export const zahl = (n: number) => n.toLocaleString('de-DE');

export type IconKomponente = ComponentType<{ className?: string; 'aria-hidden'?: boolean | 'true' | 'false' }>;

const EINTRAG_ICONS: Record<string, IconKomponente> = {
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

export const iconFuerEintrag = (type: string): IconKomponente => EINTRAG_ICONS[type] ?? Bell;

/** Eine Kategorie zeigt das Symbol ihrer Einträge. */
export function iconFuerKategorie(type: string): IconKomponente {
    if (EMAIL_KATEGORIEN.includes(type)) return Mail;
    const eintrag = Object.keys(ITEM_ZU_KATEGORIE).find(e => ITEM_ZU_KATEGORIE[e] === type);
    return eintrag ? iconFuerEintrag(eintrag) : Bell;
}

/** Was am Knopf einer Aufgabe steht: die Handlung, nicht nur „Öffnen“. Fehlt eine Art, heißt er „Ansehen“. */
const AUFGABEN_KNOPF: Record<string, string> = {
    ABWESENHEIT_VORSCHLAG: 'Abwesenheit einstellen',
    ANFRAGE_WEBSEITE: 'Anfrage ansehen',
    AUSGANG_UEBERFAELLIG: 'Rechnung ansehen',
    BANKVERBINDUNG_NEU: 'Bankdaten prüfen',
    EHEGATTENGEHALT_FEHLT: 'Zur Kasse',
    EINGANG_FAELLIG: 'Rechnung ansehen',
    LK_GESPRAECH: 'Gespräch vermerken',
    LK_UMSTELLEN: 'Umstellen',
    LK_URLAUB: 'Urlaub prüfen',
    LK_VIER_WOCHEN: 'Eintragen',
    MONATSABSCHLUSS: 'Monat abschließen',
    ORGANIGRAMM: 'Organigramm prüfen',
    RECHNUNG_NEU_AUFTEILEN: 'Neu aufteilen',
    REKLAMATION: 'Reklamation ansehen',
    SPRACHNACHRICHT: 'Nachricht anhören',
    URLAUBSANTRAG: 'Antrag prüfen',
    URLAUBSANTRAG_RUECKZUG: 'Antrag prüfen',
    VERPASSTER_ANRUF: 'Anruf ansehen',
    WERKSTOFFZEUGNIS_PRUEFEN: 'Zeugnis prüfen',
    ZEIT_AUTO_BEENDET: 'Zeiten prüfen',
    ZEIT_UEBERSCHNEIDUNG: 'Zeiten prüfen',
};

export const knopfText = (type: string) => AUFGABEN_KNOPF[type] ?? 'Ansehen';

/** Wo der Titel nur eine Nummer ist und kein Knopf sagt, worum es geht. */
const BELEG_ART: Record<string, string> = { LIEFERSCHEIN: 'Lieferschein', RECHNUNG: 'Lieferantenrechnung' };

/** „Lieferschein · Musterstahl GmbH“; bei allen anderen Arten der Text vom Server. */
export function untertitel({ type, subtitle }: Pick<RecentItemDto, 'type' | 'subtitle'>): string {
    return [BELEG_ART[type], subtitle].filter(Boolean).join(' · ');
}

/** Beschriftung des Wegklick-Knopfs samt Erklärung (Tooltip) und Meldung danach. */
export interface WegklickTexte {
    text: string;
    tooltip: string;
    danach: string;
}

const WEGKLICKEN: Record<RecentItemDto['wegklicken'], WegklickTexte> = {
    SPAETER: {
        text: 'Später erinnern',
        tooltip: 'Kommt in 7 Tagen wieder, wenn es dann noch offen ist',
        danach: 'Erinnerung in 7 Tagen.',
    },
    ERLEDIGT: { text: 'Erledigt', tooltip: 'Meldung ist erledigt und kommt nicht wieder', danach: 'Als erledigt markiert.' },
    GELESEN: { text: 'Als gelesen markieren', tooltip: 'Als gelesen markieren', danach: 'Als gelesen markiert.' },
};

export function wegklickTexte(item: Pick<RecentItemDto, 'type' | 'wegklicken'>): WegklickTexte {
    // Wer keine automatische Antwort braucht, hat nichts „erledigt“.
    if (item.type === 'ABWESENHEIT_VORSCHLAG') {
        return { text: 'Nicht nötig', tooltip: 'Vorschlag ausblenden', danach: 'Vorschlag ausgeblendet.' };
    }
    // Ein neuer Fehlschlag ist eine neue Meldung und wartet keine 7 Tage.
    if (item.type === 'SICHERUNG' || item.type === 'UPDATE') {
        const satz = 'Kommt beim nächsten Fehler wieder, spätestens in 7 Tagen.';
        return { text: WEGKLICKEN.SPAETER.text, tooltip: satz, danach: satz };
    }
    return WEGKLICKEN[item.wegklicken];
}

// Einzahl und Mehrzahl je Kategorie, dort wo mehrere in einer Zeile stehen.
const KATEGORIE_WORTE: Record<string, [string, string]> = {
    EMAILS: ['ungelesene E-Mail', 'ungelesene E-Mails'],
    BAUTAGEBUCH: ['neuer Eintrag im Bautagebuch', 'neue Einträge im Bautagebuch'],
    FREIGABEN_ANGENOMMEN: ['Angebot digital angenommen', 'Angebote digital angenommen'],
    LANGE_KRANKHEIT: ['Hinweis zu langer Krankheit', 'Hinweise zu langer Krankheit'],
    LIEFERSCHEINE: ['neuer Lieferschein', 'neue Lieferscheine'],
    MEIN_URLAUB: ['Antwort auf deine Anträge', 'Antworten auf deine Anträge'],
    RECHNUNGEN: ['neue Lieferantenrechnung', 'neue Lieferantenrechnungen'],
    TERMINE: ['Termin heute oder morgen', 'Termine heute und morgen'],
};

/** „2 neue Lieferscheine“; ohne eigenen Wortlaut der Name vom Server („4 Neues Thema“). */
export function anzahlText(kategorie: Pick<CategoryDto, 'type' | 'label'>, anzahl: number): string {
    const worte = KATEGORIE_WORTE[kategorie.type];
    return `${zahl(anzahl)} ${worte ? worte[anzahl === 1 ? 0 : 1] : kategorie.label}`;
}

const ORDNER_NAMEN: Record<string, string> = {
    EMAILS: 'Posteingang',
    EMAILS_PROJECTS: 'Projekte',
    EMAILS_OFFERS: 'Anfragen',
    EMAILS_SUPPLIERS: 'Lieferanten',
    EMAILS_SPAM_VERDACHT: 'Vielleicht Spam',
};

/** Name neben „n weitere“: bei E-Mails der Ordner, sonst der Name vom Server. */
export const kategorieName = ({ type, label }: Pick<CategoryDto, 'type' | 'label'>) => ORDNER_NAMEN[type] ?? label;
