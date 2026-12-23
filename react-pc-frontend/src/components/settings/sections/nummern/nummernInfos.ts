/** Texte der Info-Knöpfe im Reiter „Nummern für Belege“. */
export const NUMMERN_INFOS = {
    zaehlung: {
        titel: 'So zählt das Programm',
        hintergrund: 'Das Programm merkt sich für jeden Zeitraum und auf Wunsch für jeden Kunden, welche Zahl zuletzt vergeben wurde.',
        wirkung: 'Bei „jedes Jahr“ beginnt die Zahl im Januar wieder von vorn. Schon vergebene Nummern werden übersprungen.',
    },
    naechsteNummer: {
        titel: 'Nächste Nummer',
        hintergrund: 'Der nächste neue Beleg bekommt diese Zahl.',
        wirkung: 'Praktisch, wenn du von einem anderen Programm kommst und weiterzählen willst. Kleiner als eine schon vergebene Nummer geht nicht. Bestehende Belege ändern sich nicht.',
    },
    folgedokumente: {
        titel: 'Folgedokumente übernehmen die Nummer',
        hintergrund: 'Angebot, Auftragsbestätigung und Rechnung, die auseinander entstehen, bekommen dieselbe Zahl und nur einen anderen Text davor.',
        wirkung: 'Gibt es eine Nummer schon, etwa bei der zweiten Teilrechnung, kommt hinten -2 dran. Bei Angeboten aus der Zeit vor der Umstellung bekommt das nächste Dokument eine neue Nummer.',
    },
    kundeImJahr: {
        titel: 'Kunde im Jahr',
        hintergrund: 'Der erste Kunde im Jahr bekommt 001, der nächste neue Kunde 002. Diese Zahl behält er das ganze Jahr.',
        wirkung: 'Kommt ein Kunde im selben Jahr wieder, zählt nur die Zahl dahinter hoch. Im neuen Jahr werden die Zahlen neu verteilt.',
    },
} as const;
