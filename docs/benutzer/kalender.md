# Kalender (Termine)

Unter **Projektmanagement → Kalender** planst du Termine, z. B. Montagen, Aufmaße oder Besprechungen, und verknüpfst sie mit Projekten, Kunden, Lieferanten oder Anfragen. Nicht verwechseln mit **Zeiterfassung → Kalender** – dort stehen die gestempelten Arbeitszeiten (siehe [Zeiterfassung](zeiterfassung.md)). Jeder angemeldete Benutzer darf den Kalender benutzen.

## Ansichten wechseln

In **Projektmanagement → Kalender** schaltet „Ansicht“ zwischen „Monat“, „Woche“ und „Tag“. Die Pfeile neben der Überschrift blättern einen Monat, eine Woche oder einen Tag weiter; „Heute“ springt auf den heutigen Tag. Ein Klick auf die Überschrift (z. B. „Dezember 2026“) öffnet die Monatsauswahl: oben das Jahr mit Pfeilen, darunter die zwölf Monate. Ein Klick auf einen Monat springt dorthin, in Woche und Tag auf den 1. des Monats; die Ansicht bleibt. Escape schließt die Auswahl. Ein Klick auf eine Tageszahl öffnet diesen Tag.

In der Monatsansicht stehen pro Tag höchstens drei Einträge, der Rest als „+… weitere“; ein Klick darauf öffnet den Tag mit allen Einträgen. Urlaub, Krankheit und andere Abwesenheiten über mehrere Tage laufen als ein durchgehender Balken über die Tage. In Woche und Tag stehen sie oben im Streifen „Ganztägig“, die Termine darunter im Stundenraster.

## Legende und Filter

Die Legende über dem Kalender zeigt die Farben: „Termin“ (violett, sofern beim Termin keine andere Farbe gewählt ist), „Website-Anfrage“ (pink), „Geburtstag“ (indigo), „Urlaub“ (blau), „Krankheit“ und „Abwesend“ (grau), „Fortbildung“ (grün), „Zeitausgleich“ (gelb) und „Feiertag“ (rot). Ein Klick auf eine Art blendet sie im Kalender aus, ein zweiter Klick wieder ein. Ausgeblendete Arten sind durchgestrichen. Das merkt sich nur dieser Browser; an den Einträgen selbst ändert sich nichts. Der Info-Knopf neben „Legende“ erklärt, woher die Einträge kommen.

## Einzelheiten ansehen

Ein Klick auf einen Eintrag öffnet rechts ein Seitenfenster mit den Einzelheiten:
- **Termin:** Datum, Uhrzeit, Beschreibung, Teilnehmer, wer ihn angelegt hat, und die Verknüpfungen. Ein Klick auf eine Verknüpfung öffnet das Projekt, den Kunden, den Lieferanten oder die Anfrage.
- **Urlaub, Krankheit, Fortbildung, Zeitausgleich:** Person, Zeitraum mit Anzahl der Tage, Stand des Urlaubsantrags und die Notiz. Admins kommen über „Urlaubsanträge öffnen“ direkt zu den Anträgen.
- **Abwesend:** nur Person und Zeitraum, ohne Grund und Notiz.
- **Feiertag:** Datum und ob der ganze oder ein halber Tag frei ist.
- **Website-Anfrage:** Kunde, Bauvorhaben, wann die Anfrage eingegangen ist und bis wann du dich melden solltest. „Anfrage öffnen“ springt zur Anfrage (ist sie schon zum Projekt geworden, steht dort „Projekt öffnen“), „Als erledigt markieren“ streicht den Termin durch, „Wieder öffnen“ nimmt das zurück.
- **Geburtstag:** Name, ob Kunde, Ansprechpartner beim Kunden, Ansprechpartner beim Lieferanten oder Mitarbeiter, die Firma und ein Link zum Kunden bzw. bei Ansprechpartnern gleich in deren Reiter. Mitarbeiter verlinkt das Programm nur für alle, die die Zeiterfassung sehen dürfen. Ein Alter steht nirgends.

Escape, das Kreuz oder ein Klick neben das Seitenfenster schließt es.

## Termin anlegen

1. **Projektmanagement → Kalender** → „Termin“ (oben rechts), oder im Kalender auf eine freie Stelle eines Tages klicken.
2. „Titel“ eintragen (Pflicht), z. B. Montage Geländer.
3. „Datum“ und „Von“ / „Bis“ (z. B. 8 oder 8:30), vorbelegt mit 08:00 bis 17:00, oder „Ganztägig“.
4. Optional „Farbe“ (Violett, Blau, Türkis, Grün, Gelb oder Orange) und „Beschreibung“. Rot gibt es für Termine nicht, weil Feiertage rot sind; ältere rote Termine erscheinen violett.
5. Unter „Verknüpfungen (optional)“ Projekt, Kunde, Lieferant oder Anfrage wählen.
6. Unter „Teilnehmer einladen“ die Mitarbeiter anhaken, die dabei sind.
7. „Speichern“.

