import { HintergrundInfo, InfoAbschnitt, InfoButton } from '../../components/ui/info-button';

/** Erklärungen der Bestellungen-Seite an einer Stelle, damit überall dasselbe steht. */

export function RechnungGefundenInfo() {
    return (
        <HintergrundInfo
            titel="Rechnung gefunden"
            hintergrund="Das Programm vergleicht Nummern, Betrag, Artikel und Datum der Rechnungen dieses Lieferanten mit deiner Bestellung."
            wirkung="Es ist nur ein Vorschlag. Erst wenn du die Rechnung zuordnest, gehört sie zur Bestellung. Passt es doch nicht, kannst du sie wieder abhängen."
        />
    );
}

export function LieferterminInfo() {
    return (
        <HintergrundInfo
            titel="Liefertermin"
            hintergrund="Der Termin kommt aus der Auftragsbestätigung. Steht dort nur eine Kalenderwoche, zeigt das Programm den Montag dieser Woche. Ein Termin am Montag gilt deshalb erst ab Samstag als überfällig. Bei Angaben wie „ca. 8 Tage“ rechnet es ab dem Belegdatum."
            wirkung="Schickt der Lieferant eine geänderte Auftragsbestätigung mit derselben Nummer, gilt von selbst die neueste. Die andere heißt „Alte Version“. Hat die neue eine andere Nummer, fragt das Programm dich. Bis du antwortest, zählen beide. Gehört eine nicht dazu, nimmst du sie über die drei Punkte mit „Beleg abhängen“ weg."
        />
    );
}

export function NeueVersionInfo() {
    return (
        <HintergrundInfo
            titel="Neue Version"
            hintergrund="Das Programm vergleicht Nummern, Angebot, eigene Bestellnummer und Artikel mit den anderen Auftragsbestätigungen dieses Lieferanten."
            wirkung="Bei „Ja“ zählen Betrag und Liefertermin nur noch aus der neuen Auftragsbestätigung. Die alte bleibt als „Alte Version“ sichtbar, du kannst es rückgängig machen. Bei „Nein“ gelten beide, und das Programm fragt nicht noch einmal. Solange du nicht antwortest, ändert sich nichts."
        />
    );
}

export function GutschriftZuordnenInfo() {
    return (
        <HintergrundInfo
            titel="Gutschrift zuordnen"
            hintergrund="Das Programm sucht die passende Rechnung über Nummer, Artikel und Betrag. Steht auf der Gutschrift eine einzelne Position, schlägt es das Projekt dieser Position vor. Bei einem Nachlass auf die ganze Rechnung nimmt es dieselbe Aufteilung wie bei der Rechnung."
            wirkung="Erst wenn du zuordnest, sinken die Kosten im Projekt oder in der Kostenstelle. Zahlungen ändern sich nicht."
        />
    );
}

export function VergangeneInfo() {
    return (
        <HintergrundInfo
            titel="Vergangene"
            hintergrund="Hier landen Bestellungen von selbst, wenn alle Rechnungen und Gutschriften einem Projekt, einer Kostenstelle oder dem Lager zugeordnet sind. Dazu kommt alles, was du ablegst. Eine bezahlte Rechnung oder eine Gutschrift ohne Zuordnung bleibt vorne stehen."
            wirkung="Vorne bleibt nur stehen, was noch zu tun ist. Gelöscht wird nichts."
        />
    );
}

export function AblegenInfo() {
    return (
        <HintergrundInfo
            titel="Ablegen"
            hintergrund="Alle Belege dieser Bestellung werden als abgelegt markiert."
            wirkung="Die Karte steht dann unter „Vergangene“. Rechnungen, Zahlungen und Offene Posten ändern sich nicht. Mit „Zurückholen“ kommt sie wieder nach vorne. Kommt eine neue Rechnung dazu, steht die Bestellung von selbst wieder vorne."
        />
    );
}

export function AbschlussInfo() {
    return (
        <InfoButton titel="Abschluss">
            <InfoAbschnitt titel="Was bedeutet das?">
                <p>Bezahlt: Alle Rechnungen sind als bezahlt markiert.</p>
                <p>Zugeordnet: Alle Rechnungen und Gutschriften hängen an einem Projekt, einer Kostenstelle oder am Lager.</p>
                <p>Abgelegt: Du hast die Bestellung weggelegt, ohne dass sie bezahlt oder zugeordnet war.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Eine Bestellung kann bezahlt und zugeordnet sein, dann findest du sie unter beidem.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function MehrLadenInfo() {
    return (
        <HintergrundInfo
            titel="Mehr laden"
            hintergrund="Damit die Seite schnell bleibt, lädt sie pro Reiter zuerst nur die 25 neuesten Bestellungen. Bei „Angebote“ und „Bestellt“ kommen bis zu 25 ältere dazu, damit Überfälliges sofort zu sehen ist. Die Suche durchsucht immer alle Bestellungen."
            wirkung="„Mehr laden“ holt die nächsten 25. Es geht nichts verloren, ältere Bestellungen sind nur noch nicht geladen."
        />
    );
}
