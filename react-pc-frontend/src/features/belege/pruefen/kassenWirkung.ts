import { kategorieAusZahlungsart } from '../../../components/kasse/zahlungsartRegeln';
import type { Beleg, BelegKategorie } from '../../../types';

/** Reine Regeln: Wo landet der Beleg beim Speichern, und was macht das mit dem Kassenstand? */

const KASSENBUCHUNGEN: BelegKategorie[] = ['KASSE_EINNAHME', 'KASSE_AUSGABE', 'PRIVATENTNAHME', 'PRIVATEINLAGE'];
const AUSGABEN: BelegKategorie[] = ['KASSE_AUSGABE', 'PRIVATENTNAHME'];

/** Privates und Umbuchungen behalten ihre Kategorie, egal welche Zahlungsart gewählt ist. */
export function hatFesteKategorie(beleg: Beleg): boolean {
    return beleg.istUmbuchung === true || beleg.belegKategorie === 'PRIVATEINLAGE' || beleg.belegKategorie === 'PRIVATENTNAHME';
}

/** Kategorie, mit der der Beleg gespeichert wird: Sie folgt der gewählten Zahlungsart. */
export function kategorieBeimSpeichern(beleg: Beleg, zahlungsart: string): BelegKategorie {
    if (hatFesteKategorie(beleg)) return beleg.belegKategorie;
    return kategorieAusZahlungsart(zahlungsart, beleg.belegKategorie !== 'KASSE_EINNAHME') ?? beleg.belegKategorie;
}

export function laeuftUeberKasse(kategorie: BelegKategorie): boolean {
    return KASSENBUCHUNGEN.includes(kategorie);
}

/** Kassenstand nach dem Prüfen. Was der Beleg schon in der Kasse bewegt hat, wird vorher herausgerechnet. */
export function kassenstandDanach(saldo: number, beleg: Beleg, kategorie: BelegKategorie, brutto: number): number {
    const wirkung = (k: BelegKategorie, betrag: number) => !laeuftUeberKasse(k) ? 0 : AUSGABEN.includes(k) ? -betrag : betrag;
    const bisher = beleg.status === 'VALIDIERT' ? wirkung(beleg.belegKategorie, beleg.betragBrutto ?? 0) : 0;
    return saldo - bisher + wirkung(kategorie, brutto);
}
