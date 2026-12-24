import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

export function IdsInfo() {
    return (
        <InfoButton titel="Lieferanten-Shops (IDS)">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>IDS ist ein Standard der Großhändler (z. B. Würth). Das Programm öffnet den Online-Shop des Lieferanten und meldet dich dort mit den hier hinterlegten Zugangsdaten an. Den Warenkorb, den du im Shop zusammenstellst, schickt der Shop über deinen Browser zurück ins Programm. Im Shop wird dabei nichts bestellt.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Ist der Schalter an und hat mindestens ein Lieferant einen aktiven Zugang, erscheint im Dokumenteditor der Knopf „Aus Lieferanten-Shop“. Ist er aus, ist der Knopf für alle ausgeblendet. Gespeicherte Zugänge bleiben erhalten.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function VerfahrenInfo() {
    return (
        <InfoButton titel="Verfahren">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>Beim Öffnen des Shops schickt das Programm die Zugangsdaten an den Shop. Der Standard schickt zusätzlich „Warenkorb übernehmen“ (action=WKE) und die Version 2.5 mit. Manche Shops (laut Zugangsblatt z. B. Würth) erwarten nur Kundennummer, Benutzername, Passwort und Rücksprung-Adresse.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Klappt die Anmeldung im Shop nicht oder meldet der Shop „Parameter ungültig“, die andere Variante wählen und erneut „Shop öffnen“ testen. Der Rückweg des Warenkorbs ist bei beiden gleich.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function ShopAdresseInfo() {
    return (
        <InfoButton titel="Shop-Adresse">
            <p>Die Einstiegsadresse für IDS, die der Lieferant mitteilt, nicht die normale Shop-Startseite. Sie muss mit https:// beginnen.</p>
        </InfoButton>
    );
}

export function ShopPasswortInfo() {
    return (
        <InfoButton titel="Shop-Passwort">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>Das Passwort wird verschlüsselt gespeichert (mit demselben Schlüssel wie die E-Mail-Postfächer) und hier nie wieder angezeigt. Es wird nur beim Öffnen des Shops an den Shop übergeben.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Feld leer lassen = bisheriges Passwort bleibt. Die Zugangsdaten bekommst du vom Lieferanten (bei Würth: Mein Würth → Kundeneinstellungen → IDS, oder über den Außendienst).</p>
                <p>Beim Öffnen des Shops schickt der Browser das Passwort an den Shop. Wer am PC mit dem Programm arbeitet, kann es deshalb technisch einsehen. Lass dir beim Lieferanten am besten einen eigenen IDS-Zugang ohne Bestellrechte geben.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
