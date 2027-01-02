import { useCallback, useMemo, useState } from 'react';
import { istSkontoDokument, istSkontoRechnung, type SkontoWerte } from '../../../lib/skonto';
import { flattenBlocksForPdf } from '../helpers';
import type { DocBlock } from '../types';
import { hatSkontoPlatzhalter, skontoChipTexte, skontoHinweis, skontoTexte } from '../../../lib/skontoPlatzhalter';

interface Vorlagenfeld {
    page: number;
    content?: string;
}

const textfelder = (blocks: DocBlock[]) => flattenBlocksForPdf(blocks).flatMap(b => [b.content, b.description]);

/** Steht das Skonto schon über einen Platzhalter im Text oder auf Seite 1 der Briefvorlage? (Seite 1 wie auf dem Server.) */
export const stehtSkontoImText = (vorlage: readonly Vorlagenfeld[], blocks: DocBlock[]): boolean =>
    hatSkontoPlatzhalter([...vorlage.filter(feld => feld.page === 1).map(feld => feld.content), ...textfelder(blocks)]);

interface Parameter {
    /** `undefined` = noch nicht bekannt: dann weder Satz noch Hinweis. */
    skonto: SkontoWerte | null | undefined;
    dokumentTyp: string;
    datum: string;
    brutto: number | null;
    blocks: DocBlock[];
    nurLesen: boolean;
}

/** Skonto in den Texten des Dokuments: Chip-Texte, der automatische Satz unter der Summe und der Hinweis. */
export function useSkontoImText({ skonto, dokumentTyp, datum, brutto, blocks, nurLesen }: Parameter) {
    const [vorlageHatSkonto, setVorlageHatSkonto] = useState(false);
    const merkeVorlage = useCallback((felder: readonly Vorlagenfeld[]) => setVorlageHatSkonto(stehtSkontoImText(felder, [])), []);

    const werte = useMemo(
        () => skontoTexte({ werte: skonto ?? null, dokumentTyp, datumIso: datum, brutto }),
        [skonto, dokumentTyp, datum, brutto],
    );
    const chipTexte = useMemo(() => skontoChipTexte(werte, !!skonto), [werte, skonto]);
    const texte = useMemo(() => textfelder(blocks), [blocks]);

    return {
        chipTexte,
        merkeVorlage,
        /** Satz, der von selbst unter der Summe steht; `null` ohne Skonto oder wenn er schon im Text steht. */
        satz: !vorlageHatSkonto && !hatSkontoPlatzhalter(texte) ? werte.SKONTO || null : null,
        hinweis: skonto === undefined || nurLesen || !istSkontoDokument(dokumentTyp)
            ? null
            : skontoHinweis({ texte, an: skonto !== null, istRechnung: istSkontoRechnung(dokumentTyp) }),
    };
}
