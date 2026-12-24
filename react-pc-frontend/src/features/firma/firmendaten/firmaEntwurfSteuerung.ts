import type { FirmaAendern, FirmenEntwurf } from '../firmaTypen';

/** Der eine Entwurf der Firmendaten: Alle Themen ändern und speichern denselben. */
export interface FirmaEntwurfSteuerung {
    firma: FirmenEntwurf;
    aendern: FirmaAendern;
    ungespeichert: boolean;
    speichert: boolean;
    verwerfen: () => void;
    onSpeichern: () => void;
}
