import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

/**
 * Alle Info-Knöpfe der KI-Einstellungen an einer Stelle. Die Texte müssen zum
 * tatsächlichen Verhalten des Servers passen – wer dort etwas ändert, findet
 * hier alle Erklärungen, die mitwandern müssen.
 */

/** Neben dem Statuskasten oben: Was heißt „KI-Funktionen an/aus“? */
export function KiFunktionenInfo() {
    return (
        <InfoButton titel="KI-Funktionen">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Mit Schlüssel schickt das Programm Belege, Texte und Sprachaufnahmen zum Lesen und für
                    Vorschläge an den gewählten KI-Anbieter. Ohne Schlüssel verlässt nichts davon den Betrieb.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Mit Schlüssel stehen die eingeschalteten KI-Funktionen allen Benutzern zur Verfügung, am PC und in der Handy-App.</li>
                    <li>
                        Einige Funktionen bleiben auch mit Schlüssel aus, bis du sie unter „Funktionen“ einschaltest. Das ist keine
                        Störung. Der Kasten wird nur gelb, wenn eine eingeschaltete Funktion nicht läuft.
                    </li>
                    <li>Ohne Schlüssel sind KI-Knöpfe gesperrt oder ausgeblendet. Angebote, Rechnungen, Zeiterfassung und E-Mails funktionieren unverändert.</li>
                    <li>Schon ausgelesene Belege und gespeicherte Texte bleiben erhalten.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben der Überschrift „KI-Anbieter“. */
export function KiAnbieterInfo() {
    return (
        <InfoButton titel="KI-Anbieter">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Wenn eine KI-Funktion läuft (zum Beispiel eine Rechnung auslesen), schickt das Programm genau
                    diesen Inhalt (das Dokument, das Bild oder den Text) an den gewählten Anbieter. Der wertet ihn aus
                    und schickt das Ergebnis zurück. Gespeichert wird das Ergebnis nur in deinem Programm.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Der Wechsel gilt sofort für alle neuen Anfragen, ohne Neustart. Schon ausgelesene Dokumente
                    bleiben, wie sie sind. Mistral verarbeitet die Daten nach eigener Angabe in der EU, Google Gemini
                    auch außerhalb der EU.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben dem Schalter „Ersatz-Anbieter erlauben“. */
export function KiErsatzInfo() {
    return (
        <InfoButton titel="Ersatz-Anbieter">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Nicht jeder Anbieter kann alles. Kann der gewählte Anbieter eine Funktion nicht oder fehlt sein
                    Schlüssel, springt bei eingeschaltetem Schalter ein anderer Anbieter mit Schlüssel ein. Fehlt nur
                    ein Zusatz (Mistral kann zum Beispiel nicht im Internet suchen), springt niemand ein: Die
                    Funktion läuft beim gewählten Anbieter, nur ohne diesen Zusatz.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    An: Die betroffenen Inhalte gehen an den Ersatz-Anbieter. Welche, siehst du in der Liste „Welche
                    Funktion nutzt was?“. Aus: Es geht nichts an andere Anbieter; diese Funktionen sind dann
                    ausgeschaltet.
                </p>
                <p>
                    Für Funktionen mit dem Schalter „Einschalten“ springt nie ein Ersatz ein. Kann dein Anbieter sie
                    nicht übernehmen, bleiben sie aus.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben „Modelle“ in jeder Anbieter-Karte. */
export function KiModelleInfo({ anbieterName }: { anbieterName: string }) {
    return (
        <InfoButton titel={`Modelle von ${anbieterName}`}>
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Jeder Anbieter hat mehrere KI-Modelle. „Schnell“ nutzt das Programm für kurze Aufgaben wie das
                    Zuordnen von E-Mails, „Standard“ für Dokumente und Texte, „Gründlich“ für einen zweiten Versuch,
                    wenn ein Dokument schwer lesbar ist.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Die Änderung gilt sofort. Ein leeres Feld nimmt das Standard-Modell des Programms. Ein falsch
                    geschriebener Name lässt die KI-Funktionen scheitern. Prüf nach dem Ändern mit „Verbindung
                    testen“.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben dem Schlüssel-Feld eines Anbieters, dessen Schlüssel verschlüsselt gespeichert wird. */
export function KiSchluesselInfo({ anbieterName }: { anbieterName: string }) {
    return (
        <InfoButton titel={`Schlüssel für ${anbieterName}`}>
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>Der Schlüssel wird verschlüsselt gespeichert und danach nie wieder angezeigt.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Ohne Schlüssel kann dieser Anbieter nicht genutzt werden. Löschen schaltet ihn sofort ab; die
                    Funktionen springen dann auf einen Ersatz um oder sind aus.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben der Überschrift „Welche Funktion nutzt was?“. */
export function KiFunktionenListeInfo() {
    return (
        <InfoButton titel="Welche Funktion nutzt was?">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Die Liste zeigt für jede KI-Funktion, welcher Anbieter und welches Modell sie in diesem Moment
                    nutzt.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    „Läuft“: über deinen gewählten Anbieter. „Ersatz“: Dein Anbieter kann das noch nicht, ein anderer
                    springt ein. „Aus“: Die Funktion ist nicht eingeschaltet, oder dein Anbieter kann sie
                    gerade nicht übernehmen und kein Ersatz springt ein. Der Hinweis daneben sagt, was fehlt.
                </p>
                <p>
                    Ein Hinweis bei „Läuft“ nennt, was der Anbieter dabei weglässt. Die Programm-Hilfe sucht über
                    Mistral zum Beispiel nicht im Internet und findet Stellen im Programm nur über Stichwörter. Dafür
                    geht keine Frage an Google.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Im Bereich „Ändern“ einer Funktion: Anbieter und Modell je Funktion. */
export function KiFunktionWahlInfo() {
    return (
        <InfoButton titel="Anbieter je Funktion">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Du kannst für jede Funktion festlegen, welcher Anbieter und welches Modell sie übernimmt, zum
                    Beispiel ein besonders gründliches Modell für Rechnungen ohne maschinenlesbare Daten.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Gilt sofort für neue Anfragen. „Standard“ heißt: die Funktion folgt dem gewählten KI-Anbieter.
                    Kann der gewählte Anbieter die Funktion nicht oder fehlt sein Schlüssel, springt ein Ersatz ein,
                    wenn du das erlaubt hast. Das steht dann in der Liste.
                </p>
                <p>
                    Für Funktionen mit dem Schalter „Einschalten“ springt nie ein Ersatz ein. Wechselst du ihren
                    Anbieter, sind sie aus, bis du sie neu einschaltest.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

/** Neben „Anfragen von der Webseite“. */
export function WebseitenAnfragenInfo() {
    return (
        <InfoButton titel="Anfragen von der Webseite">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Wenn aktiv, prüft ein Sprachmodell jede neue Anfrage über das Webseiten-Formular auf offensichtliche
                    Spaß-Eingaben (z. B. „Test 123“, Beleidigungen, kaputte E-Mail-Adressen). Dafür braucht es keinen
                    KI-Schlüssel: Das Modell läuft standardmäßig auf dem eigenen Server, die Anfragen verlassen den
                    Betrieb dabei nicht.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Die Anfrage wird trotzdem immer gespeichert, und der Kunde bekommt seine Eingangsbestätigung. Geprüft
                    wird erst danach. Spaß-Anfragen löschst du von Hand unter „Anfragen“. Ist das Modell nicht
                    eingerichtet oder gerade nicht erreichbar, entfällt nur die Prüfung.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
