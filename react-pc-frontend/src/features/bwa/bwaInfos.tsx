import { HintergrundInfo as Info } from '../../components/ui/info-button';

/** Info-Knöpfe rund um die BWA. */

export const VonHandGeaendertInfo = () => (
    <Info
        titel="von Hand geändert"
        hintergrund="Zeilen, die du hinzufügst oder änderst, sind markiert. Liest das Programm die BWA neu, bleiben sie unverändert."
        wirkung="Deine Korrekturen gehen nicht verloren. Gelöschte gelesene Zeilen kommen beim nächsten „Neu lesen“ allerdings wieder."
    />
);

export const WeggelassenInfo = () => (
    <Info
        titel="Was wird beim Lesen weggelassen?"
        hintergrund="Lohn- und Gehaltskonten, Privatkonten, Erlöse und Material werden beim Lesen weggelassen und nicht gespeichert."
        wirkung="In kleinen Betrieben könnte man daran ablesen, was einzelne Leute verdienen. Die Lohnkosten holt der Rechner aus den Lohnabrechnungen, Material rechnest du direkt beim Auftrag ab."
    />
);

export const BwaListeInfo = () => (
    <Info
        titel="BWA und Auswertungen"
        hintergrund="Der Steuerberater schickt oft zwei Dateien pro Monat. Für den Stundensatz zählt nur die Summen- und Saldenliste, weil darin jedes Konto steht. Die Auswertung, zum Beispiel der Vorjahresvergleich, bleibt als PDF abgelegt."
        wirkung="Die Art lässt sich je Datei ändern, falls das Programm sie falsch erkannt hat."
    />
);
