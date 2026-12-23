import { useEntprellterWert } from '../../../../hooks/useEntprellterWert';
import { useGeladeneDaten } from '../../../../hooks/useGeladeneDaten';
import { holeVorschau } from './nummernApi';
import { regelFuerServer, type NummernEntwurf } from './nummernEntwurf';
import type { NummernRegel, NummernVorschau } from './nummernTypen';

export interface VorschauStand {
    /** Letzte Vorschau dieses Bereichs, eventuell noch von der vorigen Eingabe. */
    vorschau: NummernVorschau | null;
    /** Gehört genau zu dem, was gerade im Formular steht. */
    aktuell: boolean;
    fehler: string | null;
    neuLaden: () => void;
}

/** Bei „keine eigene Nummer“ gibt es nichts zu zeigen. */
export const ohneNummer = (regel: NummernRegel) => regel.bereich === 'ANFRAGE' && regel.format === 'STANDARD';

/** Vorschau vom Server zum Entwurf, 300 ms nach der letzten Eingabe. Späte Antworten werden verworfen. */
export function useNummernVorschau(entwurf: NummernEntwurf | null): VorschauStand {
    const schluessel = !entwurf || ohneNummer(entwurf.regel) ? null : JSON.stringify(regelFuerServer(entwurf));
    const entprellt = useEntprellterWert(schluessel, 300);
    const { daten, laedt, veraltet, fehler, neuLaden } = useGeladeneDaten(
        entprellt,
        async (signal) => {
            const regel = JSON.parse(entprellt ?? '{}') as NummernRegel;
            return { bereich: regel.bereich, vorschau: await holeVorschau(regel.bereich, regel, signal) };
        },
        () => {}, // Der Fehler steht in der Vorschau-Karte, ein Toast je Eingabe wäre Lärm.
    );
    const passt = schluessel !== null && daten?.bereich === entwurf?.regel.bereich;
    return {
        vorschau: passt ? daten?.vorschau ?? null : null,
        aktuell: schluessel === null || (schluessel === entprellt && !laedt && !veraltet && !fehler),
        fehler: schluessel === entprellt ? fehler : null,
        neuLaden,
    };
}
