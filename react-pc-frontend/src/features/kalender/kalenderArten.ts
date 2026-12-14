import { Cake, CalendarDays, Clock, Flag, GraduationCap, Inbox, Plane, Stethoscope, UserX, type LucideIcon } from 'lucide-react';

/**
 * Die eine Quelle für die Arten im Kalender: Farbe, Lucide-Icon und Name.
 *
 * <p>Gilt für den PC-Kalender (`/kalender`) und die Abwesenheiten im
 * Zeit-Kalender. Die Werte entsprechen dem Handy-Kalender
 * (`react-zeiterfassung/src/features/kalender/typen.ts` und `icons.ts`).
 * Eine neue Art bekommt hier einen Eintrag
 * in {@link KALENDER_ARTEN} und einen Platz in {@link ART_REIHENFOLGE};
 * Legende und Filter folgen von selbst.</p>
 */

/**
 * Abwesenheitsarten, wie sie `/api/abwesenheit/team` liefert. „ABWESEND“ steht
 * statt „KRANKHEIT“, wenn der Betrachter den Grund nicht sehen darf.
 */
export type AbwesenheitArt = 'URLAUB' | 'KRANKHEIT' | 'ABWESEND' | 'FORTBILDUNG' | 'ZEITAUSGLEICH';

/**
 * `ANFRAGE_FRIST` ist der Rückmelde-Termin zu einer Website-Anfrage (`art` am
 * Eintrag aus `/api/kalender`), `GEBURTSTAG` kommt aus `/api/kalender/geburtstage`.
 */
export type KalenderArt = AbwesenheitArt | 'FEIERTAG' | 'TERMIN' | 'ANFRAGE_FRIST' | 'GEBURTSTAG';

export interface KalenderArtInfo {
    bezeichnung: string;
    /** Grundfarbe als Hex, für Farbbalken, Punkte und (aufgehellt) Flächen. */
    farbe: string;
    Icon: LucideIcon;
}

export const STANDARD_TERMINFARBE = '#7c3aed';

export const KALENDER_ARTEN: Record<KalenderArt, KalenderArtInfo> = {
    TERMIN: { bezeichnung: 'Termin', farbe: STANDARD_TERMINFARBE, Icon: CalendarDays },
    ANFRAGE_FRIST: { bezeichnung: 'Website-Anfrage', farbe: '#d946ef', Icon: Inbox },
    GEBURTSTAG: { bezeichnung: 'Geburtstag', farbe: '#6366f1', Icon: Cake },
    URLAUB: { bezeichnung: 'Urlaub', farbe: '#0ea5e9', Icon: Plane },
    KRANKHEIT: { bezeichnung: 'Krankheit', farbe: '#64748b', Icon: Stethoscope },
    ABWESEND: { bezeichnung: 'Abwesend', farbe: '#64748b', Icon: UserX },
    FORTBILDUNG: { bezeichnung: 'Fortbildung', farbe: '#10b981', Icon: GraduationCap },
    ZEITAUSGLEICH: { bezeichnung: 'Zeitausgleich', farbe: '#f59e0b', Icon: Clock },
    FEIERTAG: { bezeichnung: 'Feiertag', farbe: '#f43f5e', Icon: Flag },
};

/** Reihenfolge in der Legende. */
export const ART_REIHENFOLGE: KalenderArt[] = ['TERMIN', 'ANFRAGE_FRIST', 'GEBURTSTAG', 'URLAUB', 'KRANKHEIT', 'ABWESEND', 'FORTBILDUNG', 'ZEITAUSGLEICH', 'FEIERTAG'];

/**
 * Frei wählbare Terminfarben. Rot ist für Feiertage reserviert, Pink für
 * Website-Anfragen; beide fehlen deshalb hier.
 */
export const TERMIN_FARBEN: { wert: string; name: string }[] = [
    { wert: '#7c3aed', name: 'Violett' },
    { wert: '#2563eb', name: 'Blau' },
    { wert: '#0891b2', name: 'Türkis' },
    { wert: '#16a34a', name: 'Grün' },
    { wert: '#ca8a04', name: 'Gelb' },
    { wert: '#ea580c', name: 'Orange' },
];

/**
 * Farbe, in der ein Termin erscheint: die gewählte, wenn sie zur Auswahl
 * gehört; alte rote oder pinke Termine und fehlende Werte werden Violett
 * (wie `terminFarbe()` am Handy).
 */
export function terminAnzeigeFarbe(farbe: string | null | undefined): string {
    const klein = farbe?.toLowerCase();
    return TERMIN_FARBEN.find(f => f.wert === klein)?.wert ?? STANDARD_TERMINFARBE;
}

/** Was `/api/kalender` je Eintrag liefert, soweit es für Art und Farbe zählt. */
interface EintragMitArt {
    art?: string | null;
    farbe?: string | null;
}

/** Rückmelde-Termin einer Website-Anfrage oder normaler Termin (auch ohne Angabe vom älteren Server). */
export function terminArt(eintrag: EintragMitArt): 'TERMIN' | 'ANFRAGE_FRIST' {
    return eintrag.art === 'ANFRAGE_FRIST' ? 'ANFRAGE_FRIST' : 'TERMIN';
}

/** Farbe eines Eintrags aus `/api/kalender`: Website-Anfragen immer pink, sonst die Terminfarbe. */
export function terminFarbe(eintrag: EintragMitArt): string {
    return terminArt(eintrag) === 'ANFRAGE_FRIST' ? KALENDER_ARTEN.ANFRAGE_FRIST.farbe : terminAnzeigeFarbe(eintrag.farbe);
}

/** Leichte Fläche aus einer Grundfarbe (12 % Deckkraft), z. B. für Chips. */
export function farbFlaeche(farbe: string): string {
    return `${farbe}1f`;
}

/** Unbekannte Abwesenheitsarten (neuer Server) zeigen „Abwesend“, nie „Urlaub“. */
export function abwesenheitsArt(typ: string): AbwesenheitArt {
    return typ === 'URLAUB' || typ === 'KRANKHEIT' || typ === 'FORTBILDUNG' || typ === 'ZEITAUSGLEICH' ? typ : 'ABWESEND';
}
