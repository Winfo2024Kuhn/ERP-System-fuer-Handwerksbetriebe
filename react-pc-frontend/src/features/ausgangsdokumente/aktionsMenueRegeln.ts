import type { AusgangsGeschaeftsDokument } from '../../types';
import { istRechnungsTyp } from './stornoRegeln';

type MenueDok = Pick<AusgangsGeschaeftsDokument, 'typ' | 'gebucht' | 'storniert' | 'versandDatum' | 'digitalAngenommen'>;

/** Gutschrift gibt es nur zu gebuchten, nicht stornierten Rechnungen. */
export function kannGutschriftErstellen(dok: Pick<MenueDok, 'typ' | 'gebucht' | 'storniert'>): boolean {
    return dok.gebucht && !dok.storniert && istRechnungsTyp(dok.typ);
}

/**
 * Projekt: Löschen nur bei Entwürfen (GoBD: nicht gebucht, nicht versandt, nicht digital
 * angenommen, nicht storniert) und nie bei einer Stornorechnung.
 */
export function loeschbarImProjekt(dok: MenueDok): boolean {
    return !dok.gebucht && !dok.versandDatum && !dok.digitalAngenommen && !dok.storniert && dok.typ !== 'STORNO';
}

/** Anfrage: wie im Projekt, aber Rechnungen und Gutschriften werden hier nie gelöscht. */
export function loeschbarInAnfrage(dok: MenueDok): boolean {
    return loeschbarImProjekt(dok) && !istRechnungsTyp(dok.typ) && dok.typ !== 'GUTSCHRIFT';
}
