import { HintergrundInfo } from '../../../components/ui/info-button';

/** Info-Knöpfe unter Firma → Unfallversicherung; Texte an einer Stelle, damit sie zum Server-Verhalten passen. */

export const KalkulationssatzInfo = () => (
    <HintergrundInfo
        titel="Satz für die Kalkulation"
        hintergrund="Mit diesem Satz rechnet das Programm den BG-Beitrag für alle Jahre ohne eigenen Bescheid hoch, im Stundensatz-Rechner und in der Erfolgsanalyse. Gibt es Bescheide, gilt der Satz aus dem letzten Bescheid davor. Gibt es davor keinen, der aus dem nächsten danach."
        wirkung="Stundensatz-Rechner und Erfolgsanalyse rechnen beim nächsten Öffnen mit diesem Satz. Jahre mit eigenem Bescheid ändern sich dadurch nicht."
    />
);

export const BeitraegeJeJahrInfo = () => (
    <HintergrundInfo
        titel="Beiträge je Jahr"
        hintergrund="Die Löhne je Jahr zählt das Programm aus deinen Lohnabrechnungen zusammen. Hochgerechnet heißt: Löhne mal Satz, so wie ohne Bescheid gerechnet würde. Den echten Beitrag schickt die BG einmal im Jahr mit dem Beitragsbescheid, meist im Frühjahr für das Vorjahr."
        wirkung="Ist für ein Jahr ein Bescheid eingetragen, zählt die Erfolgsanalyse für dieses Jahr genau den Betrag aus dem Bescheid, verteilt nach den Löhnen der Monate. Der Stundensatz-Rechner nimmt den Satz aus dem Bescheid, auch für die folgenden Jahre ohne eigenen Bescheid."
    />
);

export const BeitragInfo = () => (
    <HintergrundInfo
        titel="Beitrag laut Bescheid"
        hintergrund="Der Gesamtbetrag, den die BG für dieses Jahr festsetzt, mit allen Zuschlägen und Umlagen. Ein Vorschuss für das nächste Jahr gehört nicht dazu."
        wirkung="Genau dieser Betrag erscheint in der Erfolgsanalyse als BG-Anteil des Jahres."
    />
);

export const LohnsummeInfo = () => (
    <HintergrundInfo
        titel="Lohnsumme laut Bescheid"
        hintergrund="Vorausgefüllt mit den Bruttolöhnen aus deinen Lohnabrechnungen. Die BG zählt je Person nur bis zu einer Obergrenze (Höchstjahresarbeitsverdienst), deshalb steht auf dem Bescheid oft eine kleinere Summe."
        wirkung="Beitrag geteilt durch diese Lohnsumme ergibt den Satz, mit dem künftig kalkuliert wird. Mit der Summe vom Bescheid stimmt der Satz am genauesten."
    />
);

export const KiAuslesenInfo = () => (
    <HintergrundInfo
        titel="Mit KI auslesen"
        hintergrund="Die PDF geht an den KI-Anbieter aus deinen Einstellungen. Die KI liest Jahr, Beitrag und Lohnsumme und füllt die Felder aus. Gespeichert wird erst, wenn du auf „Speichern“ klickst."
        wirkung="Spart das Abtippen. Bitte die Werte mit dem Bescheid vergleichen."
    />
);

export const FassungenInfo = () => (
    <HintergrundInfo
        titel="Korrigieren und frühere Fassungen"
        hintergrund="Beim Korrigieren oder bei einem Korrekturbescheid speichert das Programm den bisherigen Stand samt PDF als frühere Fassung. Gelöscht wird nichts."
        wirkung="Erfolgsanalyse und Stundensatz-Rechner rechnen sofort mit den neuen Werten."
    />
);
