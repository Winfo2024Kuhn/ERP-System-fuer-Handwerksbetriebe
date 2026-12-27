import { useCallback, useMemo, useRef, useState } from 'react';
import { validateTimeInput } from '../../components/ui/time-input';
import { getNextTempBookingId, type Buchung } from './kalenderTypen';
import {
    entwurfSchluessel, parseZeit, schneidePauseEin, zeitEntwurfAus, zeitenFuerNeueBuchung,
    type ZeitEntwuerfe,
} from './buchungZeiten';
import { hatUngespeicherteAenderungen, type GespeicherteZeiten } from './tagSpeichernRegeln';

const leereBuchung = (id: number, start: string, ende: string): Buchung => ({
    id,
    // Projekt und Tätigkeit wählt der Nutzer bewusst selbst (keine Vorbelegung).
    projektId: 0, arbeitsgangId: 0, startZeit: start, endeZeit: ende,
    projektName: '', arbeitsgangName: '', notiz: '', dauerMinuten: null, dauerFormatiert: null,
});

const vereinige = (bestand: Set<number>, ids: number[]) => (ids.length === 0 ? bestand : new Set([...bestand, ...ids]));

/** Buchungen eines Tages mit Uhrzeit-Entwürfen und der Liste geänderter Buchungen. */
export function useTagesBuchungen(start: Buchung[]) {
    const [buchungen, setBuchungen] = useState<Buchung[]>(start);
    const [zeitEntwuerfe, setZeitEntwuerfe] = useState<ZeitEntwuerfe>({});
    const [geaenderteIds, setGeaenderteIds] = useState<Set<number>>(new Set());
    // Eigens gemerkt, weil `aendern` jeden Tastendruck sofort in die Buchung schreibt.
    const gespeichert = useRef(new Map<number, GespeicherteZeiten>(start.map(b => [b.id, b])));
    const zeitEntwurf = useMemo(() => zeitEntwurfAus(zeitEntwuerfe), [zeitEntwuerfe]);

    const merkeEntwuerfe = (neu: ZeitEntwuerfe) => {
        if (Object.keys(neu).length > 0) setZeitEntwuerfe(prev => ({ ...prev, ...neu }));
    };
    const merkeGeaendert = (ids: number[]) => setGeaenderteIds(prev => vereinige(prev, ids.filter(id => id > 0)));

    const neueBuchung = () => {
        const { start: von, ende: bis } = zeitenFuerNeueBuchung(buchungen, zeitEntwurf);
        const id = getNextTempBookingId();
        merkeEntwuerfe({ [entwurfSchluessel(id, 'startZeit')]: von, [entwurfSchluessel(id, 'endeZeit')]: bis });
        setBuchungen(prev => [...prev, leereBuchung(id, von, bis)]);
    };

    /** Neue Pause 12:00–12:30, die überlappende Arbeitszeit automatisch teilt oder kürzt. */
    const neuePause = () => {
        const id = getNextTempBookingId();
        const pause: Buchung = {
            ...leereBuchung(id, '12:00', '12:30'),
            projektId: -1, // Internes Pause-Projekt
            arbeitsgangId: undefined, projektName: '[INTERN] Pause', notiz: 'Pause', typ: 'PAUSE',
            dauerMinuten: 30, dauerFormatiert: '0:30h',
        };
        const schnitt = schneidePauseEin({ buchungen, pauseStart: '12:00', pauseEnde: '12:30', pauseId: id, neuePause: pause, zeitEntwurf });
        merkeEntwuerfe({ [entwurfSchluessel(id, 'startZeit')]: '12:00', [entwurfSchluessel(id, 'endeZeit')]: '12:30', ...schnitt.entwuerfe });
        merkeGeaendert(schnitt.geaenderteIds);
        setBuchungen(schnitt.buchungen);
    };

    /**
     * Ändert eine Buchung lokal – alle Felder eines Patches auf einmal, damit kein
     * zweiter Aufruf mit veraltetem Stand den ersten überschreibt (z. B. Kategorie-ID
     * und -Name aus dem Auswahlfenster). Wird eine Pause verschoben, rücken die
     * Arbeitszeiten drumherum mit.
     */
    const aendern = (id: number, patch: Partial<Buchung>) => {
        const zeitFelder = (['startZeit', 'endeZeit'] as const).filter(feld => feld in patch);
        const entwuerfe: ZeitEntwuerfe = {};
        zeitFelder.forEach(feld => { entwuerfe[entwurfSchluessel(id, feld)] = String(patch[feld] ?? ''); });
        const geaendert: number[] = [id];
        let liste = buchungen.map(b => (b.id === id ? { ...b, ...patch } : b));

        const aktuell = liste.find(b => b.id === id);
        if (aktuell?.typ === 'PAUSE' && zeitFelder.length > 0) {
            const von = 'startZeit' in patch ? String(patch.startZeit ?? '') : zeitEntwurf(aktuell, 'startZeit');
            const bis = 'endeZeit' in patch ? String(patch.endeZeit ?? '') : zeitEntwurf(aktuell, 'endeZeit');
            const vVon = validateTimeInput(von, { label: 'Start' });
            const vBis = validateTimeInput(bis, { label: 'Ende' });
            if (vVon.valid && vBis.valid && vVon.value && vBis.value && parseZeit(vVon.value) < parseZeit(vBis.value)) {
                const altesEnde = zeitEntwurf(aktuell, 'endeZeit');
                if ('endeZeit' in patch && altesEnde && altesEnde !== bis) {
                    // Anschlussbuchung am alten Pausenende verschieben
                    liste = liste.map(b => {
                        if (b.id === id || b.typ === 'PAUSE' || zeitEntwurf(b, 'startZeit') !== altesEnde) return b;
                        geaendert.push(b.id);
                        entwuerfe[entwurfSchluessel(b.id, 'startZeit')] = bis;
                        return { ...b, startZeit: bis };
                    });
                }
                const zwischenstand = zeitEntwurfAus({ ...zeitEntwuerfe, ...entwuerfe });
                const schnitt = schneidePauseEin({ buchungen: liste, pauseStart: vVon.value, pauseEnde: vBis.value, pauseId: id, zeitEntwurf: zwischenstand });
                liste = schnitt.buchungen;
                Object.assign(entwuerfe, schnitt.entwuerfe);
                geaendert.push(...schnitt.geaenderteIds);
            }
        }
        merkeEntwuerfe(entwuerfe);
        merkeGeaendert(geaendert);
        setBuchungen(liste);
    };

    const hinzufuegen = useCallback((buchung: Buchung) => setBuchungen(prev => [...prev, buchung]), []);
    const entfernen = useCallback((id: number) => setBuchungen(prev => prev.filter(b => b.id !== id)), []);
    const gespeicherteZeiten = useCallback((id: number) => gespeichert.current.get(id), []);

    /** Ersetzt den ganzen Tag durch einen geprüften oder gekürzten Stand; Entwürfe sind darin schon enthalten. */
    const standUebernehmen = (stand: Buchung[], zusaetzlichGeaendert: number[] = []) => {
        setBuchungen(stand);
        setZeitEntwuerfe({});
        merkeGeaendert(zusaetzlichGeaendert);
    };

    /** Buchung gilt mit dem Stand des Servers als unverändert; eine neue bekommt dabei ihre echte ID. */
    const alsGespeichertMerken = useCallback((alteId: number, stand: GespeicherteZeiten & { id: number }) => {
        gespeichert.current.set(stand.id, stand);
        setBuchungen(prev => prev.map(b => {
            if (b.id === alteId) return { ...b, ...stand, abgeteiltVon: undefined };
            return b.abgeteiltVon === alteId ? { ...b, abgeteiltVon: undefined } : b;
        }));
        setGeaenderteIds(prev => new Set([...prev].filter(id => id !== alteId)));
        setZeitEntwuerfe(prev => {
            const naechste = { ...prev };
            delete naechste[entwurfSchluessel(alteId, 'startZeit')];
            delete naechste[entwurfSchluessel(alteId, 'endeZeit')];
            return naechste;
        });
    }, []);

    return {
        buchungen, zeitEntwuerfe, zeitEntwurf, geaenderteIds,
        neueBuchung, neuePause, aendern, hinzufuegen, entfernen,
        gespeicherteZeiten, standUebernehmen, alsGespeichertMerken,
        ungespeichert: () => hatUngespeicherteAenderungen(buchungen, geaenderteIds, zeitEntwuerfe),
    };
}

export type TagesBuchungen = ReturnType<typeof useTagesBuchungen>;
