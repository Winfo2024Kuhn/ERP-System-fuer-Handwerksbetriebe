import { HintergrundInfo } from '../../../components/ui/info-button';

/** Erklärung zur Überweisungsdatei; an der Sammelleiste und im Dialogtitel. */
export function UeberweisungInfo() {
    return (
        <HintergrundInfo
            titel="Überweisung herunterladen"
            hintergrund="Das Programm erstellt eine Datei für dein Onlinebanking (SEPA-Sammelüberweisung). Es wird kein Geld bewegt und nichts an die Bank geschickt."
            wirkung="Du lädst die Datei im Onlinebanking hoch (Sparkasse: „Vorlage Sammelüberweisung importieren“) und gibst sie dort frei. Läuft eine Skontofrist bis zum Ausführungsdatum, ist der Betrag mit Skonto vorbelegt. Rechnungen ohne bestätigte Bankverbindung, nicht genehmigte, zurückgestellte, Gutschriften und Lastschriften bleiben draußen."
        />
    );
}
