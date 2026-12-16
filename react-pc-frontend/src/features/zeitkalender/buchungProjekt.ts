import { projektAnzeige } from '../../lib/projektAnzeige';
import type { Buchung, Projekt } from './kalenderTypen';

/**
 * Beschriftung des gebuchten Projekts („Nummer – Bauvorhaben (Kunde)“).
 * Quelle sind die Felder der Buchung, damit auch abgeschlossene Projekte vollständig
 * erscheinen; fehlt dort etwas, hilft die Liste offener Projekte aus. `''` = nichts bekannt.
 */
export function buchungProjektText(buchung: Buchung, projekte: Projekt[] = []): string {
    const p = projekte.find(pr => pr.id === buchung.projektId);
    return projektAnzeige({
        auftragsnummer: buchung.projektAuftragsnummer || p?.auftragsnummer,
        bauvorhaben: buchung.projektName || p?.bauvorhaben,
        kunde: buchung.projektKunde || p?.kunde,
    });
}

/** Felder einer Buchung nach der Wahl eines Projekts im Suchdialog. */
export function projektFelder(projekt: { id: number; bauvorhaben: string; auftragsnummer?: string; kunde?: string }): Partial<Buchung> {
    return {
        projektId: projekt.id,
        projektName: projekt.bauvorhaben,
        projektAuftragsnummer: projekt.auftragsnummer ?? null,
        projektKunde: projekt.kunde ?? null,
    };
}
