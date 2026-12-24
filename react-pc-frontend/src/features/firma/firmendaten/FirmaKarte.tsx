import type { ReactNode } from 'react';
import { KartenFuss } from '../../../components/themen/KartenFuss';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';

interface Props {
    titel: string;
    info?: ReactNode;
    satz?: ReactNode;
    /** An/Aus-Schalter für das ganze Thema, rechts im Kartenkopf. */
    aktion?: ReactNode;
    entwurf: FirmaEntwurfSteuerung;
    children: ReactNode;
}

/**
 * Karte eines Themas mit Feldern der Firma; die Fußzeile speichert den gemeinsamen Entwurf.
 * Solange gespeichert wird, sind Felder und Kopf gesperrt: Die Antwort des Servers ersetzt den ganzen Entwurf.
 */
export function FirmaKarte({ titel, info, satz, aktion, entwurf, children }: Props) {
    return (
        <ThemenKarte
            titel={titel}
            info={info}
            satz={satz}
            aktion={aktion && <fieldset disabled={entwurf.speichert} aria-label={`${titel}: An oder aus`} className="min-w-0">{aktion}</fieldset>}
            fuss={<KartenFuss geaendert={entwurf.ungespeichert} speichert={entwurf.speichert} onSpeichern={entwurf.onSpeichern} verwerfen={entwurf.verwerfen} />}
        >
            <fieldset disabled={entwurf.speichert} aria-label={titel} className="min-w-0">{children}</fieldset>
        </ThemenKarte>
    );
}
