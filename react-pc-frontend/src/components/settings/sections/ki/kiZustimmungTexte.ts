import { ANTWORT_SCHREIBEN_WIRKUNG, NAMEN_AUSTAUSCH, TEXT_ZURUECKHOLEN } from '../../../../features/email/ki/kiInfoTexte';
import type { KiFunktion } from '../../../../features/ki/kiEinstellungenApi';

/**
 * Fachliche Texte am Zustimmungs-Schalter je KI-Funktion ({@code brauchtZustimmung}). Der Schalter selbst ist für
 * alle gleich ({@link KiZustimmungSchalter}); nur was rausgeht und was es bewirkt, unterscheidet sich.
 * `anbieter` ist der Anzeigename des Anbieters, dem die Zustimmung gilt.
 */
export interface ZustimmungTexte {
    /** Überschrift des Info-Knopfs. */
    titel: string;
    /** Rückfrage vor dem Einschalten. */
    frage: string;
    rueckfrage: (anbieter: string) => string;
    /** Info-Knopf; fehlt er, gibt es keinen (lieber keiner als ein leerer). */
    hintergrund?: (anbieter: string) => string;
    wirkung?: (anbieter: string) => string;
    eingeschaltet: (anbieter: string) => string;
    ausgeschaltet: string;
}

/** Was bei „Antwort schreiben“ rausgeht: gleicher Satz in Rückfrage und Info-Knopf. */
const antwortRausgabe = (anbieter: string) => 'Klickst du beim Antworten auf „Antwort schreiben“, gehen die Mail, auf die du antwortest, '
    + `der Betreff und deine Stichworte an ${anbieter}. ${NAMEN_AUSTAUSCH}`;

/** Was bei „Text verbessern“ rausgeht; beim Senden einer Bestellung ist nichts gesperrt, dort geht alles mit. */
const textRausgabe = (anbieter: string) => `Klickst du auf „Text verbessern“, geht dein eigener Text an ${anbieter}, bei einer Antwort auch die `
    + 'zitierte Mail. Text aus der Vorlage und Tabellen gehen nicht mit. Nur beim Senden einer Bestellung geht der ganze Text im '
    + `Nachrichtenfeld mit. ${NAMEN_AUSTAUSCH}`;

const nurFuer = (anbieter: string) => `Die Zustimmung gilt nur für ${anbieter}. Wählst du später einen anderen KI-Anbieter, ist der Schalter wieder aus.`;

