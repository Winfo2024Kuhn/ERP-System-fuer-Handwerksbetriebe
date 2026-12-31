import { kategorieAusZahlungsart } from '../../../components/kasse/zahlungsartRegeln';
import type { Beleg, BelegKategorie } from '../../../types';

/** Reine Regeln: Wo landet der Beleg beim Speichern, und was macht das mit dem Kassenstand? */

const KASSENBUCHUNGEN: BelegKategorie[] = ['KASSE_EINNAHME', 'KASSE_AUSGABE', 'PRIVATENTNAHME', 'PRIVATEINLAGE'];
const AUSGABEN: BelegKategorie[] = ['KASSE_AUSGABE', 'PRIVATENTNAHME'];

/** Eingenommenes Bargeld bleibt bar; der Server lehnt alles andere ab. */
export const istBareinnahme = (beleg: Beleg) => beleg.belegKategorie === 'KASSE_EINNAHME';

/** Bareinnahmen, Privates und Umbuchungen behalten ihre Kategorie, egal welche Zahlungsart gewählt ist. */
export function hatFesteKategorie(beleg: Beleg): boolean {
    return beleg.istUmbuchung === true || istBareinnahme(beleg) || beleg.belegKategorie === 'PRIVATEINLAGE' || beleg.belegKategorie === 'PRIVATENTNAHME';
}

/** Kategorie, mit der der Beleg gespeichert wird: Sie folgt der Zahlungsart. Selbst angelegte Zahlungsarten sind nie bar. */
export function kategorieBeimSpeichern(beleg: Beleg, zahlungsart: string): BelegKategorie {
    if (hatFesteKategorie(beleg) || !zahlungsart.trim()) return beleg.belegKategorie;
    return kategorieAusZahlungsart(zahlungsart) ?? 'SONSTIGER_BELEG';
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