Termine über mehrere Tage, Serientermine und einen Ort gibt es nicht.

## Termin ändern oder löschen

In **Projektmanagement → Kalender** auf den Termin klicken. Im Seitenfenster rechts:
- „Bearbeiten“ öffnet das Fenster „Termin bearbeiten“. Dort ändern und „Speichern“; „Abbrechen“ oder Escape schließt ohne zu speichern, danach ist wieder das Seitenfenster des Termins offen.
- „Löschen“ fragt nach und löscht den Termin endgültig.

Verschieben geht nur über das Feld „Datum“, nicht per Ziehen. Das Ende darf nicht vor dem Beginn liegen. Hakst du alle Teilnehmer ab, verschwindet der Termin aus deren Kalender.

## Mitarbeiter einladen und erinnern

Wer unter „Teilnehmer einladen“ angehakt ist, sieht den Termin in seinem Kalender am PC und in der Handy-App. Eine Einladungs-E-Mail verschickt das Programm nicht. Ist die Handy-App mit Benachrichtigungen eingerichtet, erinnert sie Ersteller und Teilnehmer einen Tag und eine Stunde vorher. Am PC zeigt die Glocke oben rechts unter „Neuigkeiten“ die Termine von heute und morgen.

## Was steht sonst im Kalender?

Unter **Projektmanagement → Kalender** stehen außer den Terminen:
- die Feiertage,
- Urlaub, Krankheit, Fortbildung und Zeitausgleich der Mitarbeiter mit Namen – so sieht jeder, wer wann fehlt,
- die Geburtstage der Mitarbeiter, der Kunden und der Ansprechpartner bei Kunden und Lieferanten (Feld „Geburtstag“ beim Kunden bzw. im Ansprechpartner),
- zu jeder Anfrage über die Website ein pinker, ganztägiger Termin „Rückmeldung: …“ am letzten Tag der Frist (einstellbar unter **Einstellungen → Kalender**). Schreibt jemand dem Kunden selbst eine E-Mail oder schickt ihm ein Dokument, wird die Anfrage auf „Beendet“ gesetzt oder zum Projekt, streicht das Programm den Termin von selbst durch.

Wer was davon sieht, legt ein Admin unter **Einstellungen → Kalender → Wer sieht was** fest (siehe [Einstellungen](einstellungen.md)). Admin und Geschäftsführung sehen immer alles, jeder sieht seine eigenen Einträge. Wer Krankheit nicht sehen darf, sieht kranke Kollegen nur als „Abwesend“ ohne Grund und Notiz; bei den anderen Arten fehlt der Eintrag dann ganz. Das gilt am PC und in der Handy-App gleich.

Abwesenheiten kommen aus der Zeiterfassung (Feiertage aus dem eingestellten Bundesland) und lassen sich im Kalender nicht ändern.

## Wer sieht welche Termine?

Ist dein Benutzer einem Mitarbeiter zugeordnet, zeigt **Projektmanagement → Kalender** deine eigenen Termine, die Termine, zu denen du eingeladen bist, und Firmentermine (ohne Ersteller und ohne Teilnehmer). Das gilt auch für Admins mit Mitarbeiter-Zuordnung; ein Admin ohne Zuordnung sieht alle Termine. Andere Benutzer ohne Mitarbeiter-Zuordnung sehen nur die Firmentermine. Termine ohne Teilnehmer (Firmentermine) legen nur Admins an. Wer eigene Termine anlegen und sehen will, braucht einen zugeordneten Mitarbeiter (oben rechts unter „Benutzer verwalten“).

Ändern und löschen dürfen den Termin der Ersteller, die Teilnehmer und Admins; Firmentermine nur Admins. Alle anderen sehen den Termin im Seitenfenster nur zum Lesen, ohne „Bearbeiten“ und „Löschen“. Das prüft das Programm auch im Hintergrund, nicht nur in der Oberfläche.

## Termine auf dem Handy

In der Handy-App öffnet die Kachel „Kalender“ den Monat mit Terminen, Urlaub und Feiertagen; ein Tipp auf einen Termin zeigt die Einzelheiten. Auf dem Handy lassen sich Termine nur ansehen, nicht anlegen oder ändern.

Auch Geburtstage (Name und Firma, ohne Alter) und die Antwortfristen zu Website-Anfragen (pink, „Website-Anfrage“) stehen dort. Eine beantwortete Anfrage ist durchgestrichen, trägt „Erledigt“ und steht am Ende des Tages. Die Einzelheiten zeigen Kunde, Bauvorhaben, wann die Anfrage eingegangen ist und „Noch offen“ bzw. „Erledigt am …“; „Anfrage öffnen“ führt direkt zur Anfrage. Ist die Anfrage schon zum Projekt geworden, fehlt dieser Knopf. Erledigt markieren geht nur am PC.

Einen Abgleich mit Outlook, Google oder dem iPhone-Kalender gibt es nicht.
