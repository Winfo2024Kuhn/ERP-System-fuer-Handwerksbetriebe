import type { FolderType, ReadFilter } from './emailCenterModel';

/** `desc` = neueste zuerst (Standard). */
export type Sortierung = 'desc' | 'asc';

/** Was die Ordnerliste gerade zeigt: Lesefilter, Reihenfolge und Filter „Vielleicht Spam“. */
export interface ListenAnsicht {
    leseFilter: ReadFilter;
    setLeseFilter: (filter: ReadFilter) => void;
    sortierung: Sortierung;
    setSortierung: (sortierung: Sortierung) => void;
    verdacht: { aktiv: boolean; setzen: (an: boolean) => void };
}

/** Gesendet und Entwürfe haben keinen Lese-Status. */
export const hatLeseStatus = (ordner: FolderType) => ordner !== 'sent' && ordner !== 'drafts';

/** Spam, Newsletter und Papierkorb zeigt der Server nur 30 Tage lang. */
const NUR_30_TAGE: readonly FolderType[] = ['spam', 'newsletter', 'trash'];
const AELTERE_AUSGEBLENDET = 'Ältere E-Mails sind nach 30 Tagen ausgeblendet. Gelöscht ist nichts, die Suche findet sie.';

/** Satz am Listenende bzw. im leeren Ordner; `null`, wenn der Ordner alles zeigt oder der Lesefilter an ist. */
export function dreissigTageHinweis(ordner: FolderType, leseFilter: ReadFilter): string | null {
    return NUR_30_TAGE.includes(ordner) && leseFilter === 'all' ? AELTERE_AUSGEBLENDET : null;
}
