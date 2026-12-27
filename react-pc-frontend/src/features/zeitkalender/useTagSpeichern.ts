import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import type { Buchung } from './kalenderTypen';
import {
    beginnDoppelt, mussGespeichertWerden, pruefeVorDemSpeichern, speicherInhalt, speicherReihenfolge, type GespeicherteZeiten,
} from './tagSpeichernRegeln';
import { findeUeberschneidungen, kuerzePassend, type Kuerzung, type Ueberschneidung } from './ueberschneidungen';
import type { TagesBuchungen } from './useTagesBuchungen';

type Ergebnis = { ok: true; stand: GespeicherteZeiten & { id: number } } | { ok: false; meldung?: string; verboten?: boolean };

/** Offene Rückfrage zu Überschneidungen, mit dem geprüften Stand, um den es geht. */
interface Rueckfrage {
    paare: Ueberschneidung[];
    kuerzung: Kuerzung;
    geprueft: Buchung[];
    /** „Trotzdem speichern“ würde der Server ablehnen. */
    gleicherBeginn: boolean;
}

const istUhrzeit = (wert: unknown): wert is string => typeof wert === 'string' && /^\d{2}:\d{2}/.test(wert);

/** Was der Server gespeichert hat; er kann Zeiten an den Nachbarn angeschlossen haben. Fehlt etwas, gilt das Gesendete. */
function gespeicherterStand(buchung: Buchung, antwort: Partial<Buchung> | null): GespeicherteZeiten & { id: number } {
    return {
        id: buchung.id < 0 && antwort?.id ? antwort.id : buchung.id,
        startZeit: istUhrzeit(antwort?.startZeit) ? antwort.startZeit : buchung.startZeit,
        endeZeit: istUhrzeit(antwort?.endeZeit) || antwort?.endeZeit === null ? antwort.endeZeit : buchung.endeZeit,
    };
}

/**
 * „Alle Speichern“ der Tagesansicht: erst alles prüfen, dann neue und geänderte Buchungen schicken.
 * `onVerboten` läuft einmal, wenn der Server mit 403 ablehnt (z. B. Tag blieb über Mitternacht offen).
 */
export function useTagSpeichern(tagesBuchungen: TagesBuchungen, mitarbeiterId: number, datum: string, onVerboten?: () => void) {
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);
    const [gespeichert, setGespeichert] = useState(false);
    const [rueckfrage, setRueckfrage] = useState<Rueckfrage | null>(null);
    const { buchungen, geaenderteIds, zeitEntwuerfe, gespeicherteZeiten, standUebernehmen, alsGespeichertMerken } = tagesBuchungen;

    /** Speichert eine Buchung; bei Fehlern mit der Meldung des Servers (falls vorhanden). */
    const speichereEine = async (buchung: Buchung): Promise<Ergebnis> => {
        const istNeu = buchung.id < 0;
        try {
            const res = await fetch(istNeu ? '/api/zeitverwaltung/buchungen' : `/api/zeitverwaltung/buchungen/${buchung.id}`, {
                method: istNeu ? 'POST' : 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(speicherInhalt(buchung, mitarbeiterId, datum, gespeicherteZeiten(buchung.id))),
            });
            if (!res.ok) return { ok: false, meldung: await leseFehlermeldung(res, 'Buchung konnte nicht gespeichert werden.'), verboten: res.status === 403 };
            // Neue Buchung bekommt ihre echte ID, damit sie beim nächsten Speichern nicht doppelt angelegt wird.
            return { ok: true, stand: gespeicherterStand(buchung, await res.json()) };
        } catch (e) {
            console.error(e);
            return { ok: false };
        }
    };

    /** Schickt genau den übergebenen Stand; der React-Zustand wäre nach dem Kürzen noch der alte. */
    const schicke = async (stand: Buchung[], geaendert: Set<number>) => {
        setSpeichert(true);
        setGespeichert(false);
        // Gleiche Server-Meldungen (z. B. 403 bei jeder Buchung) nur einmal zeigen.
        const meldungen = new Set<string>();
        let fehlerOhneMeldung = false;
        let verboten = false;
        const offen = new Set<number>();
        const zuSpeichern = stand.filter(b => mussGespeichertWerden(b, geaendert));
        for (const buchung of speicherReihenfolge(zuSpeichern, gespeicherteZeiten)) {
            // Ist die geteilte Buchung noch nicht gekürzt gespeichert, würde ihr zweiter Teil doppelt zählen.
            if (buchung.abgeteiltVon && offen.has(buchung.abgeteiltVon)) { offen.add(buchung.id); continue; }
            const ergebnis = await speichereEine(buchung);
            if (ergebnis.ok) { alsGespeichertMerken(buchung.id, ergebnis.stand); continue; }
            offen.add(buchung.id);
            if (ergebnis.verboten) verboten = true;
            if (ergebnis.meldung) meldungen.add(ergebnis.meldung);
            else fehlerOhneMeldung = true;
        }
        setSpeichert(false);

        if (offen.size === 0) {
            setGespeichert(true);
            setTimeout(() => setGespeichert(false), 2000);
            return;
        }
        meldungen.forEach(meldung => toast.error(meldung));
        if (fehlerOhneMeldung) toast.warning('Einige Buchungen konnten nicht gespeichert werden.');
        if (verboten) onVerboten?.();
    };

    const speichereAlle = async () => {
        const pruefung = pruefeVorDemSpeichern(buchungen, geaenderteIds, zeitEntwuerfe);
        if (pruefung.meldungen.length > 0) {
            pruefung.meldungen.forEach(meldung => toast.error(meldung));
            return;
        }
        standUebernehmen(pruefung.buchungen);
        const paare = findeUeberschneidungen(pruefung.buchungen);
        if (paare.length > 0) {
            setRueckfrage({
                paare,
                kuerzung: kuerzePassend(pruefung.buchungen),
                geprueft: pruefung.buchungen,
                gleicherBeginn: beginnDoppelt(pruefung.buchungen, geaenderteIds, gespeicherteZeiten),
            });
            return;
        }
        await schicke(pruefung.buchungen, geaenderteIds);
    };

    const kuerzenUndSpeichern = async () => {
        if (!rueckfrage) return;
        setRueckfrage(null);
        const { buchungen: gekuerzt, geaenderteIds: durchKuerzen } = rueckfrage.kuerzung;
        const geaendert = new Set([...geaenderteIds, ...durchKuerzen]);
        standUebernehmen(gekuerzt, durchKuerzen);
        // Erst durch das Kürzen geänderte Buchungen sind noch ungeprüft (z. B. ohne Tätigkeit).
        const { meldungen } = pruefeVorDemSpeichern(gekuerzt, geaendert, {});
        if (meldungen.length > 0) {
            meldungen.forEach(meldung => toast.error(meldung));
            return;
        }
        await schicke(gekuerzt, geaendert);
    };

    const trotzdemSpeichern = async () => {
        if (!rueckfrage) return;
        setRueckfrage(null);
        await schicke(rueckfrage.geprueft, geaenderteIds);
    };

    return { speichert, gespeichert, speichereAlle, rueckfrage, kuerzenUndSpeichern, trotzdemSpeichern, rueckfrageAbbrechen: () => setRueckfrage(null) };
}
