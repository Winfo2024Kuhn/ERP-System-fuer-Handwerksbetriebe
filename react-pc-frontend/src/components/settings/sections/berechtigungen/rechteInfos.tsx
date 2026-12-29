import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';

export function ScannenInfo() {
    return (
        <InfoButton titel="Dokumente scannen">
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Wer eine Dokumentart scannen darf, kann sie in der Handy-App unter „Dokumente scannen“ fotografieren. Andere Arten
                    nimmt das Programm nicht an und sagt das direkt. „Belege (Kasse, Bank)“ schließt alle Arten ein.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function ZeiterfassungSichtbarkeitInfo() {
    return (
        <InfoButton titel="Zeiterfassung im Menü sehen">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Mitarbeiter dieser Abteilung sehen am PC den Bereich „Zeiterfassung“ mit Kalender,
                    Auswertung und Urlaubsanträgen. Administratoren und die Geschäftsführung
                    sehen ihn immer. Gehört ein Mitarbeiter zu mehreren Abteilungen, reicht ein Haken.
                    Die Seiten „Monatsabschluss“, „Report Centre“, „Zeitkonten“, „Feiertage“ und „Lange Krankheit“ sehen nur Administratoren.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Ohne Haken bleibt im Menü davon nur „Urlaubsanträge“ übrig, und das Programm gibt die Zeiten, Abwesenheiten und
                    Urlaubsanträge anderer Mitarbeiter an diesen Zugang auch nicht mehr heraus. Im Termin-Kalender sieht er
                    kranke Kollegen nur als „Abwesend“. Den eigenen Urlaub beantragt am PC jeder unter
                    „Urlaubsanträge“, auch ohne Haken. Die Handy-App bleibt unberührt. Ein PC-Zugang ohne verknüpften Mitarbeiter sieht den Bereich nur als Administrator.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function AufschlaegeInfo() {
    return (
        <InfoButton titel="Aufschläge ändern">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Mitarbeiter dieser Abteilung sehen in der Artikelübersicht den Knopf „Aufschläge“ und dürfen dort den Aufschlag für
                    alle Artikel und für ganze Artikelkategorien ändern. Administratoren dürfen das immer. Gehört ein Mitarbeiter zu mehreren Abteilungen, reicht ein Haken.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Ohne dieses Recht sehen und ändern andere diese Aufschläge nicht. Der Aufschlag direkt am Artikel kann weiterhin jeder Benutzer
                    ändern. Der Preisvorschlag ändert sich nach einer Änderung sofort; bereits erstellte Angebote und Rechnungen bleiben unverändert.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}

export function KostenstellenInfo() {
    return (
        <InfoButton titel="Kostenstellen verwalten">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>
                    Wer in dieser Abteilung ist, darf auf der Seite Kostenstellen neue Kostenstellen eintragen, sie umbenennen, löschen und
                    gelöschte wiederherstellen. Administratoren dürfen das immer.
                </p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>
                    Ohne dieses Recht sieht man die Kostenstellen und ihre Kosten weiterhin, aber keine Knöpfe zum Bearbeiten. Buchungen, die
                    schon einer Kostenstelle zugeordnet sind, ändern sich dadurch nicht.
                </p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
