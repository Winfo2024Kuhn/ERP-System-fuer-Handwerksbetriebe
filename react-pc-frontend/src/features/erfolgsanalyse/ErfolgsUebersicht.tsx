import { useMemo, useState } from 'react';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { useToast } from '../../components/ui/toast';
import { ErfolgsKennzahlen } from './ErfolgsKennzahlen';
import { berechneErfolg, letzterGezaehlterMonat } from './erfolgsRechnung';
import type { BwaAbgleich, MonatsumsatzDto, OffeneKundenrechnungen } from './erfolgsanalyseTypen';
import { ladeFesteKostenAnzahl } from './festeKosten/festeKostenApi';
import { FesteKostenDialog } from './festeKosten/FesteKostenDialog';
import { SoStehenSieGerade } from './stand/SoStehenSieGerade';
import { bleibtUebrigBisMonat, standUebersicht } from './stand/standUebersicht';

interface Props {
    monate: MonatsumsatzDto[] | null;
    jahr: number;
    /** Gewählter Monat (1–12) oder `null` = ganzes Jahr. */
    monat: number | null;
    laedt: boolean;
    offene: OffeneKundenrechnungen | null | undefined;
    bwaAbgleich: BwaAbgleich | null | undefined;
    /** Feste Kosten haben sich geändert: die Seite holt ihre Zahlen neu. */
    onNeuLaden: () => void;
}

/**
 * Oberer Teil der Erfolgsanalyse: Kennzahlen, „So stehen Sie gerade“ und der Dialog für
 * feste Kosten. Im laufenden Jahr zählen nur die Monate bis heute.
 */
export function ErfolgsUebersicht({ monate, jahr, monat, laedt, offene, bwaAbgleich, onNeuLaden }: Props) {
    const toast = useToast();
    const [dialogOffen, setDialogOffen] = useState(false);
    const [geaendert, setGeaendert] = useState(false);

    const erfolg = useMemo(() => (monate ? berechneErfolg(monate, monat, letzterGezaehlterMonat(jahr)) : null), [monate, monat, jahr]);
    const spalten = useMemo(() => (monate ? standUebersicht(monate, { jahr, monat }) : null), [monate, jahr, monat]);
    const programmBisBwa = useMemo(() => (monate && bwaAbgleich?.jahr === jahr ? bleibtUebrigBisMonat(monate, bwaAbgleich.bisMonat) : null),
        [monate, bwaAbgleich, jahr]);
    // `festeKosten = null`: kein Recht auf Finanzen – dann weder laden noch anbieten.
    const darfFesteKosten = !!monate?.length && monate.every((m) => m.festeKosten != null);
    const anzahl = useGeladeneDaten(darfFesteKosten ? 'feste-kosten-anzahl' : null, ladeFesteKostenAnzahl, toast.error,
        'Die festen Kosten konnten nicht geladen werden.');

    const oeffnen = darfFesteKosten ? () => setDialogOffen(true) : undefined;
    const aendereOffen = (offen: boolean) => {
        setDialogOffen(offen);
        if (offen || !geaendert) return;
        setGeaendert(false);
        anzahl.neuLaden();
        onNeuLaden();
    };

    return (
        <>
            <ErfolgsKennzahlen erfolg={erfolg} laedt={laedt} onFesteKosten={oeffnen} festeKostenFehlen={anzahl.daten === 0} />
            <SoStehenSieGerade spalten={spalten} laedt={laedt} offene={offene} bwaAbgleich={bwaAbgleich} programmBisBwa={programmBisBwa} />
            {darfFesteKosten && (
                <FesteKostenDialog offen={dialogOffen} onOffenChange={aendereOffen} onGeaendert={() => setGeaendert(true)} />
            )}
        </>
    );
}
