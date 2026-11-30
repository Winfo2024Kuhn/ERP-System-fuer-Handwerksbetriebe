import { HintergrundInfo } from '../../components/ui/info-button';

/** Info-Knöpfe am Lohn eines Mitarbeiters. Texte passen zum Verhalten im Backend. */

export const LohnInfo = () => (
    <HintergrundInfo
        titel="Lohn"
        hintergrund="Der Stundensatz-Rechner und die Ehegattengehalt-Automatik im Kassenbuch nehmen den Lohn von hier. Bei „Minijob-Grenze“ gilt in jedem Monat die Grenze, die unter Firma → Lohn-Stammdaten für diesen Monat eingetragen ist (2026: 603 € im Monat)."
        wirkung="Steigt die Grenze, gilt ab dem neuen Monat automatisch der neue Betrag, ohne dass Sie hier etwas ändern. Schon gebuchte Monate im Kassenbuch bleiben, wie sie sind. Der Stundenlohn-Verlauf bleibt gespeichert, zählt bei festem Monatslohn aber nicht."
    />
);

export const KeineVerkaufbarenStundenInfo = () => (
    <HintergrundInfo
        titel="Keine verkaufbaren Stunden"
        hintergrund="Der Stundensatz-Rechner zählt die Stunden dieser Person nicht als Stunden, die Sie Kunden berechnen können. Ihr Lohn zählt trotzdem zu den Lohnkosten."
        wirkung="Der Stundensatz steigt, weil der Lohn auf die Stunden der anderen verteilt wird. Zeiterfassung und Zeitkonto ändern sich dadurch nicht."
    />
);

export const ProduktiveStundenInfo = ({ className }: { className?: string }) => (
    <HintergrundInfo
        className={className}
        titel="Produktive Stunden pro Woche"
        hintergrund="Gemeint sind nur die Stunden, die Kunden bezahlen: Baustelle und Werkstatt. Büro, Angebote schreiben und Einkauf zählen nicht. Der Stundensatz-Rechner verteilt die Wochenstunden auf Montag bis Freitag und zieht Feiertage, Urlaub und Krankheit ab. Interne Stunden zieht er beim Geschäftsführer nicht noch einmal ab."
        wirkung="Weniger produktive Stunden heißt: Jede verkaufte Stunde muss mehr kosten. Ohne Angabe rechnet das Programm mit 8 Stunden pro Werktag. Für vergangene Jahre zählen die Zeitbuchungen, falls welche da sind."
    />
);
