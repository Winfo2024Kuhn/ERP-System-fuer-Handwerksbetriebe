import type { ReiterKennzeichen } from '../ui/reiter';

/** Ein Eintrag im Themen-Verzeichnis links. */
export interface ThemenEintrag {
    id: string;
    label: string;
    /** Leise Zeile darunter mit dem aktuellen Stand, z. B. „verfällt nach dem 31. März“. Fehlt sie, steht nur der Name da. */
    stand?: string;
    kennzeichen?: ReiterKennzeichen;
}

export interface ThemenGruppe {
    /** Überschrift über den Einträgen. Ohne Titel stehen sie direkt da. */
    titel?: string;
    eintraege: ThemenEintrag[];
}

export const alleThemen = (gruppen: readonly ThemenGruppe[]): ThemenEintrag[] => gruppen.flatMap((g) => g.eintraege);

/** Thema aus der Adresse: Unbekanntes oder Fehlendes führt zum ersten Thema. */
export function loeseThemaAuf(gruppen: readonly ThemenGruppe[], gewuenscht: string | null | undefined): string {
    const themen = alleThemen(gruppen);
    return (themen.find((t) => t.id === gewuenscht) ?? themen[0])?.id ?? '';
}
