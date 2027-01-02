import { InfoAbschnitt, InfoButton } from '../../../components/ui/info-button';

/** Erklärt, was der Haken „Bezahlt“ am Projekt auslöst (AusgangsGeschaeftsDokumentService). */
export function BezahltInfo() {
    return <InfoButton titel="Haken „Bezahlt“">
        <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Du trägst ein, wann das Geld gekommen ist, und das Programm zeigt, wie viel auf dem Konto sein muss. Danach verschwindet die Rechnung aus den offenen Posten (über „Bezahlte anzeigen“ siehst du sie weiter). Dann prüft das Programm das ganze Projekt: Sind alle Rechnungen geschrieben und gebucht, ist keine mehr offen und deckt das bezahlte Geld samt Skonto und erlassenem Rest den Auftragspreis, gilt das Projekt als bezahlt und wird automatisch beendet.</p>
        </InfoAbschnitt>
        <InfoAbschnitt titel="Was bewirkt das?">
            <p>Die Rechnung selbst (Betrag, PDF) ändert sich nicht, und der Kunde bekommt nichts geschickt. Hast du das Projekt von Hand beendet oder wieder geöffnet, bleibt es dabei.</p>
        </InfoAbschnitt>
    </InfoButton>;
}

/** Erklärt den Schalter „Bezahlte anzeigen“ und was das Herausnehmen des Hakens bewirkt. */
export function BezahlteAnzeigenInfo() {
    return <InfoButton titel="Bezahlte anzeigen">
        <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Zeigt zusätzlich die Kundenrechnungen der letzten 12 Monate, die schon als bezahlt markiert sind. Stornierte Rechnungen erscheinen hier nicht.</p>
        </InfoAbschnitt>
        <InfoAbschnitt titel="Was bewirkt das?">
            <p>Nimmst du den Haken „Bezahlt“ heraus, ist die Rechnung wieder offen: Sie steht wieder in den offenen Posten, kann wieder gemahnt werden, und ein Projekt, das dadurch nicht mehr voll bezahlt ist, gilt wieder als offen. Datum und Betrag der Zahlung werden gelöscht. Die Rechnung selbst und ihre Nummer bleiben unverändert.</p>
        </InfoAbschnitt>
    </InfoButton>;
}
