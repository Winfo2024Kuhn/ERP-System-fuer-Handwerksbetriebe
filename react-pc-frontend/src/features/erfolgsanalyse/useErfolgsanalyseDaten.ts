import { useCallback, useEffect, useState } from 'react';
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

    // Lade Daten (als Promise-Kette: Zustand wird erst gesetzt, wenn die Antworten da sind)
    const loadData = useCallback(() => {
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
                if (statsRes.ok) {
                    const stats = await statsRes.json();
                    setStatistiken(stats);
                } else {
                    setStatistiken(null);
                    toast.error('Die Zahlen für Umsatz und Gewinn konnten nicht geladen werden. Bitte „Neu laden“ klicken.');
                }

                if (liefkostenRes.ok) {
                    const liefkosten = await liefkostenRes.json();
                    setLieferantenkostenJahre(Array.isArray(liefkosten) ? liefkosten : []);
                }

                if (liefPerfRes.ok) {
                    const liefPerf = await liefPerfRes.json();
                    setLieferantPerformance(Array.isArray(liefPerf) ? liefPerf : []);
                }

                if (websiteRes.ok) {
                    // 204 No Content -> noch kein Snapshot vorhanden
                    if (websiteRes.status === 204) {
                        setWebsiteAnalytics(null);
                    } else {
                        const snap: WebsiteAnalyticsSnapshotDto = await websiteRes.json();
                        setWebsiteAnalytics(snap);
                    }
                } else {
                    setWebsiteAnalytics(null);
                }

                if (kostenstellenRes.ok) {
                    const ks = await kostenstellenRes.json();
                    setKostenstellenVergleich(Array.isArray(ks) ? ks : []);
                } else {
                    setKostenstellenVergleich([]);
                }
            })
            .catch(() => {
                setStatistiken(null);
                toast.error('Die Erfolgsanalyse konnte nicht geladen werden. Bitte Verbindung prüfen und „Neu laden“ klicken.');
            })
            .finally(() => {
                setLoading(false);
            });
    }, [jahr, monat, toast]);

    // Initial laden
    useEffect(() => {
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
        stillNachladen: () => void loadData(),
    };
}
