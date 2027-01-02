import { useRef } from 'react';
import { Ban } from 'lucide-react';
import { BELEG_DATEI } from '../../../components/dokumentPruefen/dateiRegel';
import { DateiAuswahl } from '../../../components/dokumentPruefen/DateiAuswahl';
import { LeseAnzeige } from '../../../components/dokumentPruefen/LeseAnzeige';
import { leseText } from '../../../components/dokumentPruefen/lesen';
import { LokaleDatei } from '../../../components/dokumentPruefen/LokaleDatei';
import { PruefRahmen } from '../../../components/dokumentPruefen/PruefRahmen';
import { usePruefRahmen } from '../../../components/dokumentPruefen/usePruefRahmen';
import { Zweispalter } from '../../../components/dokumentPruefen/Zweispalter';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { useToast } from '../../../components/ui/toast';
import type { Beleg } from '../../../types';
import { useKiFunktionAktiv } from '../../ki/useKiAktiv';
import { EinzelBeleg } from '../pruefen/EinzelBeleg';
import { BELEGART_TEXT, belegartVon } from '../pruefen/platz';
import type { PruefStammdaten } from '../pruefen/PruefBeleg';
import { useBelegHochladen } from './useBelegHochladen';

const ABGELEGT = 'Der Beleg ist nach dem Hochladen schon abgelegt und steht unter „Noch zu prüfen“.';
const WIRKUNG = 'Mit dem Speichern gilt der Beleg als geprüft. Machst du das Fenster vorher zu, bleibt er unter „Noch zu prüfen“ liegen.';
const hintergrund = (kiAktiv: boolean) => `${ABGELEGT} ${kiAktiv ? 'Die KI liest ihn und schlägt die Angaben vor.' : 'Die KI ist aus, du trägst die Angaben selbst ein.'}`;

function Abgelehnt({ beleg, onClose }: { beleg: Beleg; onClose: () => void }) {
    return (
        <div className="flex flex-1 flex-col items-center justify-center gap-3 p-8 text-center">
            <Ban className="h-12 w-12 text-amber-600" aria-hidden="true" />
            <div role="status" className="max-w-prose space-y-2">
                <h3 className="text-xl font-semibold text-slate-900">Der Beleg wurde nicht angenommen</h3>
                <p className="text-slate-700">Erkannt wurde: {BELEGART_TEXT[belegartVon(beleg.dokumentTyp, beleg.lieferantId)]}. Diese Art darfst du nicht hochladen, deshalb ist der Beleg verworfen. Die Datei bleibt im Protokoll.</p>
            </div>
            <Button type="button" className="mt-2 min-h-11" onClick={onClose}>Schließen</Button>
        </div>
    );
}

interface Props {
    stammdaten: PruefStammdaten;
    onClose: () => void;
    /** Der Beleg ist da, geprüft oder verworfen: Listen und Zahlen neu laden. */
    onGeaendert: () => void;
    onSpringe?: (pfad: string) => void;
}

/** „Beleg hochladen“: Datei wählen, lesen lassen, prüfen, speichern. Wer vorher schließt, findet den Beleg im Eingang. */
export function BelegHochladenFenster({ stammdaten, onClose, onGeaendert, onSpringe }: Props) {
    const toast = useToast();
    const kiAktiv = useKiFunktionAktiv('DOKUMENT_ANALYSE');
    const h = useBelegHochladen(onGeaendert);
    const { datei, beleg, laedtHoch, fehler } = h;
    const fertig = useRef(false);
    const schliesse = () => {
        if (h.hochgeladen && !fertig.current) {
            if (!h.abgelehnt) toast.info(beleg?.seite === 'KASSE' ? 'Der Beleg liegt in der Kasse unter „Noch zu prüfen“.' : 'Der Beleg liegt unter „Noch zu prüfen“.');
            onGeaendert();
        }
        onClose();
    };
    const pruefRahmen = usePruefRahmen(schliesse);
    // Ein verworfener Beleg lässt sich nicht mehr speichern: Nach Getipptem zu fragen, hilft niemandem.
    const rahmen = h.abgelehnt ? { ...pruefRahmen, schliesse, sperre: null } : pruefRahmen;

    const inhalt = () => {
        if (!datei) {
            return <DateiAuswahl beschriftung="Belegdatei" regel={BELEG_DATEI} onDatei={(neu) => void h.ladeHoch(neu)}
                erklaerung={kiAktiv ? 'Die KI liest den Beleg und schlägt die Angaben vor. Du prüfst sie und speicherst.' : 'Die KI ist aus. Du siehst den Beleg und trägst die Angaben selbst ein.'} />;
        }
        if (beleg && h.abgelehnt) return <Abgelehnt beleg={beleg} onClose={rahmen.schliesse} />;
        if (beleg && !h.liest) return <EinzelBeleg beleg={beleg} stammdaten={stammdaten} rahmen={rahmen} onFertig={() => { fertig.current = true; onClose(); }} onGeaendert={onGeaendert} onSpringe={onSpringe} />;
        return (
            <Zweispalter name="Beleg prüfen" ansehen="Beleg ansehen" links={<LokaleDatei datei={datei} />}
                fuss={h.hochgeladen && <>
                    <p className="text-sm text-slate-700">Der Beleg liegt schon unter „Noch zu prüfen“. Du kannst ihn auch später prüfen.</p>
                    <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" onClick={rahmen.schliesse}>Schließen</Button>
                </>}>
                {fehler ? (
                    <div className="space-y-4">
                        <p role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">{fehler}</p>
                        <div className="flex flex-wrap gap-2">
                            <Button type="button" className="min-h-11 lg:min-h-10" onClick={() => void h.ladeHoch(datei)}>Erneut versuchen</Button>
                            <Button type="button" variant="outline" className="min-h-11 lg:min-h-10" onClick={h.andereDatei}>Andere Datei</Button>
                        </div>
                    </div>
                ) : h.ladeFehler || (!h.liest && !beleg) ? <LadenOderFehler text="Beleg wird geladen" fehler={h.ladeFehler} onErneut={h.erneutLaden} />
                    : <LeseAnzeige text={laedtHoch ? 'Beleg wird hochgeladen …' : leseText(kiAktiv)} onSelbst={h.hochgeladen ? h.selbstEintragen : undefined} />}
            </Zweispalter>
        );
    };

    return (
        <PruefRahmen titel="Beleg hochladen" rahmen={rahmen} gesperrt={laedtHoch} info={<HintergrundInfo titel="Beleg hochladen" hintergrund={hintergrund(kiAktiv)} wirkung={WIRKUNG} />}>
            {inhalt()}
        </PruefRahmen>
    );
}
