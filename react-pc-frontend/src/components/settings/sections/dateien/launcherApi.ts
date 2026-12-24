export interface MacBefehl {
    befehl: string;
    gueltigMinuten: number;
}

const WINDOWS_DATEINAME = 'ERP-Dateien-oeffnen-Windows.bat';
/** Nur schlichte Dateinamen mit der erwarteten Endung übernehmen, alles andere fällt auf den Standard zurück. */
const ERLAUBTER_WINDOWS_DATEINAME = /^[A-Za-z0-9._-]{1,100}\.bat$/;
const STANDARD_GUELTIG_MINUTEN = 10;

export function dateinameAusAntwort(res: Response): string {
    const kopf = res.headers.get('Content-Disposition') ?? '';
    const kodiert = /filename\*=UTF-8''([^;]+)/i.exec(kopf)?.[1];
    let name: string | undefined;
    try {
        name = kodiert ? decodeURIComponent(kodiert) : /filename="?([^";]+)"?/i.exec(kopf)?.[1];
    } catch {
        name = undefined;
    }
    return name && ERLAUBTER_WINDOWS_DATEINAME.test(name) ? name : WINDOWS_DATEINAME;
}

export function speichereDatei(blob: Blob, dateiname: string) {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = dateiname;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
}

/** Liest die Antwort des Servers; alles, was nicht wie ein Befehl aussieht, gilt als Fehler. */
export function alsMacBefehl(daten: unknown): MacBefehl | null {
    if (typeof daten !== 'object' || daten === null) return null;
    const { befehl, gueltigMinuten } = daten as Partial<Record<keyof MacBefehl, unknown>>;
    if (typeof befehl !== 'string' || !befehl.trim()) return null;
    return {
        befehl,
        gueltigMinuten: typeof gueltigMinuten === 'number' && gueltigMinuten > 0 ? gueltigMinuten : STANDARD_GUELTIG_MINUTEN,
    };
}
