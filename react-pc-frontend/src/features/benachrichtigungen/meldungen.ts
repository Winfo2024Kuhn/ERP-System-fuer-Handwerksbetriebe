/**
 * Daten der Benachrichtigungen: Form der Server-Antwort und reine Funktionen
 * darauf, gemeinsam für die Glocke und die Seite „Benachrichtigungen“.
 *
 * Was erledigt ist, merkt sich das Backend pro Benutzer und lässt es schon
 * beim Zählen weg. Das Frontend speichert nichts selbst – die Helfer hier
 * rechnen nur die Anzeige bis zur nächsten Server-Antwort aus.
 */

/** Aufgabe (bleibt, bis es getan ist) oder Neuigkeit (ist nach dem Lesen weg). */
export type Meldungsart = 'ZU_TUN' | 'NEUIGKEIT';

/** Was Wegklicken bedeutet: 7 Tage Ruhe, erledigt oder gelesen. Legt der Server je Meldung fest. */
export type Wegklicken = 'SPAETER' | 'ERLEDIGT' | 'GELESEN';

export interface CategoryDto {
    type: string;
    label: string;
    count: number;
    /** Wie viele davon Aufgaben sind; der Rest sind Neuigkeiten. */
    zuTunCount: number;
    icon: string;
    link: string;
}

export interface RecentItemDto {
    /** Eindeutige, stabile Kennung vom Backend, Format `<TYP>:<schlüssel>` (z. B. `EMAIL:456`). */
    id: string;
    type: string;
    title: string;
    subtitle: string;
    timestamp: string;
    link: string;
    art: Meldungsart;
    dringend: boolean;
    wegklicken: Wegklicken;
}

export interface NotificationSummary {
    totalCount: number;
    zuTunCount: number;
    neuigkeitenCount: number;
    categories: CategoryDto[];
    recentItems: RecentItemDto[];
}

/** Antwort des Servers, in der Felder fehlen dürfen. */
export type RoheZusammenfassung = Partial<Omit<NotificationSummary, 'categories' | 'recentItems'>> & {
    categories?: Partial<CategoryDto>[];
    recentItems?: Partial<RecentItemDto>[];
};

const alsZahl = (wert: unknown, ersatz = 0) => (Number.isFinite(wert) ? Math.max(0, Number(wert)) : ersatz);

function normalisiereKategorie(roh: Partial<CategoryDto>): CategoryDto {
    const count = alsZahl(roh.count);
    return {
        type: roh.type ?? '', label: roh.label ?? '', icon: roh.icon ?? '', link: roh.link ?? '',
        count, zuTunCount: Math.min(count, alsZahl(roh.zuTunCount)),
    };
}

function normalisiereEintrag(roh: Partial<RecentItemDto>): RecentItemDto {
    const art: Meldungsart = roh.art === 'ZU_TUN' ? 'ZU_TUN' : 'NEUIGKEIT';
    return {
        id: roh.id ?? '', type: roh.type ?? '', title: roh.title ?? '', subtitle: roh.subtitle ?? '',
        timestamp: roh.timestamp ?? '', link: roh.link ?? '', art, dringend: roh.dringend === true,
        // Eine Neuigkeit ist immer nur zu lesen; eine Aufgabe ohne Angabe verschieben statt erledigen.
        wegklicken: art === 'NEUIGKEIT' ? 'GELESEN' : roh.wegklicken === 'ERLEDIGT' ? 'ERLEDIGT' : 'SPAETER',
    };
}

/** Ergänzt fehlende Listen und Felder, damit eine unvollständige Antwort nicht bis in die Anzeige durchschlägt. */
export function normalisiere(roh: RoheZusammenfassung | null | undefined): NotificationSummary {
    const categories = (Array.isArray(roh?.categories) ? roh.categories : []).map(normalisiereKategorie);
    const recentItems = (Array.isArray(roh?.recentItems) ? roh.recentItems : []).map(normalisiereEintrag);
    const totalCount = alsZahl(roh?.totalCount, categories.reduce((summe, c) => summe + c.count, 0));
    const zuTunCount = alsZahl(roh?.zuTunCount);
    return {
        totalCount, zuTunCount,
        neuigkeitenCount: alsZahl(roh?.neuigkeitenCount, Math.max(0, totalCount - zuTunCount)),
        categories, recentItems,
    };
}

/** Neuigkeiten einer Kategorie (gemischte Kategorien enthalten auch Aufgaben). */
export const neuigkeitenIn = (kategorie: CategoryDto) => kategorie.count - kategorie.zuTunCount;

/** Speicher-Schlüssel der früheren, rein lokalen „Weggeklickt"-Merker. Werden nur noch aufgeräumt. */
export const ALTE_SPEICHER_SCHLUESSEL = {
    eintraege: 'notification_dismissed_items_v2',
    kategorien: 'notification_dismissed_categories',
} as const;

