import { useCallback, useEffect, useState } from 'react';
import type { ProduktkategorieDto } from '../../../types';
import { useToast } from '../../ui/toast';
import type { KategorieNode } from '../Modals';

export const ORDNER_LADEFEHLER = 'Ordner konnten nicht geladen werden. Bitte Fenster schließen und neu öffnen.';

/** Schutz gegen kaputte parentId-Ketten (Zyklus, Altdaten). */
const MAX_PFAD_TIEFE = 10;

/**
 * Ordner, wie ihn die Auswahl kennt. `ausBaum`: stammt aus dem Ordnerbaum
 * (haupt/unterkategorien) – nur dann ist `isLeaf` verlaesslich. Ordner aus der
 * Pfad-Ermittlung liefern nur Name und Elternteil.
 */
interface BekannterOrdner extends KategorieNode {
    ausBaum: boolean;
}

function zuKnoten(dto: ProduktkategorieDto, parentId: number | null): KategorieNode {
    return {
        id: Number(dto.id),
        bezeichnung: dto.bezeichnung || dto.pfad || 'Kategorie',
        isLeaf: dto.leaf ?? true,
        parentId,
    };
}

/**
 * Ermittelt den Ordner der Ursprungs-Leistung samt aller Vorfahren
 * (unterster Ordner zuerst). Bricht still ab bei Fehler, fehlendem Elternteil
 * oder zu tiefer Kette – dann wird eben weniger aufgeklappt.
 */
async function ladeOrdnerKette(startId: number): Promise<KategorieNode[]> {
    const kette: KategorieNode[] = [];
    const gesehen = new Set<number>();
    let id: number | null = startId;
    while (id != null && kette.length < MAX_PFAD_TIEFE && !gesehen.has(id)) {
        gesehen.add(id);
        try {
            // light=true: ohne die teure Projektzaehlung. `leaf` ist dort nicht
            // verlaesslich – das kommt weiter aus dem Baum (siehe BekannterOrdner).
            const res = await fetch(`/api/produktkategorien/${encodeURIComponent(String(id))}?light=true`);
            if (!res.ok) break;
            const dto = await res.json() as ProduktkategorieDto;
            const parentId = dto.parentId == null ? null : Number(dto.parentId);
            kette.push(zuKnoten(dto, parentId));
            id = parentId;
        } catch {
            break;
        }
    }
    return kette;
}

/**
 * Ordnerwahl fuer „Als neue Leistung speichern“: laedt die Wurzeln, klappt den
 * Ordner der Ursprungs-Leistung auf und waehlt ihn vor, wenn er ein Ordner der
 * untersten Ebene ist. `aktiv = false` laedt nichts (Modus „ändern“).
 */
export function useLeistungOrdnerWahl(startOrdnerId: number | null, aktiv: boolean) {
    const [wurzeln, setWurzeln] = useState<KategorieNode[]>([]);
    const [ladeWurzeln, setLadeWurzeln] = useState(true);
    const [ladeFehler, setLadeFehler] = useState(false);
    const toast = useToast();
    const [bekannte, setBekannte] = useState<ReadonlyMap<number, BekannterOrdner>>(() => new Map());
    const [aufgeklappteIds, setAufgeklappteIds] = useState<ReadonlySet<number>>(() => new Set());
    const [vorgemerkteId, setVorgemerkteId] = useState<number | null>(null);

    const merke = useCallback((knoten: KategorieNode[], ausBaum: boolean) => {
        if (knoten.length === 0) return;
        setBekannte(vorher => {
            const neu = new Map(vorher);
            for (const k of knoten) {
                const alt = neu.get(k.id);
                if (!alt) {
                    neu.set(k.id, { ...k, ausBaum });
                } else if (ausBaum || !alt.ausBaum) {
                    // Baum-Wissen gewinnt; ein bekannter Elternteil bleibt erhalten.
                    neu.set(k.id, { ...alt, ...k, parentId: k.parentId ?? alt.parentId, ausBaum: ausBaum || alt.ausBaum });
                } else {
                    // Pfad-Info nach Baum-Info: nur Elternteil ergaenzen, leaf nicht anfassen.
                    neu.set(k.id, { ...alt, parentId: alt.parentId ?? k.parentId });
                }
            }
            return neu;
        });
    }, []);
    const merkeKnoten = useCallback((knoten: KategorieNode[]) => merke(knoten, true), [merke]);

    // Wurzel-Ordner laden
    useEffect(() => {
        if (!aktiv) return;
        let abgebrochen = false;
        fetch('/api/produktkategorien/haupt?light=true')
            .then(r => {
                if (!r.ok) throw new Error(`Ordner: HTTP ${r.status}`);
                return r.json();
            })
            .then((daten: ProduktkategorieDto[]) => {
                if (abgebrochen) return;
                const knoten = (Array.isArray(daten) ? daten : []).map(d => zuKnoten(d, null));
                setLadeFehler(false);
                setWurzeln(knoten);
                merkeKnoten(knoten);
            })
            .catch(() => {
                if (abgebrochen) return;
                setLadeFehler(true);
                toast.error(ORDNER_LADEFEHLER);
            })
            .finally(() => { if (!abgebrochen) setLadeWurzeln(false); });
        return () => { abgebrochen = true; };
    }, [aktiv, merkeKnoten, toast]);

    // Ordner der Ursprungs-Leistung: Pfad aufklappen, Blatt vorauswaehlen
    useEffect(() => {
        if (!aktiv || startOrdnerId == null) return;
        let abgebrochen = false;
        void ladeOrdnerKette(startOrdnerId).then(kette => {
            if (abgebrochen || kette.length === 0) return;
            merke(kette, false);
            // Alle aufklappen – ein Ordner der untersten Ebene klappt ohnehin nicht auf.
            setAufgeklappteIds(new Set(kette.map(k => k.id)));
            // Hat der Bediener schon selbst gewaehlt, bleibt seine Wahl. Ob der
            // Ordner ueberhaupt waehlbar ist, entscheidet der Baum (siehe gewaehlteId unten).
            setVorgemerkteId(vorher => vorher ?? kette[0].id);
        });
        return () => { abgebrochen = true; };
    }, [aktiv, startOrdnerId, merke]);

    const pfadVon = useCallback((id: number): string => {
        const teile: string[] = [];
        let aktuell: KategorieNode | undefined = bekannte.get(id);
        for (let i = 0; aktuell && i <= MAX_PFAD_TIEFE; i++) {
            teile.unshift(aktuell.bezeichnung);
            aktuell = aktuell.parentId == null ? undefined : bekannte.get(aktuell.parentId);
        }
        return teile.join(' › ');
    }, [bekannte]);

    // Altdaten: Liegt die Ursprungs-Leistung in einem Ordner mit Unterordnern,
    // wird er nur aufgeklappt, aber nicht als Ziel vorausgewaehlt.
    const vorgemerkt = vorgemerkteId == null ? undefined : bekannte.get(vorgemerkteId);
    const gewaehlteId = vorgemerkt?.ausBaum && !vorgemerkt.isLeaf ? null : vorgemerkteId;
    const gewaehlterKnoten = gewaehlteId == null ? undefined : bekannte.get(gewaehlteId);
    const ordnerOk = gewaehlterKnoten != null && gewaehlterKnoten.ausBaum && gewaehlterKnoten.isLeaf;

    return {
        wurzeln,
        ladeWurzeln,
        ladeFehler,
        aufgeklappteIds,
        gewaehlteId,
        ordnerOk,
        pfadVon,
        waehle: setVorgemerkteId,
        merkeKnoten,
    };
}
