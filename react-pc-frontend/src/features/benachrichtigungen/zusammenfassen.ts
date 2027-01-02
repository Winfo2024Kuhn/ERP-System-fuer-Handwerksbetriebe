import { anzahlText, iconFuerEintrag, iconFuerKategorie, kategorieName, zahl, type IconKomponente } from './eintragArten';
import { themaVonEintrag, themaVonKategorie } from './gruppen';
import {
    EMAIL_KATEGORIEN, kategorieFuerEintrag, neuigkeitenIn, type CategoryDto, type NotificationSummary, type RecentItemDto,
} from './meldungen';

/**
 * Was auf der Seite und im Fenster der Glocke untereinander steht. Die
 * Reihenfolge kommt fertig vom Server und wird hier nie geändert, nur
 * zusammengefasst.
 */

/** Ab so vielen Aufgaben einer Art wird eingeklappt … */
const AUFGABEN_EINZELN_BIS = 5;
/** … und so viele bleiben dann stehen. Dringende zählen extra, die sind immer zu sehen. */
const AUFGABEN_ANGERISSEN = 3;
/** Ab so vielen Neuigkeiten einer Art steht nur noch eine Zeile da. */
const NEUIGKEITEN_ZUSAMMEN_AB = 3;

export const neuigkeitenText = (n: number) => `${zahl(n)} ${n === 1 ? 'Neuigkeit' : 'Neuigkeiten'}`;

/** Name der Glocke für Tooltip und Screenreader. */
export function glockenText({ zuTunCount, neuigkeitenCount }: Pick<NotificationSummary, 'zuTunCount' | 'neuigkeitenCount'>): string {
    if (zuTunCount + neuigkeitenCount === 0) return 'Benachrichtigungen';
    return `Benachrichtigungen: ${zahl(zuTunCount)} zu tun, ${neuigkeitenText(neuigkeitenCount)}`;
}

/** Eine Kategorie, von der der Server mehr meldet, als er Einträge mitschickt. */
export interface Rest {
    kategorie: CategoryDto;
    /** So viele Einträge der Kategorie stehen in der Liste. */
    angezeigt: number;
    /** So viele fehlen in der Liste. */
    weitere: number;
}

function resteAus(kategorien: CategoryDto[], items: RecentItemDto[], offen: (k: CategoryDto) => number): Rest[] {
    return kategorien
        .map(kategorie => {
            const angezeigt = items.filter(i => kategorieFuerEintrag(i) === kategorie.type).length;
            return { kategorie, angezeigt, weitere: offen(kategorie) - angezeigt };
        })
        .filter(r => r.weitere > 0);
}

/** Der Ausschnitt der Meldungen, der zu einem Thema gehört; `null` = alle Themen. */
export function nurThema(summary: NotificationSummary, thema: string | null): NotificationSummary {
    if (!thema) return summary;
    const categories = summary.categories.filter(c => themaVonKategorie(c.type) === thema);
    const recentItems = summary.recentItems.filter(i => themaVonEintrag(i.type) === thema);
    const zuTunCount = categories.length > 0
        ? categories.reduce((summe, c) => summe + c.zuTunCount, 0)
        : recentItems.filter(i => i.art === 'ZU_TUN').length;
    const totalCount = categories.length > 0 ? categories.reduce((summe, c) => summe + c.count, 0) : recentItems.length;
    return { totalCount, zuTunCount, neuigkeitenCount: totalCount - zuTunCount, categories, recentItems };
}

// ── Zu tun ───────────────────────────────────────────────────────────────

export type AufgabenZeile =
    | { art: 'eintrag'; item: RecentItemDto }
    /** Knopf „n weitere anzeigen“; steht dort, wo der erste versteckte Eintrag käme. */
    | { art: 'mehr'; schluessel: string; name: string; anzahl: number; offen: boolean };

/** @param aufgeklappt Schlüssel der Arten, die der Nutzer ganz sehen will */
export function aufgabenListe(summary: NotificationSummary, aufgeklappt: ReadonlySet<string>): { zeilen: AufgabenZeile[]; reste: Rest[] } {
    const aufgaben = summary.recentItems.filter(i => i.art === 'ZU_TUN');
    const jeArt = new Map<string, RecentItemDto[]>();
    for (const item of aufgaben) {
        const schluessel = artVon(item);
        jeArt.set(schluessel, [...(jeArt.get(schluessel) ?? []), item]);
    }
    const entbehrlich = new Map([...jeArt].map(([schluessel, items]) => [
        schluessel,
        items.length > AUFGABEN_EINZELN_BIS ? items.filter((item, i) => i >= AUFGABEN_ANGERISSEN && !item.dringend) : [],
    ]));

    const zeilen: AufgabenZeile[] = [];
    for (const item of aufgaben) {
        const schluessel = artVon(item);
        const versteckt = entbehrlich.get(schluessel) ?? [];
        const offen = aufgeklappt.has(schluessel);
        if (versteckt[0] === item) {
            const name = summary.categories.find(c => c.type === schluessel)?.label ?? '';
            zeilen.push({ art: 'mehr', schluessel, name, anzahl: versteckt.length, offen });
        }
        if (offen || !versteckt.includes(item)) zeilen.push({ art: 'eintrag', item });
    }
    return { zeilen, reste: resteAus(summary.categories, aufgaben, k => k.zuTunCount) };
}