/** Entfernt die alten Browser-Merker, damit keine Altlasten liegen bleiben. */
export function entferneAlteMerker(): void {
    try { localStorage.removeItem(ALTE_SPEICHER_SCHLUESSEL.eintraege); } catch { /* ignore */ }
    try { sessionStorage.removeItem(ALTE_SPEICHER_SCHLUESSEL.kategorien); } catch { /* ignore */ }
}

/**
 * Kategorie-Typen der E-Mail-Ordner in der Glocke. Spam und Newsletter klingeln nie (#386);
 * „Vielleicht Spam“ (`EMAILS_SPAM_VERDACHT`, #387) schon, Link `/emails/inbox?verdacht=true`.
 */
export const EMAIL_KATEGORIEN: ReadonlyArray<string> = [
    'EMAILS', 'EMAILS_PROJECTS', 'EMAILS_OFFERS', 'EMAILS_SUPPLIERS', 'EMAILS_SPAM_VERDACHT',
];

const EMAIL_ORDNER_ZU_KATEGORIE: Record<string, string> = {
    inbox: 'EMAILS',
    projects: 'EMAILS_PROJECTS',
    offers: 'EMAILS_OFFERS',
    suppliers: 'EMAILS_SUPPLIERS',
};

// Item-Type → Category-Type, wenn die Zuordnung eindeutig ist. EMAIL fehlt
// bewusst: die Kategorie hängt am Ordner im Link (siehe kategorieFuerEintrag).
export const ITEM_ZU_KATEGORIE: Record<string, string> = {
    URLAUBSANTRAG: 'URLAUBSANTRAEGE',
    URLAUBSANTRAG_RUECKZUG: 'URLAUBSANTRAEGE',
    LK_VIER_WOCHEN: 'LANGE_KRANKHEIT',
    LK_LOHNFORTZAHLUNG_ENDET: 'LANGE_KRANKHEIT',
    LK_UMSTELLEN: 'LANGE_KRANKHEIT',
    LK_URLAUB: 'LANGE_KRANKHEIT',
    LK_GESPRAECH: 'LANGE_KRANKHEIT',
    ABWESENHEIT_VORSCHLAG: 'MEIN_URLAUB',
    MEIN_URLAUB_ENTSCHEIDUNG: 'MEIN_URLAUB',
    BAUTAGEBUCH: 'BAUTAGEBUCH',
    EINGANG_FAELLIG: 'EINGANG_FAELLIG',
    AUSGANG_UEBERFAELLIG: 'AUSGANG_UEBERFAELLIG',
    RECHNUNG: 'RECHNUNGEN',
    TERMIN: 'TERMINE',
    LIEFERSCHEIN: 'LIEFERSCHEINE',
    REKLAMATION: 'REKLAMATIONEN',
    WERKSTOFFZEUGNIS_PRUEFEN: 'WERKSTOFFZEUGNISSE_PRUEFEN',
    RECHNUNG_NEU_AUFTEILEN: 'RECHNUNGEN_NEU_AUFTEILEN',
    FREIGABE_ANGENOMMEN: 'FREIGABEN_ANGENOMMEN',
    ANFRAGE_WEBSEITE: 'ANFRAGEN_WEBSEITE',
    ZEIT_AUTO_BEENDET: 'ZEITEN_AUTO_BEENDET',
    ZEIT_UEBERSCHNEIDUNG: 'ZEITEN_UEBERSCHNEIDUNG',
    MONATSABSCHLUSS: 'MONATSABSCHLUSS',
    SPRACHNACHRICHT: 'SPRACHNACHRICHTEN',
    VERPASSTER_ANRUF: 'VERPASSTE_ANRUFE',
    SICHERUNG: 'SICHERUNG',
    UPDATE: 'UPDATE',
    EHEGATTENGEHALT_FEHLT: 'EHEGATTENGEHALT_FEHLT',
    BANKVERBINDUNG_NEU: 'BANKVERBINDUNG_NEU',
    ORGANIGRAMM: 'ORGANIGRAMM',
};

/** Adresse der Seite mit allen Meldungen – Ziel der Glocke. */
export const BENACHRICHTIGUNGEN_PFAD = '/benachrichtigungen';

/** Mehr ids nehmen POST /api/notifications/erledigt und …/zuruecknehmen pro Anfrage nicht an. */
export const MAX_IDS_PRO_ANFRAGE = 200;

/** Der im Browser gewählte Mitarbeiter oder `null`. Abruf und „als gelesen markieren“ müssen denselben nennen. */
export function gewaehlterMitarbeiter(): number | null {
    try {
        const gespeichert = localStorage.getItem('frontendUserSelection');
        const wert = gespeichert ? (JSON.parse(gespeichert) as { mitarbeiterId?: unknown } | null)?.mitarbeiterId : null;
        const id = typeof wert === 'number' || typeof wert === 'string' ? Number(wert) : NaN;
        return Number.isSafeInteger(id) && id > 0 ? id : null;
    } catch {
        // Kaputter Eintrag: wie ohne Auswahl.
        return null;
    }
}

