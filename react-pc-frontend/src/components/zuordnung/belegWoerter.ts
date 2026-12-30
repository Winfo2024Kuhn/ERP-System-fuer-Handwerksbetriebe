/** Wie der Zuordnungsdialog den Beleg nennt. */
export interface BelegWoerter {
    name: string;
    daten: string;
    nummer: string;
    /** Eine Gutschrift senkt die Kosten; ihre Beträge stehen im Dialog ohne Minus. */
    mindert: boolean;
}

const RECHNUNG: BelegWoerter = { name: 'Rechnung', daten: 'Rechnungsdaten', nummer: 'Rechnungsnr.:', mindert: false };
const GUTSCHRIFT: BelegWoerter = { name: 'Gutschrift', daten: 'Daten der Gutschrift', nummer: 'Nummer:', mindert: true };
const BELEG: BelegWoerter = { name: 'Beleg', daten: 'Belegdaten', nummer: 'Belegnummer:', mindert: false };

export function belegWoerter(istBeleg: boolean, dokumentTyp: string | null | undefined): BelegWoerter {
    if (istBeleg) return BELEG;
    return dokumentTyp === 'GUTSCHRIFT' ? GUTSCHRIFT : RECHNUNG;
}
