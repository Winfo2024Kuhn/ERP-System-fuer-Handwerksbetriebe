import type { ReactNode } from 'react';
import { AlertCircle, Archive, CheckCircle, Package } from 'lucide-react';
import type { ReiterEintrag } from '../../components/ui/reiter';
import { LieferterminInfo } from './bestellungenInfos';
import type { GruppenGesamt, GruppenSchluessel } from './bestellungenNachladen';
import type { KartenOrt } from './ketteTypen';

/** Tabs mit offener Arbeit. „Vergangene“ lädt anders und steht deshalb nicht hier. */
export type OffenerTab = Exclude<KartenOrt, 'vergangene'>;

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
 * Die offene Arbeit in der Reihenfolge des Ablaufs. Ein weiterer Schritt kommt als eigener Eintrag
 * an seine Stelle; Leiste, Suche und Karten lesen alles von hier.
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
        label: 'Rechnung zuordnen', icon: <CheckCircle className="h-4 w-4" aria-hidden="true" />, gruppe: 'abgeschlossen', zaehler: 'abgeschlossen',
        erklaerung: 'Rechnung oder Gutschrift ist da. Ordne sie einem Projekt oder einer Kostenstelle zu.', leer: 'Keine Rechnung zum Zuordnen.',
    },
};
export const OFFENE_TAB_FOLGE = Object.keys(OFFENE_TABS) as OffenerTab[];

export const TAB_NAME: Record<KartenOrt, string> = {
    angebote: OFFENE_TABS.angebote.label,
    bestellt: OFFENE_TABS.bestellt.label,
    zuordnen: OFFENE_TABS.zuordnen.label,
    vergangene: 'Vergangene',
};

/** Einträge der Tab-Leiste: links die Arbeit mit Zahl, rechts abgesetzt „Vergangene“ ohne Zahl. */
export function tabLeiste(gesamt: GruppenGesamt | null): ReiterEintrag<KartenOrt>[] {
    return [
        ...OFFENE_TAB_FOLGE.map(id => ({ id, label: OFFENE_TABS[id].label, icon: OFFENE_TABS[id].icon, anzahl: gesamt?.[OFFENE_TABS[id].zaehler] })),
        { id: 'vergangene', label: TAB_NAME.vergangene, icon: <Archive className="h-4 w-4" aria-hidden="true" />, rechts: true },
    ];
}
