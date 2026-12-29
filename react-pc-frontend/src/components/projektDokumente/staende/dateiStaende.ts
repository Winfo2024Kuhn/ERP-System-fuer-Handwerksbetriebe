import type { ConfirmOptions } from '../../ui/confirm-dialog';
import { formatBytes } from '../../../lib/dateiGroesse';
import { formatDatumUhrzeit } from '../../../lib/datum';
import type { ProjektDokument } from '../../../types';
import { istBearbeitbareDatei } from '../projektDokumentArt';

/** Ein aufgehobener Stand einer Planungsdatei (`docs/datei-staende-api.md`). */
export interface DateiStand {
    id: number;
    /** Änderungszeit der Datei in deutscher Ortszeit, ohne Zone. */
    gespeichertAm: string;
    dateigroesse: number;
    aktuell: boolean;
    /** `EINGESCHALTET`, `GEAENDERT`, `VOR_WIEDERHERSTELLEN` oder `WIEDERHERGESTELLT`. */
    anlass: string;
}

export interface DateiStaende {
    aktiv: boolean;
    maxStaende: number;
    /** `null`, wenn die Datei im Ordner fehlt. */
    dateigroesse: number | null;
    zusatzSpeicherMax: number | null;
    belegterSpeicher: number;
    /** Warum der letzte Stand fehlt: `KEIN_PLATZ` oder `NICHT_LESBAR`, sonst `null`. */
    letzterFehler?: string | null;
    /** Neueste zuerst, höchstens fünf. */
    staende: DateiStand[];
}

/** So viele Stände hebt das Programm je Datei auf. Vor dem Hochladen kennt der Server die Datei noch nicht. */
const STAENDE_JE_DATEI = 5;

const ANLASS: Record<string, string> = {
    EINGESCHALTET: 'Erster Stand beim Einschalten',
    GEAENDERT: 'Datei geändert',
    VOR_WIEDERHERSTELLEN: 'Vor dem Wiederherstellen gesichert',
    WIEDERHERGESTELLT: 'Wiederhergestellt',
};

const LETZTER_FEHLER = new Map([
    ['KEIN_PLATZ', 'Auf dem Server ist zu wenig Speicherplatz frei. Schaff Platz, dann geht es von selbst weiter.'],
    ['NICHT_LESBAR', 'Die Datei ließ sich nicht lesen. Das Programm versucht es von selbst wieder.'],
]);

/** Warnung für die Ansicht; `null` ohne Fehler und bei Werten, die diese Oberfläche noch nicht kennt. */
export function letzterFehlerText(letzterFehler: string | null | undefined): string | null {
    const grund = LETZTER_FEHLER.get(letzterFehler ?? '');
    return grund ? `Der letzte Stand konnte nicht gespeichert werden: ${grund}` : null;
}

export const anlassText = (anlass: string): string => ANLASS[anlass] ?? '';

export const passendeDateien = (dateien: File[]): File[] => dateien.filter(d => istBearbeitbareDatei(d.name));

export const summeGroesse = (dateien: File[]): number => dateien.reduce((summe, d) => summe + d.size, 0);

export function speicherHinweis(groesse: number, zusatz: number = groesse * STAENDE_JE_DATEI): string {
    return `Das braucht bis zu fünfmal so viel Speicher zusätzlich: jetzt ${formatBytes(groesse)}, mit Ständen bis zu ${formatBytes(zusatz)} mehr.`;
}

/** Warnung nach dem Hochladen mit Ständen, wenn das Einschalten nicht überall geklappt hat; sonst `null`. */
export function staendeFehlenText(hochgeladen: ProjektDokument[]): string | null {
    const ohne = hochgeladen.filter(d => istBearbeitbareDatei(d.originalDateiname) && !d.staendeAktiv);
    if (ohne.length === 0) return null;
    return ohne.length === 1
        ? `„${ohne[0].originalDateiname}“ ist hochgeladen, frühere Stände werden aber noch nicht aufgehoben. Schalte das an der Datei über „Frühere Stände“ ein.`
        : `${ohne.length} Dateien sind hochgeladen, frühere Stände werden dort aber noch nicht aufgehoben. Schalte das an jeder Datei über „Frühere Stände“ ein.`;
}

export function wiederherstellenFrage(name: string, gespeichertAm: string): ConfirmOptions {
    return {
        title: 'Stand wiederherstellen?',
        message: `„${name}“ bekommt wieder den Inhalt vom ${formatDatumUhrzeit(gespeichertAm)}.\n\n`
            + 'Schließ die Datei vorher überall in Excel, HiCAD oder Tenado. Sonst können deine Änderungen verloren gehen oder den Stand wieder überschreiben.\n\n'
            + 'Der jetzige Inhalt wird vorher als Stand gesichert.',
        confirmLabel: 'Wiederherstellen',
        variant: 'info',
        standardFokus: 'abbrechen',
    };
}

export function ausschaltenFrage(name: string): ConfirmOptions {
    return {
        title: 'Keine Stände mehr aufheben?',
        message: `Alle aufgehobenen Stände von „${name}“ werden gelöscht. Das geht nicht rückgängig. Die Datei selbst bleibt.`,
        confirmLabel: 'Stände löschen',
        variant: 'danger',
        standardFokus: 'abbrechen',
    };
}
