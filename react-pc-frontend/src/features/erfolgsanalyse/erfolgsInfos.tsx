import { HintergrundInfo } from '../../components/ui/info-button';

/** Info-Knöpfe der Erfolgsanalyse: Umsatz-Verlauf, Skonto & Nachlässe, Kassenbons & Barausgaben, feste Kosten, offene Rechnungen, Vergleich mit dem Steuerberater. */

export function UmsatzVerlaufInfo() {
    return (
        <HintergrundInfo
            titel="Wie wird der Umsatz gezählt?"
            hintergrund="Als Umsatz zählen alle Kundenrechnungen, die gebucht oder verschickt sind. Jede zählt mit ihrem Nettobetrag im Monat des Rechnungsdatums, auch wenn sie noch nicht bezahlt ist. Gutschriften ziehen ab. Wird eine Rechnung storniert, zieht die Stornorechnung den Betrag im Monat des Stornos wieder ab."
            wirkung="Die Summe eines Monats ist dieselbe wie in der Rechnungsübersicht (netto). Welche Rechnungen noch nicht bezahlt sind, siehst du unter „Offene Posten“. Umsatzsteuer ist nie enthalten. Als Kleinunternehmer berechnest du keine, dann zählt der volle Rechnungsbetrag."
        />
    );
}

export function KundenabzuegeInfo() {
    return (
        <HintergrundInfo
            titel="Skonto & Nachlässe"
            hintergrund="Hier steht netto, was Kunden bei der Zahlung abgezogen haben: Skonto und Beträge, die du erlassen hast."
            wirkung="Der Umsatz bleibt so hoch wie berechnet, der Abzug mindert „Bleibt übrig“ in dem Monat, in dem der Kunde gezahlt hat."
        />
    );
}

export function KassenbonsInfo() {
    return (
        <HintergrundInfo
            titel="Kassenbons & Barausgaben"
            hintergrund="Hier zählen geprüfte Kassenbons und Barausgaben, zu denen es keine Lieferantenrechnung im Programm gibt, z. B. Tanken oder Baumarkt. Jeder Beleg zählt mit seinem Nettobetrag im Monat des Belegdatums, bei gemischten Bons nur der Anteil für die Firma. Als Kleinunternehmer zählt der Betrag mit Umsatzsteuer."
            wirkung="Diese Ausgaben senken „Bleibt übrig“. Belege, die noch nicht geprüft oder noch nicht bezahlt sind, fehlen hier. Steht die Rechnung schon beim Lieferanten, zählt sie unter „Einkauf“, sobald sie bezahlt ist. Löhne, Privatentnahmen und Geld zwischen Kasse und Bank zählen hier nicht. Doppelt zählt eine Ausgabe, wenn am Bon der Lieferant fehlt oder die Rechnung später mit anderer Nummer kommt, und wenn du sie zusätzlich als feste Kosten einträgst."
        />
    );
}

export function FesteKostenInfo() {
    return (
        <HintergrundInfo
            titel="Feste Kosten"
            hintergrund="Feste Kosten sind Beträge, die regelmäßig vom Konto gehen, ohne dass eine Rechnung oder ein Kassenbon ins Programm kommt, z. B. Miete, Versicherungen oder Kfz-Steuer. Jährliche Beträge verteilt das Programm gleichmäßig auf 12 Monate, vierteljährliche auf 3 Monate."
            wirkung="Die festen Kosten zählen jeden Monat zu den Ausgaben und senken „Bleibt übrig“. Der Stundensatz-Rechner nutzt sie auch, wenn für eine Kostengruppe keine Auswertung vom Steuerberater da ist. Trag nichts ein, wofür schon eine Rechnung oder ein Kassenbon im Programm ist, sonst zählt es doppelt."
        />
    );
}

export function KommtNochReinInfo() {
    return (
        <HintergrundInfo
            titel="Kommt noch rein"
            hintergrund="Summe aller Kundenrechnungen, die noch nicht als bezahlt markiert sind, egal aus welchem Jahr."
            wirkung="Im Umsatz und in „Bleibt übrig“ oben sind sie schon enthalten, weil dort jede gestellte Rechnung zählt. Hier siehst du, wie viel Geld davon noch aufs Konto kommt. Umsatzsteuer ist enthalten, wenn sie auf der Rechnung steht."
        />
    );
}

export function SteuerberaterVergleichInfo() {
    return (
        <HintergrundInfo
            titel="Zum Vergleich: dein Steuerberater"
            hintergrund="Das Programm liest aus der neuesten Auswertung deines Steuerberaters das Ergebnis vor Steuern seit Jahresbeginn."
            wirkung="Kleine Unterschiede sind normal: Das Programm zählt Rechnungen nach Rechnungsdatum, der Steuerberater nach Buchung. Abschreibungen für große Anschaffungen bucht er oft erst zum Jahresende, dann sinkt sein Ergebnis noch. Verglichen werden dieselben Monate. Ist der Unterschied groß, fehlen meist feste Kosten oder Belege sind noch nicht geprüft."
        />
    );
}
