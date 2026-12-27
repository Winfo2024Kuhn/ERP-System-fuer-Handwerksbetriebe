/** Was an die KI geht: Diese Sätze stehen an den Knöpfen im Mailformular und in den KI-Einstellungen. */
export const NAMEN_AUSTAUSCH = 'Bekannte Namen, Adressen, Telefonnummern und Belegnummern tauscht das Programm vorher gegen Beispiele '
    + 'wie Max Mustermann aus und setzt danach die echten wieder ein. Einen Namen, den das Programm nicht kennt, kann es übersehen.';

export const TEXT_ZURUECKHOLEN = 'Mit Rückgängig holst du deinen Text zurück.';

export const TEXT_VERBESSERN_INFO = {
    hintergrund: `Nur dein eigener Text geht an die KI, bei einer Antwort auch die zitierte Mail. ${NAMEN_AUSTAUSCH}`,
    wirkung: 'Der Vorschlag ersetzt deinen Text. Das Programm prüft, ob alle deine Punkte noch da sind. Fehlt etwas, bleibt dein Text, '
        + `wie er ist. Text aus der Vorlage, Tabellen, Signatur und zitierte Mail ändert die KI nicht. ${TEXT_ZURUECKHOLEN}`,
};

/** Bestell-Mail: Der vorgegebene Text ist nur ein Anfang und nicht gesperrt, zitierte Mails gibt es dort nicht. */
export const TEXT_VERBESSERN_BESTELLUNG_INFO = {
    hintergrund: `Der Text im Feld geht an die KI, auch der vorgegebene. ${NAMEN_AUSTAUSCH}`,
    wirkung: 'Der Vorschlag ersetzt den Text. Das Programm prüft, ob alle deine Punkte noch da sind. Fehlt etwas, bleibt der Text, '
        + 'wie er ist. Tabellen und Signatur ändert die KI nicht. Mit Rückgängig holst du den Text zurück.',
};

export const ANTWORT_SCHREIBEN_WIRKUNG = 'Du bekommst zwei bis drei Antworten zur Auswahl. Gesendet wird nichts, bis du selbst auf Senden klickst. '
    + 'Was die KI nicht weiß, steht als Lücke da, zum Beispiel [Termin eintragen].';

export const ANTWORT_SCHREIBEN_INFO = {
    hintergrund: `Die Mail, auf die du antwortest, der Betreff und deine Stichworte gehen an die KI. ${NAMEN_AUSTAUSCH}`,
    wirkung: ANTWORT_SCHREIBEN_WIRKUNG,
};
