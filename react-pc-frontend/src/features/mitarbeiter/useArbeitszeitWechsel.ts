import { useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { heuteIso } from '../../lib/datum';
import { leereArbeitszeit, zeitEntwurf, type ArbeitszeitEntwurf } from '../zeitkonto/arbeitszeitInput';
import type { Zeitkontenmodell, ZeitkontoStatus, ZeitkontoWechselErgebnis } from '../../types/zeitkonto';
import { wechselUebernehmen, wechselVorschau } from './zeitkontoApi';
import { arbeitszeitenGleich, baueWechselRequest } from './zeitkontoRegeln';

interface Optionen {
    status: ZeitkontoStatus | null;
    modelle: Zeitkontenmodell[];
    bearbeitenOffen: boolean;
    arbeitszeitOffen: boolean;
    /** Übernommener Stand des Zeitkontos (nach „Jetzt übernehmen“). */
    onStatus: (status: ZeitkontoStatus) => void;
}

/**
 * Eingaben des Dialogs „Arbeitszeit ändern/einrichten“: Stichtag, Vorlage, eigene
 * Zeiten, Vorschau und Übernehmen. Jede Änderung verwirft die Vorschau; eine
 * verspätete Vorschau-Antwort wird über eine laufende Nummer verworfen.
 */
export function useArbeitszeitWechsel({ status, modelle, bearbeitenOffen, arbeitszeitOffen, onStatus }: Optionen) {
    const toast = useToast();
    const [stichtag, setStichtag] = useState(heuteIso);
    const [vorlageId, setVorlageId] = useState('');
    const [abweichung, setAbweichung] = useState(false);
    const [arbeitszeit, setArbeitszeit] = useState<ArbeitszeitEntwurf>(zeitEntwurf(leereArbeitszeit()));
    const [vorschau, setVorschau] = useState<ZeitkontoWechselErgebnis | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);
    const [laedt, setLaedt] = useState(false);
    const vorschauNummer = useRef(0);

    // Beide Dialoge zu: Vorschau und Fehler verwerfen.
    const [vorher, setVorher] = useState({ bearbeitenOffen, arbeitszeitOffen });
    if (vorher.bearbeitenOffen !== bearbeitenOffen || vorher.arbeitszeitOffen !== arbeitszeitOffen) {
        setVorher({ bearbeitenOffen, arbeitszeitOffen });
        if (!bearbeitenOffen && !arbeitszeitOffen) {
            setVorschau(null);
            setFehler(null);
        }
    }

    const invalidiere = () => {
        vorschauNummer.current += 1;
        setVorschau(null);
        setFehler(null);
        setLaedt(false);
    };

    /** Startwerte aus dem aktuellen Stand, bevor der Dialog aufgeht. */
    const vorbereiten = () => {
        const aktuelleVersion = status?.aktuell;
        const aktuell = aktuelleVersion?.arbeitszeit;
        const aktuelleVorlage = modelle.find(modell => modell.id === aktuelleVersion?.vorlageId);
        setStichtag(heuteIso());
        setVorlageId(aktuelleVersion?.vorlageId ? String(aktuelleVersion.vorlageId) : aktuell ? 'individuell' : '');
        setAbweichung(!!aktuell && !!aktuelleVorlage && !arbeitszeitenGleich(aktuell, aktuelleVorlage.arbeitszeit));
        setArbeitszeit(zeitEntwurf(aktuell ?? leereArbeitszeit()));
        invalidiere();
    };

    const waehleStichtag = (wert: string) => { setStichtag(wert); invalidiere(); };
    const waehleAbweichung = (wert: boolean) => { setAbweichung(wert); invalidiere(); };
    const aendereArbeitszeit = (entwurf: ArbeitszeitEntwurf) => { setArbeitszeit(entwurf); invalidiere(); };
    const waehleVorlage = (wert: string) => {
        setVorlageId(wert);
        if (wert && wert !== 'individuell') {
            const vorlage = modelle.find(m => m.id === Number(wert));
            if (vorlage) setArbeitszeit(zeitEntwurf(vorlage.arbeitszeit));
        }
        setAbweichung(false);
        invalidiere();
    };

    const request = () => {
        if (!status) return null;
        try {
            return baueWechselRequest({ status, modelle, stichtag, vorlageId, abweichung, arbeitszeit });
        } catch (error) {
            const message = (error as Error).message; setFehler(message); toast.error(message); return null;
        }
    };

    const ladeVorschau = async () => {
        const wechsel = request();
        if (!status || !wechsel) return;
        const nummer = ++vorschauNummer.current;
        setLaedt(true);
        setFehler(null);
        try {
            const ergebnis = await wechselVorschau(status.mitarbeiterId, wechsel);
            if (nummer === vorschauNummer.current) setVorschau(ergebnis);
        } catch (error) {
            const message = error instanceof Error ? error.message : 'Die Vorschau konnte nicht erstellt werden.';
            if (nummer === vorschauNummer.current) {
                setFehler(message);
                toast.error(message);
            }
        } finally {
            if (nummer === vorschauNummer.current) setLaedt(false);
        }
    };

    const uebernehmen = async () => {
        const wechsel = request();
        if (!status || !wechsel) return;
        setLaedt(true);
        setFehler(null);
        try {
            const ergebnis = await wechselUebernehmen(status.mitarbeiterId, wechsel);
            onStatus(ergebnis.zeitkonto);
            setVorschau(ergebnis);
            toast.success('Arbeitszeit wurde übernommen.');
        } catch (error) {
            const message = error instanceof Error ? error.message : 'Die Arbeitszeit konnte nicht übernommen werden.';
            setFehler(message);
            toast.error(message);
        } finally {
            setLaedt(false);
        }
    };

    return {
        stichtag, vorlageId, abweichung, arbeitszeit, vorschau, fehler, laedt, setLaedt,
        invalidiere, vorbereiten, waehleStichtag, waehleVorlage, waehleAbweichung, aendereArbeitszeit, ladeVorschau, uebernehmen,
    };
}
