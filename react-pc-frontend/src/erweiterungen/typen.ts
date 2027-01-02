import type { ComponentType } from 'react';
import type { NavItem } from '../components/layout/navigation';

/**
 * Vertrag für Erweiterungen einzelner Betriebe (Default-Export von `erweiterungen/<name>/index.tsx`).
 * Erweiterungen liegen in anderen Repos: Felder hier nie umbenennen oder entfernen.
 * Beschreibung: FRONTEND_UI.md, Abschnitt „Erweiterungen“.
 */
export interface Erweiterung {
    /** Gleich dem Ordnernamen: kleine Buchstaben und Ziffern, höchstens 30 Zeichen. */
    name: string;
    seiten: ErweiterungsSeite[];
    menue: ErweiterungsMenuepunkt[];
}

export interface ErweiterungsSeite {
    /** Beginnt mit `/erweiterungen/<name>/`, Parameter wie `:id` sind erlaubt. */
    pfad: string;
    /** Am besten `lazy(() => import('./Seite'))`. */
    seite: ComponentType;
    nurAdmin?: boolean;
}

export interface ErweiterungsMenuepunkt {
    /** Name der Menü-Kategorie. Gibt es sie noch nicht, kommt sie hinten dazu. */
    kategorie: string;
    /** Name der Gruppe in der Kategorie. Gibt es sie noch nicht, kommt sie hinten dazu. */
    gruppe: string;
    eintrag: NavItem;
}

/** Ein gefundener Ordner mit dem, was sein `index.tsx` liefert, noch ungeprüft. */
export interface ErweiterungsFund {
    ordner: string;
    erweiterung: unknown;
}
