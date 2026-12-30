// Regeln rund um das Austrittsdatum (letzter Arbeitstag). Am Tag danach stellt der Server den Mitarbeiter auf nicht aktiv.
import { formatDatum } from '../../lib/datum';

interface AustrittsStand {
    austrittsdatum?: string | null;
    aktiv?: boolean;
}

const vorbei = (datum: string | null | undefined, heute: string): boolean => !!datum && datum < heute;

/** Ein vergangenes Datum wirkt sofort beim Speichern; das steht vorher am Feld. */
export function austrittHinweis({ austrittsdatum, aktiv = true }: AustrittsStand, heute: string): string | null {
    return aktiv && vorbei(austrittsdatum, heute) ? 'Das Datum ist schon vorbei. Mit dem Speichern ist der Mitarbeiter nicht mehr aktiv.' : null;
}

/** Schalter „Aktiv“: Beim Wiedereinschalten kommt ein vergangenes Austrittsdatum heraus, sonst lehnt der Server ab. */
export function setzeAktiv({ austrittsdatum }: AustrittsStand, aktiv: boolean, heute: string): { aktiv: boolean; austrittsdatum?: null } {
    return aktiv && vorbei(austrittsdatum, heute) ? { aktiv, austrittsdatum: null } : { aktiv };
}

/** Meldung wie vom Server, damit sie schon vor dem Speichern kommt. */
export function pruefeAustritt(eintritt: string | null | undefined, austritt: string | null | undefined): string | null {
    return eintritt && austritt && austritt < eintritt ? 'Das Austrittsdatum liegt vor dem Eintrittsdatum.' : null;
}

/** Kennzeichen auf der Karte: „bis 31.01.2027“, solange der Mitarbeiter noch da ist. */
export function austrittBis({ austrittsdatum, aktiv = true }: AustrittsStand, heute: string): string | null {
    return aktiv && austrittsdatum && !vorbei(austrittsdatum, heute) ? `bis ${formatDatum(austrittsdatum)}` : null;
}
