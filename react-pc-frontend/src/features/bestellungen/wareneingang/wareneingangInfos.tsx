import { HintergrundInfo } from '../../../components/ui/info-button';

/** Erklärungen zum Wareneingang an einer Stelle, damit in Bestellungen, Projekt und Offene Posten dasselbe steht. */

export function WareneingangInfo() {
    return (
        <HintergrundInfo
            titel="Wareneingang"
            hintergrund="Die Werkstatt prüft Ware am Handy unter „Ware angekommen“. Das Programm vergleicht dabei Bestellung und Lieferschein."
            wirkung="Hier siehst du jede Lieferung mit Ergebnis, Prüfer und Fotos. Solange eine Reklamation offen ist oder berechnete Ware fehlt, wird die Rechnung zurückgestellt."
        />
    );
}

export function MangelKlaerenInfo() {
    return (
        <HintergrundInfo
            titel="Mangel klären"
            hintergrund="Die Reklamation wird abgeschlossen. Wer das wann entschieden hat, steht danach im Verlauf."
            wirkung="Ist sonst nichts offen, ist die Rechnung wieder frei. An den Lieferanten geht dabei nichts raus."
        />
    );
}

export function KontrolleBerichtigenInfo() {
    return (
        <HintergrundInfo
            titel="Kontrolle berichtigen"
            hintergrund="Der alte Wert bleibt mit Name, Zeitpunkt und Grund im Verlauf stehen."
            wirkung="Meldest du einen Mangel, entsteht eine Reklamation. Nimmst du den letzten offenen Mangel weg, wird sie storniert. Änderst du nach dem Klären Menge oder Mangel, entsteht eine neue. Eine andere Bemerkung ändert daran nichts."
        />
    );
}

export function ZurueckgestelltInfo() {
    return (
        <HintergrundInfo
            titel="Zurückgestellt"
            hintergrund="Das Programm vergleicht die Rechnung mit dem, was angekommen ist. Ist es sich bei einer Position nicht sicher, stellt es wegen fehlender Ware nichts zurück."
            wirkung="Zurückgestellte Rechnungen kommen nicht in die Sammelüberweisung. Einzeln bezahlen kannst du sie trotzdem, zum Beispiel wegen Skonto."
        />
    );
}
