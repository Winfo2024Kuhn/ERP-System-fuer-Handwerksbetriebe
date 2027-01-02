import { useCallback, useEffect, useMemo, useState } from 'react';
import { leseFehlermeldung } from '../../../lib/apiFehler';
import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { nachPositionenAufteilbar, type PositionsUebersicht } from '../../../components/zuordnung/positionen';
import {
    aktualisiereAnteil,
    anteileAusZuordnungen,
    anteileFuerSpeichern,
    aufNettoAnpassen,
    mitRest,
    neuesZiel,
    ohneMinus,
    zielAnzeige,
    zuordnungsSumme,
    type GespeicherteZuordnung,
    type ProjektAnteil,
    type VerteilModus,
    type ZuordnungsZiel,
} from '../../../components/zuordnung/zuordnungAnteile';

const BASIS = '/api/bestellungen-uebersicht';

/** Eintrag mit dem getippten Wert (Prozent bzw. Euro), damit halbe Eingaben wie „12,“ stehen bleiben. */
export interface ZuordnungsEintrag extends ProjektAnteil {
    eingabe: string;
}

export interface DokumentZuordnung {
    status: 'laden' | 'fertig' | 'fehler';
    /** Betrag, der verteilt wird, bei einer Gutschrift ohne Minus. */
    netto: number;
    gutschrift: boolean;
    neuLaden: () => void;
    /**
     * Einträge zur Anzeige: Beträge zum aktuellen Netto, der letzte mit dem Rest. Bei offenem Hinweis
     * „Neu aufteilen“ die gespeicherten Beträge, bis der Nutzer die Zuordnung selbst ändert.
     */
    eintraege: ZuordnungsEintrag[];
    modus: VerteilModus;
    setModus: (modus: VerteilModus) => void;
    /** Gespeichert „nach Positionen“ – nur im großen Zuordnungsfenster änderbar. */
    nachPositionen: boolean;
    positionenMoeglich: boolean;
    /** Satz vom Server, solange die neu ausgelesene Rechnung neu aufzuteilen ist. */
    neuAufteilenHinweis: string | null;
    /** Die Einträge zeigen die gespeicherten Beträge, und die passen nicht zum Netto im Formular. */
    zeigtGebuchtes: boolean;
    hinzufuegen: (ziel: ZuordnungsZiel) => void;
    entfernen: (index: number) => void;
    aendereWert: (index: number, eingabe: string) => void;
    aendereNotiz: (index: number, text: string) => void;
    aendereStreckung: (index: number, jahre: number) => void;
    summe: { betrag: number; prozent: number; rest: number };
    /** Bei offenem Hinweis „Neu aufteilen“ zählt nur, was der Nutzer an der Zuordnung ändert, nicht ein neues Netto. */
    geaendert: boolean;
    /** Eine gespeicherte Zuordnung wurde ganz geleert – Speichern entfernt sie (mit Rückfrage). */
    wirdEntfernt: boolean;
    /** Namen der Ziele, die beim Öffnen zugeordnet waren (für die Rückfrage). */
    gespeicherteZiele: string[];
    /** Grund, warum nicht gespeichert werden kann, sonst `null`. */
    pruefe: () => string | null;
    /** Sendet die Zuordnung, wenn sie sich geändert hat; `true` = gesendet. Wirft bei Fehler. */
    speichern: () => Promise<boolean>;
}

interface Optionen {
    dokumentId: number;
    /** Netto aus dem Formular, bei einer Gutschrift mit oder ohne Minus. Prozentanteile rechnen live damit. */
    netto: number;
    /** Gutschrift: Der Server speichert mit Minus, hier stehen alle Beträge ohne. */
    gutschrift: boolean;
    aktiv: boolean;
    /** Ändert er sich (z. B. neue Zuordnung von außen), wird neu geladen. */
    neuLadenSchluessel: string;
}

const alsEingabe = (a: ProjektAnteil, modus: VerteilModus) =>
    formatDecimalInput(modus === 'prozent' ? (a.prozentanteil ?? 0) : a.betrag);

