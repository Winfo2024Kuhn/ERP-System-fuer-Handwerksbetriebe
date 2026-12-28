import { KeyRound } from 'lucide-react';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { FreigebenKnopf } from './FreigebenKnopf';
import type { ZugangSteuerung } from './useAnfrageZugang';
import { hatFreienZugang, sperrgrund } from './zugangRegeln';

/** Erklärt Freigeben, Verlängern und Entziehen; steht einmal im Kopf, neben dem Knopf oder neben dem Stand. */
export function ZugangInfo({ bezeichnung }: { bezeichnung: string }) {
    return (
        <HintergrundInfo
            titel={`${bezeichnung} freigeben`}
            hintergrund="Die E-Mail-Adresse aus der Anfrage wird freigeschaltet. Ist eine Mail mit der Anleitung vorgesehen, geht sie automatisch raus, je nach Einrichtung einige Minuten später, und die Anfrage gilt als beantwortet. Eine Notiz steht im Tagebuch."
            wirkung="Der Zugang endet am angezeigten Tag von selbst, auch wenn die Anfrage vorher beendet oder zum Projekt wird. ‚Verlängern‘ setzt ein neues Datum, nach ‚Entziehen‘ ist keine neue Anmeldung mehr möglich, und eine wartende Mail wird nicht mehr verschickt, ebenso wenn die Anfrage vorher in ein Projekt übernommen wird. Entzieh den Zugang, bevor du Titel oder E-Mail-Adresse der Anfrage änderst. Sonst läuft er bis zum Datum weiter und ist hier nicht mehr zu sehen."
        />
    );
}

/** „Demo freigeben“ im Knopfblock der Anfrage, solange noch keine Adresse frei ist. Gesperrt mit Grund aus {@link sperrgrund}. */
export function ZugangAktion({ steuerung, grundId }: { steuerung: ZugangSteuerung; grundId: string }) {
    const { zugang } = steuerung;
    if (hatFreienZugang(zugang)) return null;
    const gesperrt = sperrgrund(zugang) !== null;
    return (
        <span className="inline-flex items-center gap-1">
            <FreigebenKnopf
                steuerung={steuerung}
                adressen={zugang.zugaenge.map(z => z.email)}
                symbol={KeyRound}
                beschriftung={`${zugang.bezeichnung} freigeben`}
                disabled={gesperrt}
                aria-describedby={gesperrt ? grundId : undefined}
            />
            <ZugangInfo bezeichnung={zugang.bezeichnung} />
        </span>
    );
}
