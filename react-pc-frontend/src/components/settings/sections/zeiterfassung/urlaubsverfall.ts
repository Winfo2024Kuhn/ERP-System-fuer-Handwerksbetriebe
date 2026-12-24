import type { UrlaubsverfallRegel } from './zeiterfassungApi';

export const STANDARD_REGEL: UrlaubsverfallRegel = { verfaellt: true, tag: 31, monat: 3 };

const MONATE = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];
export const MONAT_OPTIONEN = MONATE.map((name, i) => ({ value: String(i + 1), label: name }));
/** Tage je Monat; der 29. Februar wird in Jahren ohne Schalttag zum 28. */
const TAGE_IM_MONAT = [31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];
export const tageImMonat = (monat: number) => TAGE_IM_MONAT[monat - 1] ?? 31;

export function verfallsTagText(regel: UrlaubsverfallRegel): string {
    return `${regel.tag}. ${MONATE[regel.monat - 1] ?? ''}`;
}

/** Prüft die Regel vor dem Speichern – gibt den Fehlertext oder `''` zurück. */
export function pruefeRegel(regel: UrlaubsverfallRegel): string {
    const max = TAGE_IM_MONAT[regel.monat - 1];
    if (!max || regel.tag < 1 || regel.tag > max) return 'Diesen Tag gibt es nicht. Bitte ein gültiges Datum wählen.';
    return '';
}

/** Liegt der Tag vor dem gesetzlichen 31. März? */
export function vorGesetzlichemTag(regel: UrlaubsverfallRegel): boolean {
    return regel.monat < 3 || (regel.monat === 3 && regel.tag < 31);
}

/** Unvollständige Antworten fallen auf den gesetzlichen Standard zurück – wie im Backend. */
export function bereinigeRegel(regel: Partial<UrlaubsverfallRegel> | null | undefined): UrlaubsverfallRegel {
    const kandidat = {
        verfaellt: regel?.verfaellt !== false,
        tag: Number.isInteger(regel?.tag) ? Number(regel?.tag) : STANDARD_REGEL.tag,
        monat: Number.isInteger(regel?.monat) ? Number(regel?.monat) : STANDARD_REGEL.monat,
    };
    return pruefeRegel(kandidat) ? { ...STANDARD_REGEL, verfaellt: kandidat.verfaellt } : kandidat;
}
