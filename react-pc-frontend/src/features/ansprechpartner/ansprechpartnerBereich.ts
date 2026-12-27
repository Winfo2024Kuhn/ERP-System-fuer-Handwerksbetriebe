/** Was sich beim Reiter „Ansprechpartner“ zwischen Lieferant und Kunde unterscheidet. */
export interface AnsprechpartnerBereich {
    /** Teil der Adresse: `/api/{pfad}/{id}/ansprechpartner`. */
    pfad: 'lieferanten' | 'kunden';
    /** Eine Person ist die Hauptperson; ihr Name steht auf Dokumenten und in E-Mails. */
    mitHaupt: boolean;
    /** Der Server kennt weitere E-Mail-Endungen (gibt es nur beim Lieferanten). */
    lerntEmailEndungen: boolean;
    /** Hinweis unter dem freien E-Mail-Feld, solange keine Endung bekannt ist. */
    emailHinweis: string | null;
    info: { hintergrund: string; wirkung: string };
}

export const LIEFERANT_BEREICH: AnsprechpartnerBereich = {
    pfad: 'lieferanten',
    mitHaupt: false,
    lerntEmailEndungen: true,
    emailHinweis: 'Trag beim Lieferanten eine Haupt-E-Mail ein, dann reicht hier der Teil vor dem @.',
    info: {
        hintergrund: 'Telefon- und Handynummern der Ansprechpartner kennt auch die Anruferkennung. Ruft jemand von einer dieser Nummern an, zeigt das Anruf-Fenster den Lieferanten und den Namen der Person. Teilen sich mehrere Personen eine Nummer, etwa die Zentrale, erscheint nur der Lieferant. Ist das FRITZ!Box-Telefonbuch eingeschaltet, stehen die Ansprechpartner aktiver Lieferanten dort ebenfalls.',
        wirkung: 'Du siehst schon beim Klingeln, wer anruft. Löschst du einen Ansprechpartner, wird er auch dort entfernt. Frühere Anrufe bleiben beim Lieferanten.',
    },
};

export const KUNDE_BEREICH: AnsprechpartnerBereich = {
    pfad: 'kunden',
    mitHaupt: true,
    lerntEmailEndungen: false,
    emailHinweis: null,
    info: {
        hintergrund: 'Telefon- und Handynummern kennt auch die Anruferkennung: Ruft jemand von einer dieser Nummern an, zeigt das Anruf-Fenster den Kunden und den Namen der Person. Ist das FRITZ!Box-Telefonbuch eingeschaltet, stehen die Personen dort ebenfalls. E-Mails von ihren Adressen ordnet das Programm dem Kunden zu. Geburtstage erscheinen im Kalender.',
        wirkung: 'Name und Anrede des Hauptansprechpartners stehen auf neuen Dokumenten und in E-Mails. Beim Verschicken kannst du eine andere Person wählen. Fertige Dokumente bleiben unverändert.',
    },
};
