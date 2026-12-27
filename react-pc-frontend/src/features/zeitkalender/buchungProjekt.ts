import { projektAnzeige } from '../../lib/projektAnzeige';
import type { Arbeitsgang, Buchung, Projekt } from './kalenderTypen';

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

/** „Nummer – Bauvorhaben (Kunde) · Tätigkeit“ bzw. „Pause“, für Hinweise außerhalb der Buchungszeile. */
export function buchungKurzname(buchung: Buchung, projekte: Projekt[], arbeitsgaenge: Arbeitsgang[]): string {
    if (buchung.typ === 'PAUSE') return 'Pause';
    // Der Name an der Buchung ist nach einem Wechsel der Tätigkeit veraltet, deshalb zählt zuerst die ID.
    const taetigkeit = arbeitsgaenge.find(a => a.id === buchung.arbeitsgangId)?.beschreibung ?? buchung.arbeitsgangName;
    return [buchungProjektText(buchung, projekte), taetigkeit].filter(Boolean).join(' · ') || 'Ohne Projekt';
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
