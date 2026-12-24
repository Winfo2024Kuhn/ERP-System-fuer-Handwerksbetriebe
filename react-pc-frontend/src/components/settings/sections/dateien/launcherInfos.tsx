import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

export function MacBefehlInfo() {
    return (
        <InfoButton titel="Warum ein Befehl statt einer Datei?">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Beim Klick erzeugt dieses Programm einen Einmal-Link. Der Befehl lädt darüber die Einrichtung direkt
                    von hier und startet sie. Der Link gilt nur 10 Minuten und funktioniert genau einmal, danach ist er
                    wertlos.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    macOS sperrt heruntergeladene Einrichtungs-Dateien ohne Apple-Unterschrift („Apple konnte nicht
                    überprüfen …“). Über das Terminal gibt es diese Sperre nicht. Eingerichtet wird nur für den
                    angemeldeten Mac-Benutzer, Administrator-Rechte braucht es nicht. Danach hält sich das Hilfsprogramm
                    selbst aktuell.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function OpenFileLauncherInfo() {
    return (
        <InfoButton titel="Dateien direkt am PC öffnen">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Das Hilfsprogramm kennt den gemeinsamen Ordner und dieses Programm. Klickst du in einem Projekt auf
                    eine Excel-, HiCAD- oder Tenado-Datei, öffnet es sie direkt aus dem Ordner. Danach prüft es kurz, ob
                    es eine neuere Fassung gibt. Die holt es nur über https und nur, wenn dieses Programm sie
                    unterschrieben hat.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Alle arbeiten am selben Stand im gemeinsamen Ordner, ohne Kopien im Download-Ordner. Einrichten
                    einmal pro PC; eine neue Netzwerk-Adresse holen sich die PCs selbst. Geöffnet wird nur, was im
                    gemeinsamen Ordner liegt. Unterwegs klappt es über Tailscale, wenn der Ordner dafür freigegeben ist.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