const TEXTE: Record<string, ZustimmungTexte> = {
    BWA_AUSLESEN: {
        titel: 'BWA an die KI schicken',
        frage: 'BWA an die KI schicken?',
        rueckfrage: anbieter => `Die BWA geht dann als ganze PDF an ${anbieter}. Darin stehen auch die Lohnkonten und oft Kunden und `
            + 'Lieferanten mit Namen und Beträgen. Das passiert nur, wenn sie auf dem eigenen Server nicht lesbar ist.',
        hintergrund: anbieter => `Ist der Schalter an, schickt das Programm eine BWA an ${anbieter}, aber nur, wenn es sie auf dem eigenen `
            + 'Server nicht lesen konnte. Dabei geht die ganze PDF raus: auch Lohn- und Gehaltskonten und oft Kunden und Lieferanten mit '
            + 'Namen und Beträgen, darunter auch Privatleute. Gespeichert werden danach nur die Zeilen der laufenden Kosten.',
        wirkung: anbieter => `Ungewöhnliche BWA-Formate werden dann trotzdem gelesen. ${nurFuer(anbieter)} `
            + 'Ist er aus, verlässt keine BWA den Server. '
            + 'Was nicht lesbar ist, trägst du von Hand ein.',
        eingeschaltet: anbieter => `Nicht lesbare BWAs gehen jetzt an ${anbieter}.`,
        ausgeschaltet: 'Die BWA geht jetzt an keine KI mehr.',
    },
    SPAM_PRUEFUNG: {
        titel: 'Unklare E-Mails auf Spam prüfen',
        frage: 'Unklare E-Mails an die KI schicken?',
        rueckfrage: anbieter => `Bei unklaren E-Mails gehen dann Absender, Betreff und die ersten rund 1.000 Zeichen Text an ${anbieter}. `
            + 'Anhänge gehen nicht mit, E-Mails von bekannten Kunden und Lieferanten nie.',
        hintergrund: () => 'Klare Fälle entscheidet das Programm selbst nach festen Regeln. Nur bei unklaren E-Mails fragt es die KI. '
            + 'Dafür gehen Absender, Betreff und die ersten rund 1.000 Zeichen Text an den KI-Anbieter, keine Anhänge.',
        wirkung: () => 'Ist sich die KI sicher, sortiert sie die E-Mail in Spam, Newsletter oder Posteingang. '
            + 'Wirkt eine E-Mail nach den Regeln schon ziemlich verdächtig, behält sie den Hinweis „Vielleicht Spam“, auch wenn die KI sie für echt hält. '
            + 'Ist die KI unsicher oder '
            + 'nicht erreichbar, bleibt die E-Mail mit dem Hinweis „Vielleicht Spam“ im Posteingang. E-Mails von bekannten Kunden und '
            + 'Lieferanten gehen nie an die KI. Passt der Absendername nicht zur Adresse, fragt das Programm die KI nicht: '
            + 'Eine neue E-Mail bleibt dann mit „Vielleicht Spam“ im Posteingang. Ausgeschaltet bleibt jede unklare E-Mail mit Hinweis im Posteingang.',
        eingeschaltet: anbieter => `Unklare E-Mails prüft jetzt ${anbieter}.`,
        ausgeschaltet: 'Unklare E-Mails gehen jetzt an keine KI mehr. Sie bleiben mit Hinweis im Posteingang.',
    },
    SIGNATUR_GESTALTEN: {
        titel: 'E-Mail-Signaturen gestalten',
        frage: 'Signaturen mit der KI gestalten?',
        rueckfrage: anbieter => `Dann gehen dein Wunsch, der Aufbau der Signatur mit Platzhaltern und die Musterbilder, die du hinzufügst, an ${anbieter}. `
            + 'Namen und anderer fest eingetippter Text gehen mit. Das passiert nur, wenn ein Admin die KI bei den Signaturen um eine Änderung bittet.',
        hintergrund: anbieter => `Schreibst du bei den Signaturen unter „Mit KI gestalten“ einen Wunsch, schickt das Programm ihn mit dem Aufbau der Signatur an ${anbieter}. `
            + 'Firmenangaben, Nummern, Adressen und Bilder ersetzt das Programm vorher, soweit es sie erkennt. Namen und anderer fest eingetippter Text gehen mit. Musterbilder, die du hinzufügst, gehen vollständig mit, '
            + 'mit allem, was darauf zu sehen ist. Das Programm speichert sie nicht.',
        wirkung: anbieter => `${nurFuer(anbieter)} `
            + 'Bestehende Signaturen bleiben gleich, egal ob du ein- oder ausschaltest. Ohne KI gehen die fertigen Aufbauten, eigenes HTML und alles andere wie gewohnt.',
        eingeschaltet: anbieter => `Signaturen gestaltet jetzt ${anbieter} nach deinen Wünschen.`,
        ausgeschaltet: 'Die KI-Hilfe für Signaturen ist aus. Bestehende Signaturen bleiben gleich.',
    },
    EMAIL_TEXT: {
        titel: 'E-Mail-Texte verbessern',
        frage: 'E-Mail-Texte von der KI verbessern lassen?',
        rueckfrage: textRausgabe,
        hintergrund: textRausgabe,
        wirkung: anbieter => `Die KI ändert nur etwas, wenn du auf den Knopf klickst. ${TEXT_ZURUECKHOLEN} ${nurFuer(anbieter)}`,
        eingeschaltet: anbieter => `E-Mail-Texte verbessert jetzt ${anbieter}.`,
        ausgeschaltet: 'Die KI verbessert keine E-Mail-Texte mehr.',
    },
    EMAIL_ANTWORT: {
        titel: 'E-Mail-Antworten vorschlagen',
        frage: 'E-Mail-Antworten von der KI vorschlagen lassen?',
        rueckfrage: antwortRausgabe,
        hintergrund: antwortRausgabe,
        wirkung: anbieter => `${ANTWORT_SCHREIBEN_WIRKUNG} ${nurFuer(anbieter)}`,
        eingeschaltet: anbieter => `E-Mail-Antworten schlägt jetzt ${anbieter} vor.`,
        ausgeschaltet: 'Die KI schlägt keine E-Mail-Antworten mehr vor.',
    },
};

/** Texte einer Funktion; für eine (noch) unbekannte Funktion schlichte Sätze mit ihrem Namen, ohne Info-Knopf. */
export function zustimmungTexte(funktion: Pick<KiFunktion, 'funktion' | 'name'>): ZustimmungTexte {
    return TEXTE[funktion.funktion] ?? {
        titel: funktion.name,
        frage: `„${funktion.name}“ einschalten?`,
        rueckfrage: anbieter => `Dafür gehen Daten an ${anbieter}.`,
        eingeschaltet: anbieter => `„${funktion.name}“ läuft jetzt über ${anbieter}.`,
        ausgeschaltet: `„${funktion.name}“ ist aus.`,
    };
}
