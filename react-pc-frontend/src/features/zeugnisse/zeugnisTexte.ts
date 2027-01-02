/** Anzeigetexte rund um Werkstoffzeugnisse. */
import { formatMenge } from '../../components/zuordnung/positionen';
import { formatDatum } from '../../lib/datum';
import { seitenAlsText } from '../../lib/pdfSeiten';
import type { PositionRef, Zeile, Zuordnung } from './zeugnisTypen';

export const KEIN_MATERIAL = 'Noch kein Material eingetragen.';

/** Liste aus „1-2,4“ mit Leerzeichen, damit sie umbrechen kann. */
const luftig = (seiten: string) => seiten.replaceAll(',', ', ');

/** Seiten, die niemand einem Zeugnis zugeordnet hat; `null`, wenn keine offen ist. */
export function offeneSeitenText(seiten: number[]): string | null {
    if (seiten.length === 0) return null;
    if (seiten.length === 1) return `Seite ${seiten[0]} gehört zu keinem Zeugnis.`;
    return `Die Seiten ${luftig(seitenAlsText(seiten))} gehören zu keinem Zeugnis.`;
}

export function seitenText(seiten: string | null): string {
    if (!seiten) return 'Ganze Datei';
    return /[-,]/.test(seiten) ? `Seiten ${luftig(seiten)}` : `Seite ${seiten}`;
}

/** „Max Mustermann am 02.11.2026“, soweit bekannt. */
export function vonAmText(von: string | null, am: string | null): string {
    return [von, am && `am ${formatDatum(am)}`].filter(Boolean).join(' ');
}

/** Wie eine Zeile zugeordnet ist, von Hand mit Name und Datum. */
export function zuordnungText({ stand, herkunft, von, am }: Zuordnung): string {
    if (stand === 'VORSCHLAG') return 'Vorschlag';
    if (stand === 'OFFEN') return 'Noch keine passende Position gefunden';
    const text = stand === 'KEINE' ? 'Gehört zu keiner Position' : herkunft === 'HAND' ? 'Von Hand zugeordnet' : 'Automatisch zugeordnet';
    return [text, vonAmText(von, am)].filter(Boolean).join(', ');
}

/** Nur auf dem Lieferschein gefunden: Ohne Rechnungsposition kommt das Zeugnis nicht ins Projekt. */
export const rechnungFehlt = ({ zuordnung: { stand, positionen } }: Zeile): boolean =>
    stand === 'ZUGEORDNET' && positionen.length > 0 && positionen.every(p => p.dokumentTyp === 'LIEFERSCHEIN');

/** „Rechnung RE-2026-100, Pos. 1“ */
export function belegPositionText({ dokumentTyp, dokumentNummer, positionNr }: PositionRef): string {
    return `${[dokumentTyp === 'RECHNUNG' ? 'Rechnung' : 'Lieferschein', dokumentNummer].filter(Boolean).join(' ')}, Pos. ${positionNr}`;
}

export const positionText = (position: PositionRef): string => `${belegPositionText(position)}: ${position.bezeichnung}`;

interface Angaben {
    werkstoff: string | null;
    charge: string | null;
    abmessung: string | null;
    menge: number | null;
    einheit: string | null;
}

/** „S235JR · Charge 123456 · 50 x 5 · 12 Stk“, Fehlendes fällt weg. Zahl und Einheit bleiben in einer Zeile. */
export function angabenText({ werkstoff, charge, abmessung, menge, einheit }: Angaben): string {
    return [
        werkstoff?.trim(),
        charge?.trim() && `Charge ${charge.trim()}`,
        abmessung?.trim(),
        menge != null && [formatMenge(menge), einheit].filter(Boolean).join('\u00a0'),
    ].filter(Boolean).join(' · ');
}

export function wartendeText(anzahl: number): string {
    return anzahl === 1 ? '1 Zeugnis wartet auf deine Zuordnung' : `${anzahl} Zeugnisse warten auf deine Zuordnung`;
}

/** Neu ausgelesene Rechnungen: was zu tun ist und wo (Abschnitt im Projekt, siehe `ProjektEditor`). */
export function neuAufteilenText(anzahl: number): string {
    const anfang = anzahl === 1 ? 'Eine Rechnung dieses Projekts wurde neu ausgelesen.' : `${anzahl} Rechnungen dieses Projekts wurden neu ausgelesen.`;
    return `${anfang} Teile sie neu auf, im Reiter „Geschäftsdokumente“ unter „Eingangsrechnungen“ mit „Bearbeiten“. Bis dahin können hier Zeugnisse fehlen oder zu viele stehen.`;
}
