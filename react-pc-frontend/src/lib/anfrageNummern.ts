/** Nummern, die an einer Anfrage hängen können. */
export interface AnfrageMitNummern {
    /** Eigene Nummer der Anfrage; nur da, wenn der Betrieb für Anfragen Nummern eingestellt hat. */
    anfragenummer?: string | null;
    /** Trotz des Namens die Nummer des Angebots zur Anfrage. */
    anfragesnummer?: string | null;
}

export interface BeschrifteteNummer {
    bezeichnung: 'Anfragenummer' | 'Angebotsnummer';
    nummer: string;
}

/**
 * Nummern einer Anfrage zum Anzeigen, eigene Nummer zuerst.
 * Ohne eigene Nummer gilt wie seit jeher die Angebotsnummer als Nummer der Anfrage.
 */
export function anfrageNummern({ anfragenummer, anfragesnummer }: AnfrageMitNummern): BeschrifteteNummer[] {
    if (!anfragenummer) return anfragesnummer ? [{ bezeichnung: 'Anfragenummer', nummer: anfragesnummer }] : [];
    const eigene: BeschrifteteNummer = { bezeichnung: 'Anfragenummer', nummer: anfragenummer };
    return anfragesnummer ? [eigene, { bezeichnung: 'Angebotsnummer', nummer: anfragesnummer }] : [eigene];
}

/** Dieselben Nummern als eine Zeile; beschriftet nur, wenn es zwei sind. Leer ohne Nummer. */
export function anfrageNummernText(anfrage: AnfrageMitNummern): string {
    const nummern = anfrageNummern(anfrage);
    return nummern.length > 1
        ? nummern.map(({ bezeichnung, nummer }) => `${bezeichnung} ${nummer}`).join(' · ')
        : nummern[0]?.nummer ?? '';
}
