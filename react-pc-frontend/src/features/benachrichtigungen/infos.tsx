import { HintergrundInfo, InfoAbschnitt, InfoButton } from '../../components/ui/info-button';

/** Info-Knopf neben der Überschrift „Zu tun“. */
export function ZuTunInfo() {
    return (
        <HintergrundInfo
            titel="Zu tun"
            hintergrund="Hier steht, was offen ist, zum Beispiel eine überfällige Rechnung oder ein Urlaubsantrag. Ist es erledigt, verschwindet die Meldung meist von selbst. Nur vom Ansehen verschwindet nichts."
            wirkung="„Später erinnern“ blendet die Meldung für 7 Tage aus, und zwar nur bei dir. An der Sache selbst ändert sich nichts. „Erledigt“ steht dort, wo das Programm nicht selbst merkt, dass du fertig bist, zum Beispiel wenn du einen Kunden angerufen hast. Die rote Zahl an der Glocke zählt nur diese Aufgaben."
        />
    );
}

/** Info-Knopf neben Meldungen zu Sicherung und Update. */
export function SicherungInfo() {
    return (
        <InfoButton titel="Sicherung & Updates">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Jede Nacht (standardmäßig um 2 Uhr) sichert das ERP die komplette Datenbank und alle hochgeladenen
                    Dateien: auf diesem Rechner und zusätzlich auf die externe Festplatte und in den Cloud-Ordner
                    (z. B. OneDrive), sofern sie eingerichtet sind. Danach (standardmäßig um 3 Uhr) schaut das ERP nach
                    einer neuen Version. Vor jedem Update wird noch einmal gesichert; klappt das Update nicht, läuft
                    automatisch wieder die alte Version.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Hier erscheint nur etwas, wenn dabei etwas schiefgegangen ist oder wenn seit über einem Tag keine
                    Sicherung gelaufen ist, z. B. weil der Rechner nachts aus war. Klappt der nächste Lauf, verschwindet
                    die Meldung von selbst. „Später erinnern“ blendet nur die Meldung aus, das Problem bleibt. Nach
                    7 Tagen oder beim nächsten Fehlschlag kommt sie wieder. Diese Meldungen sehen nur Admins.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
