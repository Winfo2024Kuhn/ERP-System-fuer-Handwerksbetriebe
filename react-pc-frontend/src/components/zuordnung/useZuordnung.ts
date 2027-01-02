import { useEffect, useState } from 'react';
import { useToast } from '../ui/toast';
import { KEINE_VERBINDUNG, fehlerText } from '../../lib/apiFehler';
import { zielSchluessel, type ZielSchluessel } from './positionen';
import { usePositionsAufteilung } from './usePositionsAufteilung';
import { freierFarbIndex } from './zielFarben';
import { ladeZuordnung, mitZielenDerPositionen, speichereZuordnung, type Geschaeftsdaten } from './zuordnungApi';
import { aktualisiereAnteil, mitRest, neuesZiel, zielAnzeige, zuordnungsSumme, type ProjektAnteil, type VerteilModus, type ZuordnungsZiel } from './zuordnungAnteile';

export type ZuordnungsModus = VerteilModus | 'positionen';

interface Optionen {
    /** `null`, solange der Aufrufer kein Dokument hat. */
    id: number | null | undefined;
    istBeleg: boolean;
    /** Nach dem Speichern. */
    onGespeichert: () => void;
}

/** Laden, Aufteilen und Speichern im Zuordnungsdialog. Beträge laufen hier immer ohne Minus. */
export function useZuordnung({ id, istBeleg, onGespeichert }: Optionen) {
    const toast = useToast();
    const [daten, setDaten] = useState<Geschaeftsdaten | null>(null);
    const [laedt, setLaedt] = useState(id != null);
    const [speichert, setSpeichert] = useState(false);
    const [modus, setModus] = useState<ZuordnungsModus>('prozent');
    const [anteile, setAnteile] = useState<ProjektAnteil[]>([]);
    const nachPositionen = modus === 'positionen';
    const verteilModus: VerteilModus = modus === 'absolut' ? 'absolut' : 'prozent';
    // Aufteilung nach Positionen gibt es nur für Lieferanten-Dokumente, nicht für Kassenbelege.
    const aufteilung = usePositionsAufteilung(istBeleg ? null : id, nachPositionen);
    /** Neu ausgelesen: Offene Positionen bekommen nie von selbst ein Ziel, auch nicht das einzige. */
    const neuAufteilenHinweis = aufteilung.uebersicht?.neuAufteilenHinweis || null;

    /** Projekte, die Positionen beim Auslesen behalten haben, stehen danach auch als Ziel da. */
    const auslesen = async (vorbelegung?: ZielSchluessel) => {
        const gelesen = await aufteilung.auslesen(vorbelegung);
        if (gelesen) setAnteile(prev => mitZielenDerPositionen(prev, gelesen.positionen));
        return gelesen;
    };
    const positionen = { ...aufteilung, auslesen };

    // Anderes Dokument: Ladezustand sofort passend setzen, bevor der Effekt neu lädt.
    const ladeSchluessel = `${istBeleg ? 'beleg' : 'dokument'}:${id ?? ''}`;
    const [geladenFuer, setGeladenFuer] = useState(ladeSchluessel);
    if (geladenFuer !== ladeSchluessel) {
        setGeladenFuer(ladeSchluessel);
        setLaedt(id != null);
    }

    useEffect(() => {
        if (id == null) return;
        const uebersicht = istBeleg ? Promise.resolve(null) : positionen.laden().catch(err => {
            toast.error(err instanceof Error && err.message !== 'Failed to fetch' ? err.message : 'Positionen konnten nicht geladen werden.');
            return null;
        });
        ladeZuordnung({ id, istBeleg }, uebersicht)
            .then(geladen => {
                if (geladen.daten) setDaten(geladen.daten);
                if (geladen.modus) setModus(geladen.modus);
                setAnteile(geladen.anteile);
                geladen.fehler.forEach(text => toast.error(text));
            })
            .catch(() => toast.error(KEINE_VERBINDUNG))
            .finally(() => setLaedt(false));
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [id, istBeleg]);

    const netto = daten?.betragNetto || 0;

    /** Im Positionsmodus bekommt das erste Ziel alle offenen Positionen, außer nach dem erneuten Auslesen. */
    const zielHinzufuegen = (ziel: ZuordnungsZiel) => {
        const neu = neuesZiel(anteile, ziel, verteilModus, netto);
        if (!neu) {
            toast.info(`${zielAnzeige(ziel)} ist schon dabei.`);
            return;
        }
        if (nachPositionen && !neuAufteilenHinweis && anteile.length === 0) positionen.weiseOffeneZu(zielSchluessel(ziel));
        const farbIndex = freierFarbIndex(anteile.map(a => a.farbIndex));
        setAnteile(neu.map((a, i) => (i === neu.length - 1 ? { ...a, farbIndex } : a)));
    };

    const aendern = (index: number, feld: keyof ProjektAnteil, wert: number | string) =>
        setAnteile(prev => prev.map((a, i) => (i === index ? aktualisiereAnteil(a, feld, wert, verteilModus, netto) : a)));

    const entfernen = (index: number) => {
        const entfernt = anteile[index];
        if (entfernt) positionen.entferneZiel(zielSchluessel(entfernt));
        setAnteile(prev => prev.filter((_, i) => i !== index));
    };

    /** Bei genau einem Ziel bekommen im Positionsmodus alle offenen Positionen dieses Ziel, außer nach dem erneuten Auslesen. */
    const wechsleModus = (neu: ZuordnungsModus) => {
        if (neu === 'positionen' && !neuAufteilenHinweis && anteile.length === 1 && positionen.anzahlOffen === positionen.anzahlWare) {
            positionen.weiseOffeneZu(zielSchluessel(anteile[0]));
        }
        setModus(neu);
    };

    const speichern = async () => {
        if (anteile.length === 0) return;
        if (id == null) {
            toast.error('Zuordnungsziel fehlt');
            return;
        }
        setSpeichert(true);
        try {
            if (nachPositionen) {
                await positionen.speichern(anteile.map(a => ({
                    projektId: a.projektId,
                    kostenstelleId: a.kostenstelleId,
                    beschreibung: a.beschreibung,
                    streckungJahre: a.kostenstelleId != null ? Math.max(1, a.streckungJahre ?? 1) : undefined,
                })));
            } else {
                await speichereZuordnung({ id, istBeleg }, anteile, verteilModus, netto);
            }
            onGespeichert();
        } catch (err) {
            const ersatz = nachPositionen ? 'Die Aufteilung konnte nicht gespeichert werden.' : 'Die Zuordnung konnte nicht gespeichert werden.';
            toast.error(err instanceof Error && err.message === 'Failed to fetch' ? KEINE_VERBINDUNG : fehlerText(err, ersatz));
        } finally {
            setSpeichert(false);
        }
    };

    /** Warum Speichern noch nicht geht. */
    const gesperrtGrund = (() => {
        if (anteile.length === 0) return 'Erst ein Projekt oder eine Kostenstelle hinzufügen.';
        if (!nachPositionen) return null;
        if (positionen.positionen.length === 0) return 'Erst die Positionen auslesen.';
        const offen = positionen.anzahlOffen;
        if (offen > 0) return `Noch ${offen} ${offen === 1 ? 'Position' : 'Positionen'} nicht zugeordnet.`;
        if (positionen.vorschauFehler) return 'Die Aufteilung konnte nicht berechnet werden.';
        if (positionen.vorschau?.hinweis && !positionen.vorschauLaeuft) return positionen.vorschau.hinweis;
        if (!positionen.speicherbar) return 'Die Aufteilung wird berechnet …';
        return null;
    })();

    // Der letzte Eintrag steht mit dem Rest da, so wie er gespeichert wird
    const angezeigt = mitRest(anteile, netto);
    return {
        daten, laedt, speichert, modus, nachPositionen, wechsleModus, positionen, neuAufteilenHinweis,
        anteile: angezeigt, summe: zuordnungsSumme(angezeigt, netto),
        jahr: daten?.dokumentDatum ? new Date(daten.dokumentDatum).getFullYear() : new Date().getFullYear(),
        zielHinzufuegen, aendern, entfernen, speichern, gesperrtGrund,
    };
}

export type Zuordnung = ReturnType<typeof useZuordnung>;
