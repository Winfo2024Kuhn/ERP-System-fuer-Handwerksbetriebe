import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

/**
 * Info-Knöpfe des Reiters Einstellungen → Zeiterfassung: Was passiert im
 * Hintergrund, und was bewirkt eine Einstellung? Jeder steht direkt neben der
 * Überschrift bzw. dem Feld, um das es geht. Texte bewusst kurz und in
 * Handwerker-Sprache.
 */

const HINTERGRUND = 'Was passiert im Hintergrund?';
const WIRKUNG = 'Was bewirkt das?';

export function UrlaubEintrittsjahrInfo() {
    return (
        <InfoButton titel="Urlaub im Eintrittsjahr">
            <InfoAbschnitt titel={HINTERGRUND}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Wer bis einschließlich 1. Juli anfängt, hat die Wartezeit von sechs Monaten noch im selben Jahr erfüllt. Gesetzlich steht ihm dann der volle Urlaub zu, auch der Urlaub, der über das gesetzliche Minimum hinausgeht, solange Arbeits- oder Tarifvertrag nichts anderes sagen.</li>
                    <li>Wer später anfängt, bekommt ein Zwölftel des Jahresurlaubs je vollem Monat. Halbe Tage und mehr werden aufgerundet.</li>
                    <li>„Immer anteilig“ rechnet auch bei Eintritt bis 1. Juli mit Zwölfteln, gibt aber mindestens den gesetzlichen Mindesturlaub (20 Tage bei 5 Arbeitstagen, 16 bei 4).</li>
                </ul>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Gilt für alle Mitarbeiter mit Eintrittsdatum, und zwar für Urlaubsanträge, Resturlaub und den Übertrag ins nächste Jahr. Ausgerechnete Überträge früherer Jahre können sich dadurch ändern, gebuchte Urlaubstage nicht.</li>
                    <li>„Immer anteilig“ nur wählen, wenn deine Arbeitsverträge oder dein Tarifvertrag das vorsehen. Im Zweifel beim Steuerbüro oder der Innung nachfragen.</li>
                    <li>Beim Mitarbeiter steht neben dem Urlaubsanspruch, wie er zustande kommt.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function ResturlaubInfo() {
    return (
        <InfoButton titel="Resturlaub ins neue Jahr">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>
                    Zum Jahreswechsel rechnet das Programm für jeden Mitarbeiter aus, wie viel Urlaub im alten Jahr
                    übrig ist, und nimmt den Rest ins neue Jahr mit. Urlaub im neuen Jahr zählt zuerst gegen diesen
                    Rest. Was bis zum Verfallstag nicht genommen ist, fällt danach weg.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Resturlaub, Urlaubsanträge und Kalender rechnen mit dieser Regel. Die Handy-App erinnert zwei Monate vorher an den Verfall.</li>
                    <li>Beim Mitarbeiter kannst du den übernommenen Rest von Hand ändern, z. B. wenn früher auf Papier geplant wurde.</li>
                    <li>Der Rest wird immer neu ausgerechnet: Wer später Urlaub im alten Jahr nachträgt oder den Jahresurlaub eines Mitarbeiters ändert, ändert damit auch den Übertrag.</li>
                    <li>Wurde im alten Jahr mehr Urlaub genommen als da war, wird nichts abgezogen. Der Übertrag ist dann 0.</li>
                    <li>Gesetzlich verfällt der Rest nur, wenn du deine Leute rechtzeitig und konkret darauf hingewiesen hast, wie viel Urlaub noch offen ist und wann er verfällt. Sonst bleibt er erhalten. Die Erinnerung in der Handy-App hilft dabei, ein schriftlicher Hinweis vom Betrieb ist sicherer.</li>
                    <li>Ein Verfallstag vor dem 31. März ist nur erlaubt, wenn dein Tarifvertrag das vorsieht.</li>
                    <li>Wie viel Urlaub es im Eintrittsjahr gibt, legst du im Thema „Urlaub im Eintrittsjahr“ fest.</li>
                    <li>Gebuchte Urlaubstage ändern sich nicht. Den ersten Übertrag gibt es ins Jahr nach dem Update.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function StartDerZeiterfassungInfo() {
    return (
        <InfoButton titel="Start der Zeiterfassung">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>
                    Die Glocke („Zeiten prüfen“) sucht für jeden Mitarbeiter alle Monate, die noch nicht
                    abgeschlossen sind, ab Eintritt oder erster Buchung. Mit diesem Datum beginnt die Suche
                    frühestens im Monat dieses Tages.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Monate davor erscheinen nicht mehr als „abschließen“. Der Monat des Einführungstags selbst schon.</li>
                    <li>Gebuchte Zeiten und schon abgeschlossene Monate bleiben, wie sie sind. Frühere Monate kannst du im Monatsabschluss weiter von Hand prüfen.</li>
                    <li>Leer lassen heißt: keine Grenze.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function StundenartInfo() {
    return (
        <InfoButton titel="Stunden ans Steuerbüro">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>
                    Beim DATEV-Export wird der abgeschlossene Monatsstand gelesen. Bei „Soll“ werden vom
                    Monats-Soll laut Arbeitszeitkonto Urlaub, Krankheit, Feiertage usw. abgezogen. Der Rest geht
                    als „Arbeit“ in die Datei. Bei „Ist“ die tatsächlich gestempelten Stunden (ohne Pausen).
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Gilt nur für künftige Exporte, nicht für schon heruntergeladene Dateien.</li>
                    <li>Urlaub, Krankheit und Feiertage gehen mit ihrer eigenen Lohnart raus. Zusammen mit „Arbeit“ ergibt das bei „Soll“ genau das Soll, nichts wird doppelt gezählt. Steht eine Art auf „Nicht exportieren“, fehlen ihre Stunden in der Datei.</li>
                    <li>Mitarbeiter ohne Soll (z. B. Aushilfen) auf „Ist“ stellen, sonst zeigt die Vorprüfung ihre Stunden als „wird nicht exportiert“.</li>
                    <li>Arbeitszeitkonto, Überstunden und Abschlüsse bleiben unverändert.</li>
                    <li>War DATEV schon vorher eingerichtet, steht hier „Ist“. So hat der Export bisher gerechnet.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function DatevEinrichtenInfo() {
    return (
        <InfoButton titel="DATEV einrichten">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>
                    Es wird nichts automatisch an DATEV geschickt. Im Monatsabschluss erstellt „Für DATEV
                    exportieren“ nach einer Vorprüfung eine LODAS-Textdatei. Die importiert dein Steuerbüro.
                    Hier legst du fest, was darin steht.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Nummern und Lohnarten bitte mit dem Steuerbüro abstimmen. Führende Nullen bleiben erhalten.</li>
                    <li>Fehlende Angaben kannst du später ergänzen, ohne sie ist aber kein Export möglich.</li>
                    <li>Jede Änderung hier macht eine laufende Vorprüfung ungültig. Prüf danach im Monatsabschluss neu.</li>
                    <li>Bearbeiten und exportieren dürfen nur Admins. Zum Exportieren muss der eigene Benutzer mit einem aktiven Mitarbeiter verknüpft sein.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function NichtExportierenInfo() {
    return (
        <InfoButton titel="Nicht exportieren">
            <InfoAbschnitt titel={WIRKUNG}>
                <p>
                    Diese Stunden kommen nicht in die Datei. In der Vorprüfung tauchen sie als ausgelassen auf
                    und müssen dort bewusst bestätigt werden.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function PersonalnummerInfo() {
    return (
        <InfoButton titel="Personalnummer">
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Muss genau mit der Nummer im DATEV-Programm deines Steuerbüros übereinstimmen. Führende Nullen bleiben erhalten.</li>
                    <li>Ohne Personalnummer kann der Mitarbeiter nicht exportiert werden und bekommt keine eigene Soll/Ist-Auswahl.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function SteuerberaterStundenartInfo() {
    return (
        <InfoButton titel="Stunden für den Steuerberater">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>Das Report Centre schickt dem Steuerberater jeden Monat die Arbeitsstunden aller Mitarbeiter. Hier legst du fest, welche.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Sollstunden: Vertragsstunden abzüglich Urlaub, Feiertage, Krankheit und Fortbildung. Überstunden bleiben im Stundenkonto.</li>
                    <li>Iststunden: die wirklich gebuchte Arbeitszeit ohne Pausen.</li>
                    <li>Die Einstellung gilt für alle, bis ein Admin sie ändert. Der DATEV-Export hat eine eigene Einstellung.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function ZeitkorrekturenInfo() {
    return (
        <InfoButton titel="Zeiten nachträglich ändern">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>
                    Das Programm prüft bei jeder Änderung im Zeitkalender, ob die Buchung von heute ist.
                    Es zählt der Tag in Deutschland. Admins sind ausgenommen.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <ul className="list-disc space-y-0.5 pl-4">
                    <li>Bei „Nur am selben Tag“ kann ein Mitarbeiter am PC nur Zeiten von heute eintragen, ändern oder löschen, eigene und die von Kollegen. Andere Tage übernimmt ein Admin, zum Beispiel wenn jemand den Feierabend vergessen hat.</li>
                    <li>Stempeln am Handy läuft weiter wie bisher, auch wenn eine Zeit ohne Netz erst am nächsten Tag ankommt.</li>
                    <li>Abgeschlossene Monate bleiben gesperrt. Stunden und Urlaubstage korrigieren immer nur Admins.</li>
                </ul>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function WareneingangInfo() {
    return (
        <InfoButton titel="Wareneingang">
            <InfoAbschnitt titel={HINTERGRUND}>
                <p>Bei der erweiterten Kontrolle liest das Programm die Positionen vom Lieferschein und sucht die passende Auftragsbestätigung.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel={WIRKUNG}>
                <p>Am Handy erscheint „Ware angekommen“ für alle, die Lieferscheine scannen dürfen. Schaltest du zurück, bleiben frühere Kontrollen erhalten.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
