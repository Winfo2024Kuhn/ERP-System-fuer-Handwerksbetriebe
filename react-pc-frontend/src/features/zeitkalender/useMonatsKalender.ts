import { useEffect, useRef, useState } from 'react';
import { istVollstaendigerJahresSaldo, type JahresSaldo } from './jahresSaldo';
import type { KalenderData, KalenderTag } from './kalenderTypen';

interface Optionen {
    mitarbeiterId: number | null;
    jahr: number;
    monat: number;
    /** „id/jahr/monat“ aus `useKalenderAuswahl`; steht danach in `kalender.schluessel`. */
    schluessel: string;
}

/** Tage und Summen des gewählten Monats, dazu Stundenkonto und Resturlaub des Jahres. */
export function useMonatsKalender({ mitarbeiterId, jahr, monat, schluessel }: Optionen) {
    const [kalender, setKalender] = useState<KalenderData | null>(null);
    const [laedt, setLaedt] = useState(false);
    const [saldo, setSaldo] = useState<JahresSaldo | null>(null);
    // Beim schnellen Mitarbeiterwechsel dürfen verspätete Antworten den neuen Stand nicht überschreiben
    const saldoAnfrageRef = useRef(0);

    /**
     * Das Büro fragt über die Mitarbeiter-ID ab, nicht über den Anmelde-Code der App:
     * fremde Codes sieht nur noch der Admin.
     *
     * Am PC zählt das Stundenkonto bis zum Ende des gewählten Jahres, im laufenden Jahr bis heute.
     * Die Handy-App rechnet dagegen immer bis heute (gesamtBisHeute=true).
     */
    const ladeSaldo = async () => {
        const anfrage = ++saldoAnfrageRef.current;
        if (!mitarbeiterId) return;
        try {
            const res = await fetch(`/api/zeitverwaltung/mitarbeiter/${encodeURIComponent(String(mitarbeiterId))}/saldo?jahr=${jahr}`);
            if (!res.ok) return;
            const data = await res.json();
            if (anfrage !== saldoAnfrageRef.current) return;
            // Geschäftsführung (ohne Zeitkonto) und nicht gefundene Mitarbeiter liefern kein "gesamt"
            setSaldo(istVollstaendigerJahresSaldo(data) ? { ...data, mitarbeiterId, jahr } as JahresSaldo : null);
        } catch (err) {
            console.error('Fehler beim Laden des Jahressaldos:', err);
        }
    };

    /** Holt den Monat, danach den Jahressaldo. Setzt Zustand erst, wenn der Server geantwortet hat. */
    const holeMonat = (): Promise<void> => fetch(`/api/zeitverwaltung/kalender?mitarbeiterId=${mitarbeiterId}&jahr=${jahr}&monat=${monat}`)
        .then(res => res.json())
        .then(data => {
            if (!data || typeof data !== 'object') {
                setKalender(null);
                return;
            }
            const tage = (Array.isArray(data.tage) ? data.tage : []).map((tag: KalenderTag) => ({
                ...tag,
                buchungen: Array.isArray(tag.buchungen) ? tag.buchungen : [],
            }));
            setKalender({ ...data, tage, schluessel });
        })
        .catch(err => {
            console.error('Fehler beim Laden:', err);
            setKalender(null);
        })
        .then(() => {
            setLaedt(false);
            void ladeSaldo();
        });

    const laden = async () => {
        if (!mitarbeiterId) return;
        setLaedt(true);
        await holeMonat();
    };

    // Anderer Mitarbeiter oder Monat: Ladeanzeige sofort an, bevor der Effekt unten lädt.
    const [geladenerSchluessel, setGeladenerSchluessel] = useState<string | null>(null);
    if (geladenerSchluessel !== schluessel) {
        setGeladenerSchluessel(schluessel);
        if (mitarbeiterId) setLaedt(true);
    }

    useEffect(() => {
        if (mitarbeiterId) void holeMonat();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [mitarbeiterId, jahr, monat]);

    return {
        kalender, laedt, laden,
        /** Nur der Saldo, der zu Mitarbeiter und Jahr passt – nach einem Wechsel nie fremde Zahlen zeigen. */
        saldo: saldo?.mitarbeiterId === mitarbeiterId && saldo.jahr === jahr ? saldo : null,
    };
}
