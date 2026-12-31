import type { ReactNode } from 'react';
import { AlertCircle, Archive, CheckCircle, Package, Truck } from 'lucide-react';
import type { ReiterEintrag } from '../../components/ui/reiter';
import { LieferterminInfo } from './bestellungenInfos';
import type { GruppenGesamt, GruppenSchluessel } from './bestellungenNachladen';
import type { KartenOrt } from './ketteTypen';

/** Tabs mit offener Arbeit. „Vergangene“ lädt anders und steht deshalb nicht hier. */
export type OffenerTab = Exclude<KartenOrt, 'vergangene'>;

/** Alle Reiter der Seite. „Wareneingang“ zeigt Lieferungen statt Bestellungen und ist deshalb kein Ort einer Karte. */
export type BestellTab = KartenOrt | 'wareneingang';

interface TabAngaben {
    label: string;
    icon: ReiterEintrag['icon'];
    erklaerung: string;
    /** Info-Knopf hinter der Erklärung. */
    info?: ReactNode;
}
interface OffenerTabAngaben extends TabAngaben {
    gruppe: GruppenSchluessel;
    /** Welche Zahl am Tab steht. */
    zaehler: keyof GruppenGesamt;
    leer: string;
}

/**
 * Die offene Arbeit in der Reihenfolge des Ablaufs. Suche und Karten lesen alles
 * von hier. Der Reiter „Wareneingang“ lädt Lieferungen und steht nur in der Leiste (`tabLeiste`).
 */
export const OFFENE_TABS: Record<OffenerTab, OffenerTabAngaben> = {
    angebote: {
        label: 'Angebote', icon: <AlertCircle className="h-4 w-4" aria-hidden="true" />, gruppe: 'offeneAnfragen', zaehler: 'offeneAnfragenAktuell',
        erklaerung: 'Angebote von Lieferanten, zu denen noch keine Bestellung kam.', leer: 'Keine offenen Angebote.',
    },
    bestellt: {
        label: 'Bestellt', icon: <Package className="h-4 w-4" aria-hidden="true" />, gruppe: 'laufendeBestellungen', zaehler: 'laufendeBestellungen',
        erklaerung: 'Bestellt oder geliefert, die Rechnung fehlt noch.', info: <LieferterminInfo />, leer: 'Keine laufenden Bestellungen.',
    },
    zuordnen: {
        label: 'Kosten zuordnen', icon: <CheckCircle className="h-4 w-4" aria-hidden="true" />, gruppe: 'abgeschlossen', zaehler: 'abgeschlossen',
        erklaerung: 'Die Rechnung oder der Bon ist da. Ordne die Kosten einem Projekt oder einer Kostenstelle zu.', leer: 'Keine Rechnung zu einer Bestellung wartet.',
    },
};
export const OFFENE_TAB_FOLGE = Object.keys(OFFENE_TABS) as OffenerTab[];

export const TAB_NAME: Record<KartenOrt, string> = {
    angebote: OFFENE_TABS.angebote.label,
    bestellt: OFFENE_TABS.bestellt.label,
    zuordnen: OFFENE_TABS.zuordnen.label,
    vergangene: 'Vergangene',
};

export const istBestellTab = (wert: string | null): wert is BestellTab => wert !== null && (wert === 'wareneingang' || Object.hasOwn(TAB_NAME, wert));

/** Einträge der Tab-Leiste: links die Arbeit mit Zahl, rechts abgesetzt „Vergangene“ ohne Zahl. `lieferungen` zählt, was im Wareneingang zu tun ist, `belege` kommt unter „Kosten zuordnen“ dazu. */
export function tabLeiste(gesamt: GruppenGesamt | null, lieferungen: number | undefined, belege = 0): ReiterEintrag<BestellTab>[] {
    const offen = (id: OffenerTab): ReiterEintrag<BestellTab> => ({ id, label: OFFENE_TABS[id].label, icon: OFFENE_TABS[id].icon, anzahl: gesamt?.[OFFENE_TABS[id].zaehler] });
    const zuordnen = offen('zuordnen');
    return [
        offen('angebote'),
        offen('bestellt'),
        { id: 'wareneingang', label: 'Wareneingang', icon: <Truck className="h-4 w-4" aria-hidden="true" />, anzahl: lieferungen },
        zuordnen.anzahl === undefined ? zuordnen : { ...zuordnen, anzahl: zuordnen.anzahl + belege },
        { id: 'vergangene', label: TAB_NAME.vergangene, icon: <Archive className="h-4 w-4" aria-hidden="true" />, rechts: true },
    ];
}
