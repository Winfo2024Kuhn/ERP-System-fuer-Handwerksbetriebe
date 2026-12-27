import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { Mitarbeiter } from './kalenderTypen';

export type MitarbeiterFilter = 'AKTIV' | 'INAKTIV' | 'ALLE';

const passtZumFilter = (m: Mitarbeiter, filter: MitarbeiterFilter) =>
    filter === 'ALLE' || (filter === 'AKTIV' ? m.aktiv !== false : m.aktiv === false);

/** Wen und welchen Monat zeigt der Zeitkalender? Mitarbeiter, Monat und Jahr stehen in der Adresse. */
export function useKalenderAuswahl() {
    const [searchParams, setSearchParams] = useSearchParams();
    const [mitarbeiter, setMitarbeiter] = useState<Mitarbeiter[]>([]);
    const [filter, setFilter] = useState<MitarbeiterFilter>('AKTIV');

    const heute = new Date();
    const jahrAusAdresse = Number(searchParams.get('jahr'));
    const monatAusAdresse = Number(searchParams.get('monat'));
    const idAusAdresse = Number(searchParams.get('mitarbeiterId'));
    const jahr = Number.isInteger(jahrAusAdresse) && jahrAusAdresse >= 1000 && jahrAusAdresse <= 9999 ? jahrAusAdresse : heute.getFullYear();
    const monat = Number.isInteger(monatAusAdresse) && monatAusAdresse >= 1 && monatAusAdresse <= 12 ? monatAusAdresse : heute.getMonth() + 1;
    const mitarbeiterId = Number.isSafeInteger(idAusAdresse) && idAusAdresse > 0 ? idAusAdresse : null;

    const setze = (name: string, wert: number, optionen?: { replace: boolean }) => setSearchParams(prev => {
        const naechste = new URLSearchParams(prev);
        naechste.set(name, String(wert));
        return naechste;
    }, optionen);
    const waehleMitarbeiter = (id: number) => setze('mitarbeiterId', id, { replace: true });

    useEffect(() => {
        fetch('/api/mitarbeiter')
            .then(res => res.json())
            .then(data => {
                const liste: Mitarbeiter[] = Array.isArray(data) ? data : [];
                setMitarbeiter(liste);
                if (liste.length > 0 && !mitarbeiterId) {
                    waehleMitarbeiter((liste.find(m => m.aktiv !== false) || liste[0]).id);
                } else if (liste.find(m => m.id === mitarbeiterId)?.aktiv === false) {
                    setFilter('INAKTIV');
                }
            });
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    /** Neuer Filter; passt der gewählte Mitarbeiter nicht mehr dazu, springt die Auswahl auf den ersten Treffer. */
    const waehleFilter = (neu: MitarbeiterFilter) => {
        setFilter(neu);
        const treffer = mitarbeiter.filter(m => passtZumFilter(m, neu));
        if (treffer.length > 0 && !treffer.some(m => m.id === mitarbeiterId)) waehleMitarbeiter(treffer[0].id);
    };

    return {
        jahr, monat, mitarbeiterId, filter,
        /** Schlüssel „id/jahr/monat“ – so heißt auch der Pfad des Monatsabschlusses. */
        schluessel: `${mitarbeiterId}/${jahr}/${monat}`,
        aktuellerMitarbeiter: mitarbeiter.find(m => m.id === mitarbeiterId),
        gefilterteMitarbeiter: mitarbeiter.filter(m => passtZumFilter(m, filter)),
        mitarbeiterGeladen: mitarbeiter.length > 0,
        waehleMitarbeiter, waehleFilter,
        waehleJahr: (wert: number) => setze('jahr', wert),
        waehleMonat: (wert: number) => setze('monat', wert),
    };
}

export type KalenderAuswahl = ReturnType<typeof useKalenderAuswahl>;
