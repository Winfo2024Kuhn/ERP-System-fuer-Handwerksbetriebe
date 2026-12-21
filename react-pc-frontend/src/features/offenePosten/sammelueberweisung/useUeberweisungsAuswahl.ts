import { useCallback, useMemo, useState } from 'react';
import { rundeAufCent } from '../../../lib/dezimalZahl';
import type { Eingangsrechnung } from '../eingangsrechnung';

type AuswahlAngaben = Pick<Eingangsrechnung, 'id' | 'betragBrutto' | 'ueberweisungSperrgrund' | 'vorschlagGezahltBrutto'>;

/** Nur `null` vom Server heißt „kann überwiesen werden“; fehlt das Feld (alter Server), bleibt die Zeile gesperrt. */
export function istUeberweisbar(item: Pick<Eingangsrechnung, 'ueberweisungSperrgrund'>): boolean {
    return item.ueberweisungSperrgrund === null;
}

/** Betrag, mit dem eine Rechnung in der Sammelleiste zählt: Vorschlag (ggf. mit Skonto), sonst brutto. */
export function auswahlBetrag(item: AuswahlAngaben): number {
    return item.vorschlagGezahltBrutto ?? item.betragBrutto ?? 0;
}

/** Kopf-Haken: nichts, ein Teil oder alle überweisbaren gewählt. */
export type KopfZustand = 'keine' | 'teil' | 'alle';

/**
 * Ankreuzen für die Sammelüberweisung. Gemerkt werden IDs; was nach dem Neuladen nicht mehr
 * überweisbar ist (bezahlt, nicht mehr in der Liste), fällt beim Ableiten heraus.
 */
export function useUeberweisungsAuswahl<T extends AuswahlAngaben>(items: readonly T[]) {
    const [gemerkt, setGemerkt] = useState<ReadonlySet<number>>(() => new Set());

    const moeglich = useMemo(() => items.filter(istUeberweisbar), [items]);
    const gewaehlt = useMemo(() => moeglich.filter(item => gemerkt.has(item.id)), [moeglich, gemerkt]);
    const gewaehltIds = useMemo(() => new Set(gewaehlt.map(item => item.id)), [gewaehlt]);

    const umschalten = useCallback((id: number) => {
        if (!moeglich.some(item => item.id === id)) return;
        setGemerkt(vorher => {
            const neu = new Set(vorher);
            if (neu.has(id)) neu.delete(id); else neu.add(id);
            return neu;
        });
    }, [moeglich]);

    const kopf: KopfZustand = gewaehlt.length === 0 ? 'keine' : gewaehlt.length === moeglich.length ? 'alle' : 'teil';

    const alleUmschalten = useCallback(() => {
        setGemerkt(kopf === 'alle' ? new Set() : new Set(moeglich.map(item => item.id)));
    }, [kopf, moeglich]);

    const aufheben = useCallback(() => setGemerkt(new Set()), []);
    const istGewaehlt = useCallback((id: number) => gewaehltIds.has(id), [gewaehltIds]);

    return {
        /** Gewählte Rechnungen in Listen-Reihenfolge. */
        gewaehlt,
        ids: gewaehlt.map(item => item.id),
        anzahl: gewaehlt.length,
        summe: rundeAufCent(gewaehlt.reduce((summe, item) => summe + auswahlBetrag(item), 0)),
        ueberweisbar: moeglich.length,
        kopf,
        istGewaehlt,
        umschalten,
        alleUmschalten,
        aufheben,
    };
}

export type UeberweisungsAuswahl = ReturnType<typeof useUeberweisungsAuswahl>;
