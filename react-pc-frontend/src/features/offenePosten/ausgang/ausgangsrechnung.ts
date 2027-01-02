import type { Mahnstufe, OffenerPosten } from '../../../types';

const MAHNSTUFE_LABELS: Record<Mahnstufe, string> = {
    ZAHLUNGSERINNERUNG: 'Zahlungserinnerung',
    ERSTE_MAHNUNG: '1. Mahnung',
    ZWEITE_MAHNUNG: '2. Mahnung',
};

/** Name der Mahnstufe für die Anzeige; ohne bekannte Stufe „Mahnung“. */
export function mahnstufeLabel(mahnung: Pick<OffenerPosten, 'mahnstufe'>): string {
    return (mahnung.mahnstufe && MAHNSTUFE_LABELS[mahnung.mahnstufe]) || 'Mahnung';
}

/** Mahnung ohne E-Mail-Adresse, die noch niemand gedruckt oder von Hand per E-Mail verschickt hat. */
export function mussGedrucktWerden(mahnung: Pick<OffenerPosten, 'perPost' | 'gedrucktAm' | 'emailVersandDatum'>): boolean {
    return mahnung.perPost === true && !mahnung.gedrucktAm && !mahnung.emailVersandDatum;
}

export interface Faelligkeit {
    label: string;
    className: string;
    diffTage: number | null;
}

/** Wie viele Tage noch bleiben bzw. seit wann überfällig, mit passender Farbe. */
export function beschreibeFaelligkeit(isoText: string | undefined | null): Faelligkeit {
    if (!isoText) return { label: '', className: '', diffTage: null };
    const datum = new Date(isoText);
    if (Number.isNaN(datum.getTime())) return { label: '', className: '', diffTage: null };

    const heute = new Date();
    heute.setHours(0, 0, 0, 0);
    datum.setHours(0, 0, 0, 0);

    const diffTage = Math.ceil((datum.getTime() - heute.getTime()) / (1000 * 60 * 60 * 24));

    if (diffTage > 0) {
        return { label: `noch ${diffTage} Tage`, className: 'text-slate-500', diffTage };
    }
    if (diffTage === 0) {
        return { label: 'Heute fällig', className: 'text-amber-600 font-semibold', diffTage };
    }
    return { label: `Überfällig seit ${Math.abs(diffTage)} Tagen`, className: 'text-red-600 font-semibold', diffTage };
}

/** Text der Spalte „Tage“: „+3“, „0“, „-5“ oder „–“. */
export function tageText(diffTage: number | null): string {
    if (diffTage == null) return '–';
    return diffTage > 0 ? `+${diffTage}` : `${diffTage}`;
}

/**
 * Was der Kunde noch zahlen muss: der offene Betrag nach Gutschriften. Kennt der
 * Server ihn nicht (ältere Antwort, Mahnung), gilt der Rechnungsbetrag.
 */
export function offenerBetragVon(posten: Pick<OffenerPosten, 'offenerBetrag' | 'rechnungsbetrag'>): number | undefined {
    const betrag = posten.offenerBetrag ?? posten.rechnungsbetrag;
    return betrag != null && Number.isFinite(betrag) ? betrag : undefined;
}

/** Eine Rechnung mit den Mahnungen, die darunter stehen. */
export interface RechnungMitMahnungen {
    invoice: OffenerPosten;
    mahnungen: OffenerPosten[];
}

/** Ordnet Mahnungen ihrer Rechnung zu; Rechnungen neueste zuerst, Mahnungen in Versandreihenfolge. */
export function gruppiereRechnungen(items: OffenerPosten[]): RechnungMitMahnungen[] {
    const childrenByParent = new Map<number, OffenerPosten[]>();
    const invoices: OffenerPosten[] = [];

    items.forEach(doc => {
        if (doc.mahnung && doc.referenzDokumentId) {
            const list = childrenByParent.get(doc.referenzDokumentId) || [];
            list.push(doc);
            childrenByParent.set(doc.referenzDokumentId, list);
        } else {
            invoices.push(doc);
        }
    });

    invoices.sort((a, b) => {
        const dateA = a.rechnungsdatum ? new Date(a.rechnungsdatum).getTime() : 0;
        const dateB = b.rechnungsdatum ? new Date(b.rechnungsdatum).getTime() : 0;
        return dateB - dateA;
    });

    return invoices.map(invoice => ({
        invoice,
        mahnungen: (childrenByParent.get(invoice.id) || []).sort((a, b) => {
            const dateA = a.uploadDatum ? new Date(a.uploadDatum).getTime() : 0;
            const dateB = b.uploadDatum ? new Date(b.uploadDatum).getTime() : 0;
            return dateA - dateB;
        })
    }));
}

/** Wie viele Mahnungen noch gedruckt werden müssen. */
export function zumDruckenAnzahl(gruppen: readonly RechnungMitMahnungen[]): number {
    return gruppen.reduce((summe, { mahnungen }) => summe + mahnungen.filter(mussGedrucktWerden).length, 0);
}
