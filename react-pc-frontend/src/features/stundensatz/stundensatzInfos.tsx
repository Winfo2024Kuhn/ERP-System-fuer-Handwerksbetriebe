import { HintergrundInfo as Info } from '../../components/ui/info-button';

/** Info-Knöpfe des Stundensatz-Rechners. Texte an einer Stelle, damit sie zum Backend passen. */

export const LaufendeKostenInfo = () => (
    <Info
        titel="Laufende Kosten"
        hintergrund="Liegt für das Jahr eine Summen- und Saldenliste vom Steuerberater vor, nimmt der Rechner alle laufenden Kosten daraus. Darin steht jede Buchung, auch Lastschriften ohne Rechnung im Programm. Im laufenden Jahr wird der Stand aufs ganze Jahr hochgerechnet, bei Stand September also mal 12 durch 9."
        wirkung="Belege im Programm zählen dann nicht noch einmal mit, damit nichts doppelt gerechnet wird. Ohne BWA rechnet das Programm mit den Belegen auf den Gemeinkosten-Kostenstellen."
    />
);

export const BetragProJahrInfo = () => (
    <Info
        titel="Betrag pro Jahr"
        hintergrund="Ein eingetragener Betrag ersetzt den automatischen Wert nur für dieses Jahr."
        wirkung="Neue BWAs ändern diese Zeile dann nicht mehr. Mit „Automatischen Wert nehmen“ gilt wieder der Wert aus BWA oder Belegen."
    />
);

export const ZusatzkostenInfo = () => (
    <Info
        titel="Zusätzliche Kosten"
        hintergrund="Diese Beträge kommen immer zu den laufenden Kosten dazu, egal ob die aus der BWA oder aus Belegen stammen."
        wirkung="Gedacht für Kosten, die nirgends gebucht sind, zum Beispiel eine privat bezahlte Versicherung. Nichts eintragen, was schon in der BWA steht, sonst zählt es doppelt."
    />
);

export const InterneStundenInfo = () => (
    <Info
        titel="Interne Stunden"
        hintergrund="Hat ein Mitarbeiter im laufenden Jahr schon mindestens 20 Stunden gebucht, rechnet das Programm seinen eigenen Anteil: Stunden auf internen Projekten geteilt durch alle gebuchten Stunden. Der Prozentwert hier gilt nur für Mitarbeiter mit weniger Buchungen. Für vergangene Jahre zählen immer die echten Zeitbuchungen, der Wert hier wirkt dort nicht."
        wirkung="Weniger verkaufbare Stunden heißt: Jede Stunde muss mehr kosten, damit alle Kosten gedeckt sind. Beim Geschäftsführer mit eigener Wochenangabe und bei reinen Bürokräften zieht das Programm keine internen Stunden ab."
    />
);

export const WagnisInfo = () => (
    <Info
        titel="Wagnis"
        hintergrund="Das Wagnis kommt als Prozent auf die Selbstkosten, getrennt vom Gewinn."
        wirkung="Es deckt, was keiner plant: Gewährleistung, Nacharbeit, ein Kunde, der nicht zahlt. Der Gewinn bleibt das, was am Ende wirklich übrig bleiben soll."
    />
);

export const UebernehmenInfo = () => (
    <Info
        titel="Auf alle Arbeitsgänge übernehmen"
        hintergrund="Der Verkaufspreis pro Stunde, plus Auf- oder Abschlag der Abteilung, wird für das gewählte Jahr bei allen Arbeitsgängen eingetragen. Ein schon eingetragener Satz für dieses Jahr wird überschrieben."
        wirkung="Neue Angebote und Rechnungen rechnen mit dem neuen Satz. Schon gespeicherte Angebote und Rechnungen ändern sich nicht."
    />
);

export const LohnHerkunftInfo = () => (
    <Info
        titel="Woher kommt der Lohn?"
        hintergrund="Liegen für das laufende Jahr schon Lohnabrechnungen vor, rechnet das Programm deren Brutto aufs ganze Jahr hoch, zum Beispiel 10 Monate mal 12 durch 10. Ohne Abrechnungen schätzt es aus Stundenlohn und Arbeitszeit."
        wirkung="Je mehr Abrechnungen vorliegen, desto genauer die Lohnkosten. Beim Unternehmerlohn zählt immer der eingetragene Betrag."
    />
);

export const AbschreibungInfo = () => (
    <Info
        titel="Abschreibungen"
        hintergrund="Große Anschaffungen wie Maschinen, Fahrzeuge oder die Halle verteilt der Steuerberater über mehrere Jahre. Diesen Jahresanteil bucht er erst beim Jahresabschluss, unterm Jahr steht er in der BWA auf 0."
        wirkung="Ohne diesen Betrag fällt der Stundensatz zu niedrig aus. Liegt der Jahresabschluss vom Vorjahr im Programm, nimmt der Rechner dessen Wert automatisch."
    />
);

export const PrivatanteilInfo = ({ className }: { className?: string }) => (
    <Info
        className={className}
        titel="Privatanteil"
        hintergrund="Der Steuerberater bucht die private Nutzung von Firmenwagen und Telefon als Einnahme. Der Rechner zieht diesen Betrag von den Fahrzeug- bzw. Telefonkosten ab."
        wirkung="Gerechnet wird nur, was der Betrieb wirklich trägt. Die privaten Fahrten treiben den Stundensatz nicht hoch."
    />
);

export const SatzVergleichInfo = () => (
    <Info
        titel="Deine Sätze im Vergleich"
        hintergrund="Der Vorschlag je Arbeitsgang ist der Verkaufspreis pro Stunde plus Auf- oder Abschlag seiner Abteilung. Daneben steht der Satz, der für das Jahr gerade eingetragen ist. Zu niedrig heißt: Es ist noch keiner eingetragen oder er liegt unter dem Vorschlag."
        wirkung="Die Liste ändert nichts. Erst „Nur zu niedrige Sätze erhöhen“ oder „Auf alle Arbeitsgänge übernehmen“ trägt Sätze ein. Schon gespeicherte Angebote und Rechnungen behalten ihre Preise."
    />
);