/** Zuordnung einer Lieferantenrechnung oder Gutschrift zu Projekten und Kostenstellen im Dialog „Dokument bearbeiten“. */
export function useDokumentZuordnung({ dokumentId, netto: nettoFormular, gutschrift, aktiv, neuLadenSchluessel }: Optionen): DokumentZuordnung {
    const netto = gutschrift ? Math.abs(nettoFormular) : nettoFormular;
    const [status, setStatus] = useState<'laden' | 'fertig' | 'fehler'>('laden');
    const [roh, setRoh] = useState<ZuordnungsEintrag[]>([]);
    const [modus, setModusRoh] = useState<VerteilModus>('prozent');
    const [ausgangsStand, setAusgangsStand] = useState('[]');
    /** Netto, mit dem `ausgangsStand` gerechnet ist. */
    const [ausgangsNetto, setAusgangsNetto] = useState(0);
    const [gespeicherteBetraege, setGespeicherteBetraege] = useState<number[]>([]);
    const [gespeicherteZiele, setGespeicherteZiele] = useState<string[]>([]);
    const [nachPositionen, setNachPositionen] = useState(false);
    const [positionenMoeglich, setPositionenMoeglich] = useState(false);
    const [neuAufteilenHinweis, setNeuAufteilenHinweis] = useState<string | null>(null);
    const [ladeZaehler, setLadeZaehler] = useState(0);

    const ladeFuer = `${aktiv}|${dokumentId}|${neuLadenSchluessel}|${ladeZaehler}`;
    const [geladenFuer, setGeladenFuer] = useState(ladeFuer);
    if (geladenFuer !== ladeFuer) {
        setGeladenFuer(ladeFuer);
        setStatus('laden');
    }

    useEffect(() => {
        if (!aktiv) return;
        const controller = new AbortController();
        const positionen = fetch(`${BASIS}/positionen/${dokumentId}`, { signal: controller.signal })
            .then(res => (res.ok ? res.json() as Promise<PositionsUebersicht> : null))
            .catch(() => null);
        Promise.all([fetch(`${BASIS}/zuordnungen/${dokumentId}`, { signal: controller.signal }), positionen])
            .then(async ([res, uebersicht]) => {
                if (!res.ok) throw new Error('laden');
                const antwort: GespeicherteZuordnung[] = await res.json();
                const gespeichert = gutschrift ? ohneMinus(antwort) : antwort;
                const geladen = anteileAusZuordnungen(gespeichert, netto);
                const neuerModus: VerteilModus = geladen.absolut ? 'absolut' : 'prozent';
                if (controller.signal.aborted) return;
                setModusRoh(neuerModus);
                setRoh(geladen.anteile.map(a => ({ ...a, eingabe: alsEingabe(a, neuerModus) })));
                setAusgangsStand(JSON.stringify(anteileFuerSpeichern(geladen.anteile, neuerModus, netto)));
                setAusgangsNetto(netto);
                setGespeicherteBetraege(gespeichert.map((z, i) => z.betrag ?? geladen.anteile[i].betrag));
                setGespeicherteZiele(geladen.anteile.map(zielAnzeige));
                setNachPositionen(uebersicht?.nachPositionenAufgeteilt === true);
                setPositionenMoeglich(nachPositionenAufteilbar(uebersicht));
                setNeuAufteilenHinweis(uebersicht?.neuAufteilenHinweis || null);
                setStatus('fertig');
            })
            .catch(() => {
                if (!controller.signal.aborted) setStatus('fehler');
            });
        return () => controller.abort();
        // Netto und Belegart nur beim Laden für Altdaten; danach rechnen die Einträge live.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [aktiv, dokumentId, neuLadenSchluessel, ladeZaehler]);

    const zuSenden = JSON.stringify(anteileFuerSpeichern(roh, modus, netto));
    // Bei offenem Hinweis mit dem Netto vom Laden vergleichen: Sonst schickte schon ein korrigiertes
    // Netto die alte Aufteilung mit neuem Rest ab, und der Hinweis wäre ungeprüft weg.
    const vergleich = neuAufteilenHinweis ? JSON.stringify(anteileFuerSpeichern(roh, modus, ausgangsNetto)) : zuSenden;
    const geaendert = status === 'fertig' && !nachPositionen && vergleich !== ausgangsStand;
    const zeigtGespeichertes = neuAufteilenHinweis != null && !geaendert;

    const eintraege = useMemo(() => {
        if (zeigtGespeichertes) return roh.map((a, i) => ({ ...a, betrag: gespeicherteBetraege[i] ?? a.betrag }));
        const angepasst = aufNettoAnpassen(roh, modus, netto);
        return mitRest(angepasst, netto).map((a, i) => ({ ...a, eingabe: roh[i]?.eingabe ?? '' }));
    }, [roh, modus, netto, zeigtGespeichertes, gespeicherteBetraege]);

    const summe = useMemo(() => zuordnungsSumme(eintraege, netto), [eintraege, netto]);
    const zeigtGebuchtes = zeigtGespeichertes && eintraege.length > 0 && Math.abs(summe.rest) >= 0.01;

    const setModus = useCallback((neu: VerteilModus) => {
        setModusRoh(neu);
        setRoh(prev => aufNettoAnpassen(prev, neu, netto).map(a => ({ ...a, eingabe: alsEingabe(a, neu) })));
    }, [netto]);

    const aendere = (index: number, aenderung: (a: ZuordnungsEintrag) => ZuordnungsEintrag) =>
        setRoh(prev => prev.map((a, i) => (i === index ? aenderung(a) : a)));

    const hinzufuegen = (ziel: ZuordnungsZiel) => setRoh(prev => {
        const neu = neuesZiel(prev, ziel, modus, netto);
        if (!neu) return prev;
        const letzter = neu[neu.length - 1];
        return [...prev, { ...letzter, eingabe: alsEingabe(letzter, modus) }];
    });

    const aendereWert = (index: number, eingabe: string) => aendere(index, a => {
        const ergebnis = validateDecimalInput(eingabe, { label: 'Anteil' });
        const wert = ergebnis.valid && ergebnis.value != null ? ergebnis.value : null;
        const feld = modus === 'prozent' ? 'prozentanteil' : 'betrag';
        return wert == null ? { ...a, eingabe } : { ...aktualisiereAnteil(a, feld, wert, modus, netto), eingabe };
    });

    const pruefe = () => {
        if (!geaendert) return null;
        const unfertig = roh.slice(0, -1).find(a => !validateDecimalInput(a.eingabe, { label: 'Anteil', required: true }).valid);
        if (roh.length > 1 && unfertig) return `Bitte den Anteil für „${zielAnzeige(unfertig)}“ als Zahl eintragen.`;
        if (modus === 'prozent' && summe.prozent > 100.001) return 'Die Anteile ergeben zusammen mehr als 100 %.';
        const letzter = eintraege[eintraege.length - 1];
        if (letzter && (letzter.betrag < 0 || (letzter.prozentanteil ?? 0) < 0)) {
            return modus === 'prozent' ? 'Die Anteile ergeben zusammen mehr als 100 %.' : 'Die Beträge ergeben zusammen mehr als das Netto.';
        }
        return null;
    };

    const speichern = async () => {
        if (!geaendert) return false;
        const res = roh.length === 0
            ? await fetch(`${BASIS}/zuordnung/${dokumentId}`, { method: 'DELETE' })
            : await fetch(`${BASIS}/zuordnen`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ geschaeftsdokumentId: dokumentId, projektAnteile: JSON.parse(zuSenden) }),
            });
        if (!res.ok) throw new Error(await leseFehlermeldung(res, 'Die Zuordnung konnte nicht gespeichert werden.'));
        setAusgangsStand(zuSenden);
        setAusgangsNetto(netto);
        setGespeicherteBetraege(eintraege.map(e => e.betrag));
        setGespeicherteZiele(roh.map(zielAnzeige));
        return true;
    };

    return {
        status,
        netto,
        gutschrift,
        neuLaden: () => setLadeZaehler(z => z + 1),
        eintraege,
        modus,
        setModus,
        nachPositionen,
        positionenMoeglich,
        neuAufteilenHinweis,
        zeigtGebuchtes,
        hinzufuegen,
        entfernen: index => setRoh(prev => prev.filter((_, i) => i !== index)),
        aendereWert,
        aendereNotiz: (index, text) => aendere(index, a => ({ ...a, beschreibung: text })),
        aendereStreckung: (index, jahre) => aendere(index, a => ({ ...a, streckungJahre: Math.max(1, Math.min(20, jahre)) })),
        summe,
        geaendert,
        wirdEntfernt: geaendert && roh.length === 0,
        gespeicherteZiele,
        pruefe,
        speichern,
    };
}
