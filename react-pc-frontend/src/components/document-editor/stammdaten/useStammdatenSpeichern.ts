import { useCallback, useMemo, useState, type Dispatch, type SetStateAction } from 'react';
import { useToast } from '../../ui/toast';
import { weichtVonLeistungAb } from '../helpers';
import { findeBlockTief, zielBehaelterVon } from '../blockVerschieben';
import type { AenderungsAuftrag } from '../useDokumentVerlauf';
import type { TextbausteinDto } from '../../textbaustein/typen';
import type { DocBlock, LeistungApiDto, TextbausteinApiDto } from '../types';
import type { LeistungGespeichert } from './LeistungStammdatenDialog';
import type { StammdatenModus } from './StammdatenSpeicherWahl';

interface Optionen {
    blocks: DocBlock[];
    isLocked: boolean;
    leistungen: LeistungApiDto[];
    setLeistungen: Dispatch<SetStateAction<LeistungApiDto[]>>;
    textbausteine: TextbausteinApiDto[];
    setTextbausteine: Dispatch<SetStateAction<TextbausteinApiDto[]>>;
    /** `verlauf.aendern` des Editors: Verknüpfungen landen als ein Schritt im Verlauf. */
    aendern: (auftrag: AenderungsAuftrag) => boolean;
}

type Offen = { art: 'leistung' | 'textbaustein'; blockId: string } | null;

/** Setzt Felder an einem Block auf oberster Ebene oder in einem Bauabschnitt. */
function mitFeldern(blocks: DocBlock[], id: string, felder: Partial<DocBlock>): DocBlock[] {
    return blocks.map(b => {
        if (b.id === id) return { ...b, ...felder };
        if (b.type === 'SECTION_HEADER' && b.children?.some(c => c.id === id)) {
            return { ...b, children: b.children.map(c => c.id === id ? { ...c, ...felder } : c) };
        }
        return b;
    });
}

const alsEditorDto = (dto: TextbausteinDto): TextbausteinApiDto => ({
    id: dto.id, name: dto.name, typ: dto.typ, beschreibung: dto.beschreibung, html: dto.html,
    dokumenttypen: dto.dokumenttypen, sortOrder: dto.sortOrder,
});

const ersetzeOderAnhaengen = <T extends { id: number }>(liste: T[], neu: T): T[] =>
    liste.some(e => e.id === neu.id) ? liste.map(e => e.id === neu.id ? neu : e) : [...liste, neu];

/**
 * „In Stammdaten speichern“ im Dokumenteditor: welcher Dialog für welchen Block
 * offen ist und was nach dem Speichern im Editor nachgezogen wird. Der Text im
 * Dokument bleibt immer unverändert; nur Verknüpfungen (leistungId,
 * textbausteinId) und die Auswahllisten ändern sich.
 */
export function useStammdatenSpeichern({ blocks, isLocked, leistungen, setLeistungen, textbausteine, setTextbausteine, aendern }: Optionen) {
    const toast = useToast();
    const [offen, setOffen] = useState<Offen>(null);
    const leistungenNachId = useMemo(() => new Map(leistungen.map(l => [l.id, l])), [leistungen]);

    /** Knopf nur, wenn die Position aus einer (noch vorhandenen) Leistung stammt und davon abweicht. */
    const kannLeistungSpeichern = useCallback((b: DocBlock): boolean => {
        if (isLocked || b.leistungId == null) return false;
        return weichtVonLeistungAb(b, leistungenNachId.get(b.leistungId));
    }, [isLocked, leistungenNachId]);

    const block = offen && !isLocked ? findeBlockTief(blocks, offen.blockId) : undefined;
    const ursprung = offen?.art === 'leistung' && block?.leistungId != null ? leistungenNachId.get(block.leistungId) : undefined;
    const leistungOffen = offen?.art === 'leistung' && !!block && !!ursprung;
    const textOffen = offen?.art === 'textbaustein' && block?.type === 'TEXT';

    // Verschwindet der Block (Rückgängig, Löschen) oder die Leistung, den Dialog
    // vergessen – sonst öffnete er sich beim Wiederauftauchen ungefragt.
    if (offen !== null && !leistungOffen && !textOffen) setOffen(null);

    const schliessen = useCallback(() => setOffen(null), []);

    const verknuepfe = (id: string, felder: Partial<DocBlock>, bezeichnung: string) => {
        const abschnitt = zielBehaelterVon(blocks, id);
        aendern({
            bezeichnung,
            berechne: stand => ({ blocks: mitFeldern(stand.blocks, id, felder) }),
            buendelSchluessel: null,
            ziel: abschnitt && abschnitt !== 'root' ? { blockId: id, sectionId: abschnitt } : { blockId: id },
        });
    };

    const leistungGespeichert = (leistung: LeistungApiDto, art: LeistungGespeichert) => {
        const id = offen?.blockId;
        setOffen(null);
        setLeistungen(vorher => ersetzeOderAnhaengen(vorher, leistung));
        if (art.modus === 'aendern') {
            toast.success(`Leistung „${leistung.name}“ in den Stammdaten gespeichert.`);
            return;
        }
        if (id && !isLocked) verknuepfe(id, { leistungId: leistung.id, kategorieId: art.ordner.id }, 'Als neue Leistung gespeichert');
        toast.success(`Neue Leistung „${leistung.name}“ im Ordner „${art.ordner.pfad}“ gespeichert.`);
    };

    const textbausteinGespeichert = (dto: TextbausteinDto, modus: StammdatenModus) => {
        const id = offen?.blockId;
        setTextbausteine(vorher => ersetzeOderAnhaengen(vorher, alsEditorDto(dto)));
        // Standardtexte (Vor-/Nachtext) bleiben mit ihrer Vorlage verbunden: die
        // Bezugsdatum-Reparatur im Editor findet sie über die alte Id.
        const standardtext = id ? findeBlockTief(blocks, id)?.textbausteinRolle != null : false;
        if (modus === 'neu' && id && !isLocked && !standardtext) verknuepfe(id, { textbausteinId: dto.id }, 'Mit neuem Textbaustein verknüpft');
    };

    return {
        kannLeistungSpeichern,
        oeffneLeistung: useCallback((blockId: string) => setOffen({ art: 'leistung', blockId }), []),
        oeffneTextbaustein: useCallback((blockId: string) => setOffen({ art: 'textbaustein', blockId }), []),
        dialogOffen: leistungOffen || textOffen,
        leistungDialog: leistungOffen && block && ursprung
            ? { block, ursprung, onGespeichert: leistungGespeichert, onClose: schliessen }
            : null,
        textbausteinDialog: textOffen && block
            ? {
                html: block.content ?? '',
                original: block.textbausteinId != null ? textbausteine.find(t => t.id === block.textbausteinId) : undefined,
                onGespeichert: textbausteinGespeichert,
                onSchliessen: schliessen,
            }
            : null,
    };
}
