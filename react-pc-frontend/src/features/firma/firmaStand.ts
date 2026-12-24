import type { FirmaThemen } from './firmaThemen';
import type { FirmenEntwurf } from './firmaTypen';

const gefuellt = (wert: string | null | undefined): string => wert?.trim() ?? '';

function bankStand(iban: string, bankName: string): string {
    if (!iban) return 'IBAN fehlt';
    return bankName || `IBAN endet auf ${iban.replace(/\s/g, '').slice(-4)}`;
}

/** Leise Stand-Zeile je Thema im Reiter „Firmendaten“, aus dem gespeicherten Stand. */
export function firmaStand(firma: FirmenEntwurf): Record<FirmaThemen['firma'], string> {
    const steuernummerDa = gefuellt(firma.steuernummer) || gefuellt(firma.ustIdNr);
    return {
        anschrift: gefuellt(firma.firmenname) ? gefuellt(firma.ort) || 'Ort fehlt' : 'Firmenname fehlt',
        kontakt: gefuellt(firma.email) || gefuellt(firma.telefon) || 'Noch nichts eingetragen',
        logo: firma.logoDateiname ? 'Logo hinterlegt' : 'Kein Logo',
        steuer: firma.kleinunternehmer ? 'Kleinunternehmer' : steuernummerDa ? 'Mit Umsatzsteuer' : 'Steuernummer fehlt',
        bank: bankStand(gefuellt(firma.iban), gefuellt(firma.bankName)),
        mahnverfahren: firma.mahnverfahrenAktiv ? 'Eingeschaltet' : 'Ausgeschaltet',
    };
}
