import { AlertCircle, ArrowRightLeft, Camera, CheckCircle2, ClipboardCheck, Clock, PackageCheck, Pencil, Truck, type LucideIcon } from 'lucide-react';
import type { StatusChipArt } from '../../../components/ui/status-chip';
import { formatDatum } from '../../../lib/datum';
import type { KlaerungErgebnis, LieferungStand, Mangel } from './wareneingangTypen';

/** Feste Wörter und Symbole des Wareneingangs, dieselben wie am Handy. */

export const STAENDE: Record<LieferungStand, { text: string; art: StatusChipArt; symbol: LucideIcon }> = {
    REKLAMATION_OFFEN: { text: 'Reklamation offen', art: 'schlecht', symbol: AlertCircle },
    NICHT_KONTROLLIERT: { text: 'Noch nicht kontrolliert', art: 'achtung', symbol: Clock },
    GEKLAERT: { text: 'Geklärt', art: 'gut', symbol: PackageCheck },
    TEILLIEFERUNG: { text: 'Teillieferung', art: 'neutral', symbol: Truck },
    IN_ORDNUNG: { text: 'In Ordnung', art: 'gut', symbol: CheckCircle2 },
};

/** Niemand hat kontrolliert, und der Betrieb will das auch nicht. */
export const OHNE_STAND = { art: 'neutral', symbol: Clock } as const;

/** Symbol vor einem Eintrag im Verlauf. Eine Art, die hier fehlt, bekommt in der Liste ein neutrales. */
export const VERLAUF_SYMBOLE: Partial<Record<string, LucideIcon>> = {
    KONTROLLIERT: ClipboardCheck, BERICHTIGT: Pencil, GEKLAERT: PackageCheck, REKLAMATION: AlertCircle, FOTO: Camera, UMGEZOGEN: ArrowRightLeft,
};

export const MANGEL_TEXT: Record<Mangel, string> = { MENGE_FALSCH: 'Menge falsch', FALSCHE_WARE: 'Falsche Ware', BESCHAEDIGT: 'Beschädigt' };

/** Wie ein Mangel ausging, mitten im Satz: „Geklärt: nachgeliefert.“ */
export const KLAERUNG_TEXT: Record<KlaerungErgebnis, string> = { NACHGELIEFERT: 'nachgeliefert', GUTSCHRIFT: 'Gutschrift', SO_BEHALTEN: 'so behalten' };

export interface HinweisText {
    text: string;
    /** Sollte sich jemand ansehen. „Rest kommt noch“ ist keine Abweichung. */
    wichtig: boolean;
}

const HINWEISE: Record<string, HinweisText> = {
    FEHLT_AUF_LIEFERSCHEIN: { text: 'Steht nicht auf dem Lieferschein', wichtig: true },
    MEHR_ALS_BESTELLT: { text: 'Mehr als bestellt', wichtig: true },
    NICHT_BESTELLT: { text: 'Nicht bestellt', wichtig: true },
    EINHEIT_PRUEFEN: { text: 'Andere Einheit als bestellt', wichtig: true },
    UNSICHER: { text: 'Bitte prüfen: Ist das die bestellte Ware?', wichtig: true },
    NOCH_OFFEN: { text: 'Rest kommt noch', wichtig: false },
};

/** Einen unbekannten Hinweis zeigt die Seite als „Bitte prüfen“, statt ihn zu verschweigen. */
export const hinweisText = (hinweis: string | null): HinweisText | null =>
    hinweis === null ? null : HINWEISE[hinweis] ?? { text: 'Bitte prüfen', wichtig: true };

const ZAHL = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 3 });

export function mengeText(menge: number | null, einheit: string | null): string {
    if (menge === null) return '–';
    return einheit ? `${ZAHL.format(menge)}\u00a0${einheit}` : ZAHL.format(menge);
}

export function lieferscheinName({ nummer, datum }: { nummer: string | null; datum: string | null }): string {
    const am = formatDatum(datum);
    return `Lieferschein ${nummer || 'ohne Nummer'}${am && ` vom ${am}`}`;
}
