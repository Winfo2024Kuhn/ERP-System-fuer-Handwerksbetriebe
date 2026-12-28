/** Bankverbindung, die beim Auslesen auf der Rechnung stand (`bankkonto` aus `/dokumente/analyze`). */
export interface RechnungsBankkonto {
    iban: string;
    bic: string | null;
    kontoinhaber: string | null;
    quelle: 'KI' | 'ZUGFERD' | 'XRECHNUNG';
}
