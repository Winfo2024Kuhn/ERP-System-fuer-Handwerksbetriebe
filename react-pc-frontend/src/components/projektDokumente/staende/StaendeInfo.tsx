import { HintergrundInfo } from '../../ui/info-button';

/** Info-Knopf neben „Frühere Stände“, gleicher Text beim Hochladen und in der Ansicht. */
export function StaendeInfo() {
    return (
        <HintergrundInfo
            titel="Frühere Stände"
            hintergrund="Speicherst du die Datei in Excel, HiCAD oder Tenado, merkt das Programm das von selbst. Ist sie rund 10 Minuten nicht mehr neu gespeichert worden, hebt es sie als neuen Stand auf. Mehrmals speichern hintereinander ergibt also nur einen Stand."
            wirkung="Es gibt immer die fünf letzten Stände, der aktuelle zählt mit. Kommt ein neuer dazu, fällt der älteste weg. Jeder Stand ist eine ganze Datei, das braucht bis zu fünfmal so viel Speicher zusätzlich. Wer geändert hat, kann das Programm nicht anzeigen."
        />
    );
}
