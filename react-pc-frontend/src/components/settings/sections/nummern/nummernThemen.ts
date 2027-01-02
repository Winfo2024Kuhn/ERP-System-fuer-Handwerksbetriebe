import type { ThemenGruppe } from '../../../themen/themen';
import { formatOptionen, formatVon } from './formate';
import { BEREICH_NAMEN, type NummernBereich, type NummernRegel } from './nummernTypen';

/** Kennung in der Adresse je Bereich, z. B. `#nummern/dokumente`. */
const THEMEN: readonly { id: string; bereich: NummernBereich }[] = [
    { id: 'auftraege', bereich: 'AUFTRAG' },
    { id: 'dokumente', bereich: 'DOKUMENT' },
    { id: 'anfragen', bereich: 'ANFRAGE' },
];

/** Gruppe „Nummern“ im Reiter „Nummern & Belege“: je Bereich das gewählte Format, dazu das Protokoll. */
export function nummernThemen(regeln: NummernRegel[] | null, aenderungen: number | null, jahr: number): ThemenGruppe[] {
    const formatName = (bereich: NummernBereich) => {
        const regel = regeln?.find((r) => r.bereich === bereich);
        return regel && formatOptionen(bereich, jahr).find((o) => o.value === formatVon(regel))?.label;
    };
    return [{
        titel: 'Nummern',
        eintraege: [
            ...THEMEN.map(({ id, bereich }) => ({ id, label: BEREICH_NAMEN[bereich], stand: formatName(bereich) })),
            { id: 'protokoll', label: 'Protokoll der Änderungen', stand: aenderungenText(aenderungen) },
        ],
    }];
}

function aenderungenText(anzahl: number | null): string | undefined {
    if (anzahl === null) return undefined;
    if (anzahl === 0) return 'noch keine';
    return anzahl === 1 ? '1 Änderung' : `${anzahl} Änderungen`;
}

/** Bereich eines Themas; `null` für das Protokoll. */
export const bereichVon = (thema: string): NummernBereich | null => THEMEN.find((t) => t.id === thema)?.bereich ?? null;
