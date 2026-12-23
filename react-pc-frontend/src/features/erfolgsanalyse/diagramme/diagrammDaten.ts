import type {
    ConversionRateDto, KategorieUmsatzVergleich, KostenstelleVergleich, OrtHeatmapDto, WebsiteAnalyticsSnapshotDto,
} from '../erfolgsanalyseTypen';
import { BALKEN_ROSE, BALKEN_SLATE, CHART_COLORS } from './diagrammGrundlagen';

/** Zwei Balken je Eintrag: dieses und letztes Jahr. */
function baueJahresvergleich(labels: string[], diesesJahr: number[], letztesJahr: number[]) {
    return {
        labels,
        datasets: [
            { label: 'Dieses Jahr', data: diesesJahr, ...BALKEN_ROSE },
            { label: 'Letztes Jahr', data: letztesJahr, ...BALKEN_SLATE },
        ],
    };
}

/** „Kategorie-Performance“: Menge je Kategorie, Einheit in Klammern. */
export function baueKategorieDaten(kategorien: KategorieUmsatzVergleich[] | null | undefined) {
    if (!kategorien || kategorien.length === 0) return null;
    const labels = kategorien.map(k => {
        const name = k.kategorie || 'Unbekannt';
        return k.verrechnungseinheit ? `${name} (${k.verrechnungseinheit})` : name;
    });
    return baueJahresvergleich(labels, kategorien.map(k => k.diesesJahr), kategorien.map(k => k.letztesJahr));
}

/** Nur Kostenstellen mit Kosten in diesem oder letztem Jahr, absteigend nach diesem Jahr. */
export function baueKostenstellenDaten(kostenstellen: KostenstelleVergleich[]) {
    const relevant = kostenstellen
        .filter(k => (k.summeDiesesJahr || 0) > 0 || (k.summeVorjahr || 0) > 0)
        .sort((a, b) => (b.summeDiesesJahr || 0) - (a.summeDiesesJahr || 0));
    if (relevant.length === 0) return null;
    return baueJahresvergleich(
        relevant.map(k => k.bezeichnung), relevant.map(k => k.summeDiesesJahr || 0), relevant.map(k => k.summeVorjahr || 0),
    );
}

/** „Regionale Verteilung“: Projekte in den ersten zehn Orten. */
export function baueOrteDaten(orte: OrtHeatmapDto[] | null | undefined) {
    if (!orte || orte.length === 0) return null;
    const top10 = orte.slice(0, 10);
    return {
        labels: top10.map(o => o.ort || o.plz || 'Unbekannt'),
        datasets: [{
            label: 'Projekte',
            data: top10.map(o => o.projekte),
            backgroundColor: CHART_COLORS,
        }],
    };
}

/** Beauftragte gegen offene Anfragen; zusammen ergeben sie alle Anfragen (100 %). */
export function baueKonversionDaten(konversion: ConversionRateDto | null | undefined) {
    if (!konversion) return null;
    const { anfragenGesamt, anfragenZuProjekt } = konversion;
    if (anfragenGesamt === 0 && anfragenZuProjekt === 0) return null;
    return {
        labels: ['Konvertiert', 'Offen / Nicht beauftragt'],
        datasets: [{
            data: [anfragenZuProjekt, Math.max(0, anfragenGesamt - anfragenZuProjekt)],
            backgroundColor: [
                'rgba(225, 29, 72, 0.8)', // Rose für Konvertiert
                'rgba(148, 163, 184, 0.4)', // Helles Grau für Offen
            ],
            borderWidth: 0,
        }],
    };
}

/** Anfrage-Trichter der Website, je Schritt blasser. */
export function baueTrichterDaten(trichter: WebsiteAnalyticsSnapshotDto['funnel'] | null | undefined) {
    if (!trichter || trichter.length === 0) return null;
    return {
        labels: trichter.map(f => f.label || f.name),
        datasets: [{
            label: 'Besucher',
            data: trichter.map(f => f.count),
            backgroundColor: [
                'rgba(225, 29, 72, 0.85)',
                'rgba(225, 29, 72, 0.7)',
                'rgba(225, 29, 72, 0.55)',
                'rgba(225, 29, 72, 0.4)',
            ],
            borderWidth: 0,
        }],
    };
}

/** Womit die Website besucht wird (Handy, PC …). */
export function baueGeraeteDaten(geraete: WebsiteAnalyticsSnapshotDto['devices'] | null | undefined) {
    if (!geraete || geraete.length === 0) return null;
    return {
        labels: geraete.map(d => d.device || 'Unbekannt'),
        datasets: [{
            data: geraete.map(d => d.count),
            backgroundColor: CHART_COLORS,
            borderWidth: 0,
        }],
    };
}
