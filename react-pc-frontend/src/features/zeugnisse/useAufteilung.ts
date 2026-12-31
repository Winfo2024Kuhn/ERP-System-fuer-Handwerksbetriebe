import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { entwurfAus, entwurfSperrgrund, passeEntwurfAn, zuAnfrage } from './aufteilungEntwurf';
import { ladeZeugnis, speichereAufteilung } from './zeugnisApi';
import type { Zeugnis } from './zeugnisTypen';

/**
 * Entwurf und Speichern der Aufteilung. Hat inzwischen jemand anderes gespeichert (409), wird der neue
 * Stand geholt und die eigenen Eingaben bleiben stehen: Der Nutzer entscheidet, welche gelten.
 */
export function useAufteilung(zeugnis: Zeugnis, onStand: (zeugnis: Zeugnis) => void, onFertig: () => void) {
    const toast = useToast();
    const [entwurf, setEntwurf] = useState(() => entwurfAus(zeugnis));
    const [aktiv, setAktiv] = useState(() => entwurf.teile[0]?.schluessel ?? '');
    const [konflikt, setKonflikt] = useState<string | null>(null);
    const [sendet, setSendet] = useState(false);

    const speichern = async () => {
        setSendet(true);
        try {
            const antwort = await speichereAufteilung(zeugnis.dokumentId, zuAnfrage(entwurf));
            if ('zeugnis' in antwort) {
                onStand(antwort.zeugnis);
                toast.success('Aufteilung gespeichert.');
                onFertig();
                return;
            }
            // Zuerst der Satz des Servers: Er gilt auch, wenn das Neuladen scheitert.
            setKonflikt(antwort.konflikt);
            const neu = await ladeZeugnis(zeugnis.dokumentId);
            onStand(neu);
            setEntwurf(alt => passeEntwurfAn(alt, neu));
        } catch (err) {
            toast.error(fehlerText(err, 'Die Aufteilung konnte nicht gespeichert werden.'));
        } finally {
            setSendet(false);
        }
    };

    /** Eigene Eingaben wegwerfen und mit dem gespeicherten Stand weitermachen. */
    const verwirf = () => {
        const neu = entwurfAus(zeugnis);
        setEntwurf(neu);
        setAktiv(neu.teile[0]?.schluessel ?? '');
        setKonflikt(null);
    };

    return {
        entwurf, setEntwurf, konflikt, sendet, speichern, verwirf,
        /** Teil, dem ein Klick auf eine Seite gilt; nach dem Löschen der erste. */
        aktiv: entwurf.teile.some(t => t.schluessel === aktiv) ? aktiv : entwurf.teile[0]?.schluessel ?? '',
        setAktiv,
        sperrgrund: (zeugnis.aufteilbar ? null : zeugnis.nichtAufteilbarGrund ?? 'Das Zeugnis lässt sich gerade nicht aufteilen.')
            ?? entwurfSperrgrund(entwurf, zeugnis.seitenGesamt),
    };
}
