import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type {
    KostenstelleVergleich, LieferantenkostenJahr, LieferantPerformance, UmsatzStatistiken, WebsiteAnalyticsSnapshotDto,
} from './erfolgsanalyseTypen';

/**
 * Lädt die fünf Auswertungen der Erfolgsanalyse für Jahr und Monat (`''` = ganzes Jahr).
 * `neuLaden` zeigt die Ladeanzeige und vergisst den hervorgehobenen Lieferanten,
 * `stillNachladen` tauscht nur die Zahlen aus.
 */
export function useErfolgsanalyseDaten(jahr: number, monat: string) {
    const toast = useToast();
    const [loading, setLoading] = useState(true);
    const [statistiken, setStatistiken] = useState<UmsatzStatistiken | null>(null);
    const [lieferantenkostenJahre, setLieferantenkostenJahre] = useState<LieferantenkostenJahr[]>([]);
    const [lieferantPerformance, setLieferantPerformance] = useState<LieferantPerformance[]>([]);
    const [websiteAnalytics, setWebsiteAnalytics] = useState<WebsiteAnalyticsSnapshotDto | null>(null);
    const [kostenstellenVergleich, setKostenstellenVergleich] = useState<KostenstelleVergleich[]>([]);

    // Der markierte Lieferant wird über seinen Platz geführt, nicht über den Namen –
    // im Bestand gibt es Lieferanten-Dubletten mit identischem Namen.
    const [hervorgehobenerRang, setHervorgehobenerRang] = useState<number | null>(null);

    // Neuer Zeitraum: Ladeanzeige an und Markierung weg, bevor der Effekt neu lädt.
    // Mit neuen Daten gilt eine neue Rangfolge – die alte Markierung würde
    // auf einen anderen Lieferanten zeigen.
    const zeitraumSchluessel = `${jahr}-${monat}`;
    const [geladenerZeitraum, setGeladenerZeitraum] = useState(zeitraumSchluessel);
    if (geladenerZeitraum !== zeitraumSchluessel) {
        setGeladenerZeitraum(zeitraumSchluessel);
        setLoading(true);
        setHervorgehobenerRang(null);
    }

    // Nur der jüngste Abruf darf Zahlen, Meldung und Ladeanzeige setzen. Sonst überschreibt nach einem
    // schnellen Zeitraumwechsel die späte Antwort zum alten Zeitraum die neuen Zahlen.
    const letzterAbruf = useRef(0);

    // Lade Daten (als Promise-Kette: Zustand wird erst gesetzt, wenn die Antworten da sind)
    const loadData = useCallback(() => {
        const nummer = ++letzterAbruf.current;
        const istUeberholt = () => nummer !== letzterAbruf.current;
        const params = new URLSearchParams({ jahr: jahr.toString() });
        if (monat) params.append('monat', monat);
        const zeitraum = params.toString();

        return Promise.all([
            fetch(`/api/projekte/umsatz/statistiken?${zeitraum}`),
            fetch('/api/projekte/umsatz/lieferantenkosten-jahresuebersicht'),
            fetch(`/api/projekte/umsatz/lieferanten-performance?${zeitraum}`),
            fetch('/api/website-analytics/latest'),
            fetch(`/api/bestellungen-uebersicht/kostenstellen/auswertung?${zeitraum}`),
        ])
            .then(async ([statsRes, liefkostenRes, liefPerfRes, websiteRes, kostenstellenRes]) => {
                const stats: UmsatzStatistiken | null = statsRes.ok ? await statsRes.json() : null;
                const liefkosten: unknown = liefkostenRes.ok ? await liefkostenRes.json() : null;
                const liefPerf: unknown = liefPerfRes.ok ? await liefPerfRes.json() : null;
                // 204 No Content -> noch kein Snapshot vorhanden
                const website: WebsiteAnalyticsSnapshotDto | null =
                    websiteRes.ok && websiteRes.status !== 204 ? await websiteRes.json() : null;
                const kostenstellen: unknown = kostenstellenRes.ok ? await kostenstellenRes.json() : null;
                if (istUeberholt()) return;

                setStatistiken(stats);
                if (!statsRes.ok) {
                    toast.error('Die Zahlen für Umsatz und Ausgaben konnten nicht geladen werden. Bitte „Neu laden“ klicken.');
                }
                if (liefkostenRes.ok) setLieferantenkostenJahre(Array.isArray(liefkosten) ? liefkosten : []);
                if (liefPerfRes.ok) setLieferantPerformance(Array.isArray(liefPerf) ? liefPerf : []);
                setWebsiteAnalytics(website);
                setKostenstellenVergleich(Array.isArray(kostenstellen) ? kostenstellen : []);
            })
            .catch(() => {
                if (istUeberholt()) return;
                setStatistiken(null);
                toast.error('Die Erfolgsanalyse konnte nicht geladen werden. Bitte Verbindung prüfen und „Neu laden“ klicken.');
            })
            .finally(() => {
                if (!istUeberholt()) setLoading(false);
            });
    }, [jahr, monat, toast]);

    // Wer später nachlädt (z. B. „Rückgängig“ im Toast nach einem Zeitraumwechsel), hält noch die alte
    // Funktion in der Hand. Über den Ref lädt er trotzdem den Zeitraum, der jetzt gewählt ist.
    const aktuellesLaden = useRef(loadData);
    useEffect(() => {
        aktuellesLaden.current = loadData;
        void loadData();
    }, [loadData]);

    const neuLaden = () => {
        setLoading(true);
        setHervorgehobenerRang(null);
        void loadData();
    };

    return {
        loading,
        statistiken,
        lieferantenkostenJahre,
        lieferantPerformance,
        websiteAnalytics,
        kostenstellenVergleich,
        hervorgehobenerRang,
        setHervorgehobenerRang,
        zeitraumSchluessel,
        neuLaden,
        stillNachladen: () => void aktuellesLaden.current(),
    };
}
