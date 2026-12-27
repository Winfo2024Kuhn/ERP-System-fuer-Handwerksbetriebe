import { useEffect, useRef, useState, type RefObject } from 'react';
import { briefanrede } from '../../../lib/briefanrede';
import { anredeAn, auswahlText, moeglicheAnreden, vollerName } from '../../ansprechpartner/ansprechpartnerAnrede';
import type { Ansprechpartner } from '../../ansprechpartner/ansprechpartnerEntwurf';
import { hauptansprechpartner } from '../../ansprechpartner/kundenAnsprechpartner';
import { enthaeltEmpfaenger, zerlegeEmpfaenger } from '../empfaengerListe';
import { erkenneAnrede, ersetzeAnredeZeile, vorlagenAnrede } from '../editor/anredeZeile';
import type { Empfaenger } from './useEmpfaenger';

interface WahlOptionen {
    editorRef: RefObject<HTMLDivElement | null>;
    kundeId: number | undefined;
    kundenName: string | undefined;
    /** `undefined`: kein Kunde, Antwort oder noch nicht geladen. */
    liste: Ansprechpartner[] | undefined;
    empfaenger: Empfaenger;
    /** Wieder geöffneter Entwurf: vorausgewählt ist, wer schon im An-Feld steht. */
    ausEntwurf: boolean;
    /** Mitgegebener Text: Seine Anrede stammt vom Programm. */
    vorlage: string;
}

function ohneAdresseHinweis(name: string, empfaengerDa: boolean): string {
    return `Für ${name} ist keine E-Mail-Adresse hinterlegt. ${empfaengerDa
        ? 'Die Mail geht weiter an den Empfänger oben.' : 'Trag oben einen Empfänger ein.'}`;
}

/**
 * Auswahl „Ansprechpartner“ im Mailformular. Ein Wechsel trägt die Adresse der Person
 * ein und tauscht im Text nur die Anrede, die das Programm zuletzt gesetzt hat. Gehört die
 * Mail danach zu einem anderen Kunden, verfällt die Wahl und dessen Hauptperson wird angeredet
 * (in einem Entwurf mit Empfänger bleibt die gespeicherte Anrede stehen).
 */
export function useAnsprechpartnerWahl({ editorRef, kundeId, kundenName, liste, empfaenger, ausEntwurf, vorlage }: WahlOptionen) {
    const [gewaehlt, setGewaehlt] = useState<{ wechselNr: number; id: number } | null>(null);
    const [startAnrede] = useState(() => vorlagenAnrede(vorlage));
    const gesetzteAnrede = useRef<string | null>(startAnrede);
    const { kundenwechsel } = empfaenger;

    const vorausgewaehlt = () => {
        if (!liste) return null;
        if (!ausEntwurf) return hauptansprechpartner(liste);
        const an = zerlegeEmpfaenger(empfaenger.recipient);
        return liste.find(ap => ap.email && enthaeltEmpfaenger(an, ap.email)) ?? null;
    };
    const person = gewaehlt?.wechselNr === kundenwechsel.nr
        ? liste?.find(ap => ap.id === gewaehlt.id) ?? null
        : vorausgewaehlt();

    // Merkt sich die Anrede aus der Vorlage bzw. dem Entwurf und tauscht sie, sobald die Mail zu
    // einem anderen Kunden gehört. Eine selbst geschriebene Anrede kennt es nicht und lässt sie stehen.
    const erledigterWechsel = useRef(kundenwechsel.nr);
    useEffect(() => {
        if (erledigterWechsel.current !== kundenwechsel.nr) {
            erledigterWechsel.current = kundenwechsel.nr;
            if (!kundenwechsel.anredeTauschen) return;
            const haupt = hauptansprechpartner(liste ?? []);
            const neu = haupt ? anredeAn(haupt) : briefanrede(null, null);
            const alt = gesetzteAnrede.current;
            if (alt && ersetzeAnredeZeile(editorRef.current, alt, neu)) gesetzteAnrede.current = neu;
        } else if (liste) {
            gesetzteAnrede.current ??= erkenneAnrede(editorRef.current, moeglicheAnreden(liste, kundenName));
        }
    }, [editorRef, kundenName, kundenwechsel, liste]);

    const waehle = (id: number) => {
        const neu = liste?.find(ap => ap.id === id);
        if (!neu || !kundeId || !liste) return;
        empfaenger.adresseWaehlen(neu.email, person?.email);
        setGewaehlt({ wechselNr: kundenwechsel.nr, id });
        const alt = gesetzteAnrede.current ?? erkenneAnrede(editorRef.current, moeglicheAnreden(liste, kundenName));
        if (alt && ersetzeAnredeZeile(editorRef.current, alt, anredeAn(neu))) gesetzteAnrede.current = anredeAn(neu);
    };

    return {
        sichtbar: !!liste?.length,
        optionen: (liste ?? []).map(ap => ({ value: String(ap.id), label: auswahlText(ap) })),
        wert: person ? String(person.id) : '',
        hinweis: person && !person.email ? ohneAdresseHinweis(vollerName(person), !!empfaenger.recipient.trim()) : null,
        waehle,
    };
}

export type AnsprechpartnerWahl = ReturnType<typeof useAnsprechpartnerWahl>;