// ── Neuigkeiten ──────────────────────────────────────────────────────────

/** Mehrere Neuigkeiten einer Art in einer Zeile. */
export interface Sammelzeile {
    art: 'sammel';
    schluessel: string;
    titel: string;
    untertitel: string;
    icon: IconKomponente;
    /** Übersicht, in der alle stehen; leer, wenn es keine gibt. */
    link: string;
    kategorien: string[];
    items: RecentItemDto[];
    reste: Rest[];
}

export type NeuigkeitenZeile =
    | { art: 'eintrag'; schluessel: string; item: RecentItemDto }
    | { art: 'rest'; schluessel: string; rest: Rest }
    | Sammelzeile;

const EMAILS = 'EMAILS';
const artVon = (item: RecentItemDto) => kategorieFuerEintrag(item) ?? item.type;
const buendel = (kategorie: string) => (EMAIL_KATEGORIEN.includes(kategorie) ? EMAILS : kategorie);

interface Buendel {
    schluessel: string;
    kategorien: CategoryDto[];
    items: RecentItemDto[];
    anzahl: number;
}

/** Neuigkeiten nach Art gebündelt (alle E-Mail-Ordner zusammen), in der Reihenfolge ihres ersten Eintrags. */
function buendeln(summary: NotificationSummary): Buendel[] {
    const neuigkeiten = summary.recentItems.filter(i => i.art === 'NEUIGKEIT');
    const kategorien = summary.categories.filter(c => neuigkeitenIn(c) > 0);
    const schluessel = new Set([...neuigkeiten.map(i => buendel(artVon(i))), ...kategorien.map(c => buendel(c.type))]);
    return [...schluessel].map(s => {
        const eigene = kategorien.filter(c => buendel(c.type) === s);
        const items = neuigkeiten.filter(i => buendel(artVon(i)) === s);
        const gemeldet = eigene.reduce((summe, c) => summe + neuigkeitenIn(c), 0);
        return { schluessel: s, kategorien: eigene, items, anzahl: Math.max(gemeldet, items.length) };
    });
}

function sammelzeile({ schluessel, kategorien, items, anzahl }: Buendel): Sammelzeile {
    const emails = schluessel === EMAILS;
    return {
        art: 'sammel',
        schluessel,
        titel: anzahlText(emails ? { type: EMAILS, label: '' } : kategorien[0] ?? { type: schluessel, label: 'weitere Meldungen' }, anzahl),
        untertitel: emails ? kategorien.map(k => `${kategorieName(k)} ${zahl(neuigkeitenIn(k))}`).join(', ') : '',
        icon: kategorien[0] ? iconFuerKategorie(schluessel) : iconFuerEintrag(schluessel),
        link: kategorien.find(k => k.link)?.link ?? '',
        kategorien: kategorien.map(k => k.type),
        items,
        reste: resteAus(kategorien, items, neuigkeitenIn),
    };
}

/** Die Zeilen unter „Neuigkeiten“: E-Mails immer in einer Zeile, andere Arten ab drei Einträgen. */
export function neuigkeitenListe(summary: NotificationSummary): NeuigkeitenZeile[] {
    return buendeln(summary).flatMap((b): NeuigkeitenZeile[] => {
        const reste = resteAus(b.kategorien, b.items, neuigkeitenIn);
        const alsReste = reste.map(rest => ({ art: 'rest' as const, schluessel: `rest-${rest.kategorie.type}`, rest }));
        // Nichts zum Aufklappen da: gleich der Weg zur Übersicht.
        if (b.items.length === 0 && reste.length === 1) return alsReste;
        if (b.schluessel === EMAILS || b.anzahl >= NEUIGKEITEN_ZUSAMMEN_AB) return [sammelzeile(b)];
        return [...b.items.map(item => ({ art: 'eintrag' as const, schluessel: item.id, item })), ...alsReste];
    });
}

/** Fenster der Glocke: je Art genau eine Zeile, auch bei nur einer Neuigkeit. */
export function neuigkeitenJeArt(summary: NotificationSummary): Sammelzeile[] {
    return buendeln(summary).map(sammelzeile);
}
