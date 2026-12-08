import { HintergrundInfo } from '../../../ui/info-button';

/** Info-Knöpfe zu den Abteilungsrechten „Finanzen & Controlling“ und „Löhne & Lohnabrechnungen“. */

export function FinanzenRechtInfo() {
    return (
        <HintergrundInfo
            titel="Darf „Finanzen & Controlling“ sehen"
            hintergrund="Ist der Schalter aus, verschwindet der ganze Bereich Finanzen & Controlling (Offene Posten, Rechnungen, Belege & Kasse, Mietabrechnung, Erfolgsanalyse, Kostenstellen) für alle Mitarbeiter dieser Abteilung. Das Programm gibt die Zahlen dann auch über einen direkten Link nicht heraus."
            wirkung="Admins und der Geschäftsführer sehen den Bereich immer. Lohnbeträge sehen trotzdem nur Admins, der Geschäftsführer und Abteilungen mit „Darf Löhne & Lohnabrechnungen sehen“. Rechnungen im Projekt bleiben für alle sichtbar wie bisher."
        />
    );
}

export function LohnRechtInfo() {
    return (
        <HintergrundInfo
            titel="Darf Löhne & Lohnabrechnungen sehen"
            hintergrund="Mitarbeiter dieser Abteilung sehen und bearbeiten Löhne: Lohnabrechnungen, Stundenlöhne und Monatslöhne in den Mitarbeiter-Stammdaten und die Lohnkosten in der Erfolgsanalyse, auch ohne Admin zu sein."
            wirkung="Sie können Löhne auch ändern. Admins und der Geschäftsführer sehen Löhne immer. In der Handy-App sind Löhne nie sichtbar. Ob jemand Geschäftsführer ist und zu welchen Abteilungen er gehört, ändern weiter nur Admins."
        />
    );
}
