import { HintergrundInfo } from '../../ui/info-button';

/** Info-Button zum Leistungsdatum, gleich im Popover und in der Rückfrage vor dem Buchen. */
export function LeistungInfo() {
    return (
        <HintergrundInfo
            titel="Leistungsdatum"
            hintergrund="Das Leistungsdatum steht überall dort im Dokument, wo der Platzhalter sitzt, und geht in die E-Rechnung. Ohne Eintrag meldet die E-Rechnung das Rechnungsdatum."
            wirkung="Der Kunde und das Finanzamt sehen, wann du gearbeitet hast. Nach dem Buchen lässt sich das Datum nicht mehr ändern. Eine Stornorechnung übernimmt es."
        />
    );
}
