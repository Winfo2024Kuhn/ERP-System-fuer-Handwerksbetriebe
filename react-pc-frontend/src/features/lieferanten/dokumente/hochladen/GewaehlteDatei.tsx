import { LokaleDatei } from '../../../../components/dokumentPruefen/LokaleDatei';
import { LesefassungVorschau } from '../LesefassungVorschau';
import { useLesefassungVorschau } from '../useLesefassungVorschau';

/** Linke Seite: PDF oder Foto, bei einer XML die Lesefassung vom Server. */
export function GewaehlteDatei({ datei, lieferantId }: { datei: File; lieferantId: number | string }) {
    const lesefassung = useLesefassungVorschau(lieferantId, datei);
    return lesefassung.aktiv ? <LesefassungVorschau stand={lesefassung} className="min-h-0 w-full flex-1 bg-white" /> : <LokaleDatei datei={datei} />;
}
