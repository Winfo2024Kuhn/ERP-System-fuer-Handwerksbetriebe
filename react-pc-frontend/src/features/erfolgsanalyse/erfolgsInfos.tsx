import { HintergrundInfo } from '../../components/ui/info-button';

/** Info-Knöpfe der Erfolgsanalyse rund um feste Kosten und den Vergleich mit dem Steuerberater. */

export function FesteKostenInfo() {
    return (
        <HintergrundInfo
            titel="Feste Kosten"
            hintergrund="Feste Kosten sind Beträge, die regelmäßig vom Konto gehen, ohne dass eine Rechnung ins Programm kommt, z. B. Miete, Versicherungen oder Kfz-Steuer. Jährliche Beträge verteilt das Programm gleichmäßig auf 12 Monate, vierteljährliche auf 3 Monate."
            wirkung="Die festen Kosten werden jeden Monat vom Gewinn abgezogen. Der Stundensatz-Rechner nutzt sie auch, wenn für eine Kostengruppe keine Auswertung vom Steuerberater da ist. Bereits eingetragene Rechnungen ändern sich nicht."
        />
    );
}

export function KommtNochReinInfo() {
    return (
        <HintergrundInfo
            titel="Kommt noch rein"
            hintergrund="Summe aller Kundenrechnungen, die noch nicht als bezahlt markiert sind, egal aus welchem Jahr."
            wirkung="Ändert den Gewinn nicht. Zählt erst, wenn die Rechnung bezahlt ist."
        />
    );
}

export function SteuerberaterVergleichInfo() {
    return (
        <HintergrundInfo
            titel="Zum Vergleich: Ihr Steuerberater"
            hintergrund="Das Programm liest aus der neuesten Auswertung Ihres Steuerberaters das Ergebnis vor Steuern seit Jahresbeginn."
            wirkung="Kleine Unterschiede sind normal: Das Programm zählt Rechnungen nach Rechnungsdatum, der Steuerberater nach Buchung. Abschreibungen für große Anschaffungen bucht er oft erst zum Jahresende, dann sinkt sein Ergebnis noch. Verglichen werden dieselben Monate. Ist der Unterschied groß, fehlen meist feste Kosten."
        />
    );
}
