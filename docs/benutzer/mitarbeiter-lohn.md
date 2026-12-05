# Lohn beim Mitarbeiter, Minijob-Grenze und Ehegattengehalt

Der Lohn einer Person wird an genau einer Stelle eingestellt: beim Mitarbeiter unter **Vorlagen & Stammdaten → Mitarbeiter**, „Bearbeiten“, Bereich **Lohn**. Der [Stundensatz-Rechner](stundensatz-rechner.md) und die Ehegattengehalt-Automatik im Kassenbuch nehmen den Betrag von dort.

**Wer sieht den Lohn?** Lohnbeträge und den Stundenlohn-Verlauf sieht und ändert nur ein Admin, ebenso die Lohn-Stammdaten unter Firma. Andere Benutzer sehen die Mitarbeiter ohne Beträge; speichern sie einen Mitarbeiter, bleibt der Lohn so, wie der Admin ihn eingetragen hat. Die Lohnabrechnungen eines Mitarbeiters (Reiter „Lohnabrechnungen“) und die Löhne in der Erfolgsanalyse sehen Admins und Geschäftsführer.

## Lohnabrechnung von Hand nachtragen

Lohnabrechnungen kommen normalerweise automatisch aus den E-Mails des Steuerberaters. Fehlt eine, trägt man sie beim Mitarbeiter im Reiter **Lohnabrechnungen** mit „Lohnabrechnung nachtragen“ nach: Monat und Jahr wählen (vorbelegt ist der Vormonat, künftige Monate gehen nicht), den Bruttolohn von der Abrechnung abschreiben, die PDF kann man dazulegen. Arbeitgeberanteil und Berufsgenossenschaft rechnet das Programm selbst dazu. Der Lohn zählt danach sofort in der Erfolgsanalyse und im Stundensatz-Rechner mit.

Die Erfolgsanalyse (Finanzen & Controlling → Erfolgsanalyse) listet unter den Kennzahlen, welche Lohnabrechnungen fehlen, mit Monat und Namen. „Nachtragen“ öffnet dasselbe Fenster mit Mitarbeiter und Monat schon eingetragen. „Kein Lohn in diesem Monat“ nimmt den Eintrag aus der Liste, zum Beispiel bei unbezahltem Urlaub; mit „Rückgängig“ in der Meldung kommt er zurück. Hat ein vergangenes Jahr gar keine Lohnabrechnung, steht dort nur ein Satz und der Knopf „Lohnabrechnung nachtragen“.

## Produktive Stunden des Geschäftsführers

Der Geschäftsführer hat meist kein Zeitkonto. Damit der Stundensatz-Rechner trotzdem weiß, wie viele Stunden er Kunden berechnen kann, trägt man bei ihm im Bereich **Geschäftsführer** unter dem Wunschlohn ein, wie viele Stunden pro Woche er selbst produktiv arbeitet (Baustelle, Werkstatt), 0 bis 80. Leer heißt „keine Angabe“. „Angeben“ bzw. „Ändern“ im Stundensatz-Rechner öffnet genau dieses Feld. Der Rechner verteilt sie auf Montag bis Freitag, lässt Feiertage weg und zieht Urlaub und Krankheit ab. Bürozeit steckt darin schon nicht, deshalb rechnet er für ihn keine internen Stunden ab. Ohne Angabe rechnet er mit 8 Stunden je Werktag und erinnert daran. Bei allen anderen Personen gibt es das Feld nicht.

## Lohnart

- **Stundenlohn:** wie bisher. Bei bestehenden Mitarbeitern pflegt man ihn im Reiter „Stundenlohn-Verlauf“, auch rückwirkend.
- **Fester Monatslohn:** Brutto im Monat, jeden Monat gleich. Pflichtfeld, mehr als 0 €.
- **Minijob-Grenze:** nur bei Anstellungsart Minijob wählbar. Die Person bekommt in jedem Monat genau die Minijob-Grenze, die unter Firma → Lohn-Stammdaten für diesen Monat eingetragen ist (2026: 603 € im Monat). Steigt die Grenze, gilt ab dem neuen Monat automatisch der neue Betrag. Ist die Anstellungsart nicht mehr Minijob, verlangt das Programm vor dem Speichern eine andere Lohnart.

Bei Geschäftsführern gibt es keine Lohnart: Der Stundensatz-Rechner rechnet dort mit dem Wunschlohn.

Unter **Konditionen** zeigt die Mitarbeiter-Ansicht bei festem Monatslohn und Minijob-Grenze den Betrag im Monat statt des Stundenlohns.

## Keine verkaufbaren Stunden

Der Schalter „Keine verkaufbaren Stunden (z. B. Büro)“ ist für Leute, die nur im Büro arbeiten. Der Stundensatz-Rechner zählt ihre Stunden nicht als Stunden, die man Kunden berechnen kann; ihr Lohn zählt trotzdem zu den Lohnkosten. Der Stundensatz steigt dadurch. Zeiterfassung und Zeitkonto ändern sich nicht.

## Minijob-Grenze pflegen

Unter **Vorlagen & Stammdaten → Firma → Lohn-Stammdaten → Minijob-Grenze** steht je Zeile, ab wann welcher Betrag im Monat gilt. „Grenze eintragen“ schlägt den nächsten 1. Januar vor. Ändern über den Stift, Löschen über den Papierkorb mit Rückfrage. Frühere Monate rechnen weiter mit dem alten Betrag.

## Ehegattengehalt aus der Kasse

In den Kassen-Einstellungen (Kassenbuch, Zahnrad) wählt man unter „Wer bekommt das Gehalt?“ die Person, dazu den Tag im Monat. Den Betrag gibt man dort nicht mehr ein: Er kommt vom Mitarbeiter (fester Monatslohn oder Minijob-Grenze) und steht als „… € im Monat, laut Mitarbeiter“ darunter. Hat die Person keinen festen Monatslohn, sagt das Programm das und lässt nicht speichern.

Zu jeder Zahlung legt das Programm eine Lohnquittung an den Beleg im Kassenbuch. Ausdrucken, unterschreiben lassen und aufheben: Das Finanzamt erkennt ein Ehegattengehalt nur an, wenn es jeden Monat pünktlich gezahlt wird. Am sichersten ist eine Überweisung auf ein Konto, über das die Person selbst verfügt. Wurde ein Monat nicht gebucht, meldet das die Glocke unter „Finanzen“.
