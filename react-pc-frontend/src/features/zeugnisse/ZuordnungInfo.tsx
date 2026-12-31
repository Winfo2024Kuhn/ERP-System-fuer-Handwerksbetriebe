import { HintergrundInfo } from '../../components/ui/info-button';

/** Erklärt, wie Zeugnisse zu Positionen und damit zu Projekten finden. */
export function ZuordnungInfo() {
    return (
        <HintergrundInfo
            titel="Zuordnung zu Positionen"
            hintergrund="Das Programm vergleicht Charge, Artikelnummer, Werkstoff, Abmessung und Form mit dem Lieferschein und der Rechnung. Nur wenn genau eine Position passt, ordnet es selbst zu. Sonst macht es einen Vorschlag."
            wirkung="Über die Position kommt das Zeugnis zum Projekt. Buchst du die Position auf ein anderes Projekt um, zieht das Zeugnis mit. Deine eigene Auswahl geht immer vor."
        />
    );
}