/**
 * Adresse für den Abruf der Benachrichtigungen. Die Glocke braucht nur die
 * Zahlen und die ersten Einträge (`alle = false`, das Backend kürzt die Liste), die Seite
 * „Benachrichtigungen“ alle Einträge (`alle = true`). Der im Browser gewählte
 * Mitarbeiter geht wie bisher mit.
 */
export function summaryUrl(alle: boolean): string {
    const params = new URLSearchParams();
    const mitarbeiterId = gewaehlterMitarbeiter();
    if (mitarbeiterId !== null) params.set('mitarbeiterId', String(mitarbeiterId));
    if (alle) params.set('alle', 'true');
    const query = params.toString();
    return `/api/notifications/summary${query ? `?${query}` : ''}`;
}

/** Nur Ziele innerhalb der Anwendung öffnen; leere Links (Sicherung, Update) haben kein Ziel. */
export function hatZiel(link: string | null | undefined): link is string {
    const ziel = (link ?? '').trim();
    return ziel.startsWith('/') && !ziel.startsWith('//');
}

/**
 * Zu welcher Kategorie gehört ein Eintrag? Bei E-Mails entscheidet der Ordner
 * im Link (`/emails/<ordner>/<id>`), sonst die feste Zuordnung. `undefined`,
 * wenn keine Kategorie bestimmbar ist – dann sinkt kein Zähler.
 */
export function kategorieFuerEintrag(item: Pick<RecentItemDto, 'type' | 'link'>): string | undefined {
    if (item.type === 'EMAIL') {
        // Mails mit Hinweis „Vielleicht Spam“ verlinken in den gefilterten Posteingang.
        if (/[?&]verdacht=true(?:&|$)/.test(item.link ?? '')) return 'EMAILS_SPAM_VERDACHT';
        const ordner = /^\/emails\/([a-z-]+)\//.exec(item.link ?? '')?.[1];
        return ordner ? EMAIL_ORDNER_ZU_KATEGORIE[ordner] : undefined;
    }
    return ITEM_ZU_KATEGORIE[item.type];
}

/** Ist mindestens eine der Kategorien ein E-Mail-Ordner? */
export function enthaeltEmailKategorie(kategorien: ReadonlyArray<string>): boolean {
    return kategorien.some(k => EMAIL_KATEGORIEN.includes(k));
}

/** Zähler der Kategorie senken; bei 0 fällt sie weg, wie es auch das Backend liefert. */
function ohneEinen(categories: CategoryDto[], kategorie: string | undefined, aufgabe: boolean): CategoryDto[] {
    return categories
        .map(c => (c.type === kategorie
            ? { ...c, count: c.count - 1, zuTunCount: Math.max(0, c.zuTunCount - (aufgabe ? 1 : 0)) }
            : c))
        .filter(c => c.count > 0);
}

/** Anzeige nach dem Wegklicken eines Eintrags: Er verschwindet, die Zähler sinken um 1. */
export function ohneEintrag(summary: NotificationSummary, item: RecentItemDto): NotificationSummary {
    const recentItems = summary.recentItems.filter(i => i.id !== item.id);
    // Schon weg (z. B. Doppelklick): Zähler nicht ein zweites Mal senken.
    if (recentItems.length === summary.recentItems.length) return summary;
    const aufgabe = item.art === 'ZU_TUN';
    return {
        totalCount: Math.max(0, summary.totalCount - 1),
        zuTunCount: Math.max(0, summary.zuTunCount - (aufgabe ? 1 : 0)),
        neuigkeitenCount: Math.max(0, summary.neuigkeitenCount - (aufgabe ? 0 : 1)),
        categories: ohneEinen(summary.categories, kategorieFuerEintrag(item), aufgabe),
        recentItems,
    };
}

/** Anzeige nach „Alle als gelesen markieren“: Neuigkeiten der Kategorien (und einzelne ids) weg, Aufgaben bleiben. */
export function ohneNeuigkeiten(
    summary: NotificationSummary,
    kategorien: ReadonlyArray<string>,
    ids: ReadonlyArray<string> = [],
): NotificationSummary {
    const betroffen = (c: CategoryDto) => kategorien.includes(c.type);
    const gelesen = summary.categories.filter(betroffen).reduce((summe, c) => summe + neuigkeitenIn(c), 0) + ids.length;
    return {
        totalCount: Math.max(0, summary.totalCount - gelesen),
        zuTunCount: summary.zuTunCount,
        neuigkeitenCount: Math.max(0, summary.neuigkeitenCount - gelesen),
        categories: summary.categories
            .map(c => (betroffen(c) ? { ...c, count: c.zuTunCount } : c))
            .filter(c => c.count > 0),
        recentItems: summary.recentItems.filter(i => i.art === 'ZU_TUN'
            || !(ids.includes(i.id) || kategorien.includes(kategorieFuerEintrag(i) ?? ''))),
    };
}
