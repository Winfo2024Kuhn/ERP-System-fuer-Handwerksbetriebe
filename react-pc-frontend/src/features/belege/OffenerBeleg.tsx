import { useCallback, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { LadeAnzeige, VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { SeitenPanel } from '../../components/ui/seiten-panel';
import type { BelegSeite } from '../../types';
import type { BelegAnsicht } from './belegeApi';
import { BelegPanel } from './BelegPanel';
import { BelegBearbeitenFenster, PruefFenster } from './pruefen/PruefFenster';
import type { PruefStammdaten } from './pruefen/PruefBeleg';
import { belegAdresse } from './pruefen/speicherMeldung';
import { useBelegDetail } from './pruefen/useBelegDetail';
import type { SeitenAdresse } from './useSeitenAdresse';

/** Stapel in der Adresse (`?pruefen=`): Bargeld für sich, alles andere zusammen; `ohnedatum` nur vom Abschluss aus. */
const STAPEL: Record<string, { titel: string; quellen: BelegAnsicht[] }> = {
    bar: { titel: 'Bar-Bons prüfen', quellen: ['bar'] },
    belege: { titel: 'Belege prüfen', quellen: ['rechnungen', 'bons'] },
    ohnedatum: { titel: 'Belege ohne Datum', quellen: ['ohnedatum'] },
};

interface Props {
    seite: BelegSeite;
    adresse: SeitenAdresse;
    stammdaten: PruefStammdaten;
    fertigKnopf?: string;
    onGeaendert: () => void;
}

/**
 * Alles, was sich über die Adresse öffnet, für Kasse und Belege gleich: `?pruefen=` den Stapel,
 * `?belegId=` das Seitenfenster und mit `&bearbeiten=1` das Prüffenster für diesen einen Beleg.
 * Ungeprüfte Belege gehen gleich im Stapel auf, fremde auf ihrer eigenen Seite.
 */
export function OffenerBeleg({ seite, adresse, stammdaten, fertigKnopf, onGeaendert }: Props) {
    const navigate = useNavigate();
    const { wert, setze, schliesse } = adresse;
    const id = Number(wert('belegId')) || null;
    const stapel = STAPEL[wert('pruefen') ?? ''];
    const nurAnsehen = id !== null && !stapel && !wert('bearbeiten');
    const springe = useCallback((pfad: string) => navigate(pfad), [navigate]);

    if (stapel) {
        return <PruefFenster key={wert('pruefen')} {...stapel} start={id ?? undefined} stammdaten={stammdaten} fertigKnopf={fertigKnopf} onGeaendert={onGeaendert} onSpringe={springe}
            onAktiv={(aktiv) => { if (aktiv !== id) setze({ belegId: aktiv }, { ersetzen: true }); }} onClose={() => schliesse('pruefen', 'belegId')} />;
    }
    if (id !== null && !nurAnsehen) {
        return <BelegBearbeitenFenster belegId={id} stammdaten={stammdaten} onGeaendert={onGeaendert} onSpringe={springe} onClose={() => schliesse('bearbeiten')} />;
    }
    return id === null ? null : <Angesehen key={id} id={id} seite={seite} adresse={adresse} onGeaendert={onGeaendert} />;
}

function Angesehen({ id, seite, adresse: { setze, schliesse }, onGeaendert }: Pick<Props, 'seite' | 'adresse' | 'onGeaendert'> & { id: number }) {
    const navigate = useNavigate();
    const { beleg, fehler, neuLaden } = useBelegDetail(id);
    const hier = beleg === null || (beleg.seite ?? seite) === seite;
    const ungeprueft = beleg?.status === 'NEU';

    useEffect(() => {
        if (!beleg) return;
        if (!hier) void navigate(belegAdresse(beleg), { replace: true });
        else if (ungeprueft) setze({ pruefen: seite === 'KASSE' ? 'bar' : 'belege' }, { ersetzen: true });
    }, [beleg, hier, ungeprueft, navigate, seite, setze]);

    const zu = () => schliesse('belegId');
    if (!beleg || !hier || ungeprueft) {
        return (
            <SeitenPanel offen onOffenChange={(offen) => { if (!offen) zu(); }} titel="Beleg">
                {fehler ? <VerbindungsHinweis text={fehler} onErneut={neuLaden} /> : <LadeAnzeige text="Beleg wird geladen" onErneut={neuLaden} />}
            </SeitenPanel>
        );
    }
    return <BelegPanel beleg={beleg} onClose={zu} onBearbeiten={() => setze({ bearbeiten: 1 })}
        onGeaendert={(schliessen) => { onGeaendert(); if (schliessen) zu(); else neuLaden(); }} />;
}
