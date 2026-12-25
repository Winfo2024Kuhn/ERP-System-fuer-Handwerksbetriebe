import { useCallback, useMemo, useRef, useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { SeitenFehler } from '../../../lib/holeSeite';
import { loescheFesteKosten, speichereFesteKosten } from './festeKostenApi';
import { entwurfAusDto, istGeaendert, neuerEntwurf, pruefeEntwurf, vorschlagAlsEingabe, type Schnellknopf } from './festeKostenRegeln';
import type { FesteKostenDto, FesteKostenEntwurf, FesteKostenVorschlag } from './festeKostenTypen';

/** Eine Zeile im Dialog mit ihrem Zustand. */
export interface FesteKostenZeile {
    entwurf: FesteKostenEntwurf;
    /** Neue Zeile oder geänderte gespeicherte Zeile. */
    geaendert: boolean;
    speichert: boolean;
}

interface Optionen {
    gespeichert: FesteKostenDto[];
    /** Liste, Summe und Vorschläge neu laden. */
    neuLaden: () => void;
    /** Die Erfolgsanalyse muss ihre Zahlen neu holen. */
    onGeaendert: () => void;
}

/**
 * Bearbeiten im Dialog: neue Zeilen (Schnellknöpfe), Änderungen an gespeicherten Zeilen,
 * Speichern je Zeile, Löschen mit Rückfrage und „Übernehmen“ eines Vorschlags.
 */
export function useFesteKostenZeilen({ gespeichert, neuLaden, onGeaendert }: Optionen) {
    const toast = useToast();
    const confirm = useConfirm();
    const [neue, setNeue] = useState<FesteKostenEntwurf[]>([]);
    const [bearbeitet, setBearbeitet] = useState<Record<string, FesteKostenEntwurf>>({});
    const [speichert, setSpeichert] = useState<ReadonlySet<string>>(new Set());
    const naechsteNummer = useRef(1);

    const zeilen: FesteKostenZeile[] = useMemo(() => [
        ...gespeichert.map((dto) => {
            const entwurf = bearbeitet[`id:${dto.id}`] ?? entwurfAusDto(dto);
            return { entwurf, geaendert: istGeaendert(entwurf, dto), speichert: speichert.has(entwurf.schluessel) };
        }),
        ...neue.map((entwurf) => ({ entwurf, geaendert: true, speichert: speichert.has(entwurf.schluessel) })),
    ], [gespeichert, bearbeitet, neue, speichert]);

    const markiere = (schluessel: string, an: boolean) => setSpeichert((s) => {
        const neu = new Set(s);
        if (an) neu.add(schluessel); else neu.delete(schluessel);
        return neu;
    });
    const vergiss = (schluessel: string) => {
        setNeue((n) => n.filter((e) => e.schluessel !== schluessel));
        setBearbeitet((b) => {
            const rest = { ...b };
            delete rest[schluessel];
            return rest;
        });
    };
    const nachAenderung = () => {
        neuLaden();
        onGeaendert();
    };

    const neueZeile = useCallback((vorlage: Schnellknopf) => {
        setNeue((n) => [...n, neuerEntwurf(vorlage, naechsteNummer.current++)]);
    }, []);

    const aendere = (entwurf: FesteKostenEntwurf) => {
        if (entwurf.id === null) setNeue((n) => n.map((e) => (e.schluessel === entwurf.schluessel ? entwurf : e)));
        else setBearbeitet((b) => ({ ...b, [entwurf.schluessel]: entwurf }));
    };

    const speichere = async (entwurf: FesteKostenEntwurf) => {
        const ergebnis = pruefeEntwurf(entwurf);
        if ('fehler' in ergebnis) {
            toast.error(ergebnis.fehler);
            return;
        }
        markiere(entwurf.schluessel, true);
        try {
            await speichereFesteKosten(ergebnis.eingabe, entwurf.id);
            vergiss(entwurf.schluessel);
            toast.success(`„${ergebnis.eingabe.bezeichnung}“ gespeichert.`);
            nachAenderung();
        } catch (err) {
            toast.error(fehlerText(err, `„${ergebnis.eingabe.bezeichnung}“ konnte nicht gespeichert werden.`));
            // Versionskonflikt: den Stand des Servers zeigen, sonst bliebe die Zeile unspeicherbar.
            if (err instanceof SeitenFehler && err.status === 409) {
                vergiss(entwurf.schluessel);
                neuLaden();
            }
        } finally {
            markiere(entwurf.schluessel, false);
        }
    };

    const loesche = async (entwurf: FesteKostenEntwurf) => {
        if (entwurf.id === null) {
            vergiss(entwurf.schluessel);
            return;
        }
        const name = entwurf.bezeichnung.trim() || 'Diese Kosten';
        const ok = await confirm({
            title: 'Feste Kosten löschen?',
            message: `„${name}“ wird gelöscht und zählt nicht mehr zu den Ausgaben. Das lässt sich nicht rückgängig machen.`,
            confirmLabel: 'Löschen',
            variant: 'danger',
            standardFokus: 'abbrechen',
        });
        if (!ok) return;
        markiere(entwurf.schluessel, true);
        try {
            await loescheFesteKosten(entwurf.id, name);
            vergiss(entwurf.schluessel);
            toast.success(`„${name}“ gelöscht.`);
            nachAenderung();
        } catch (err) {
            toast.error(fehlerText(err, `„${name}“ konnte nicht gelöscht werden.`));
        } finally {
            markiere(entwurf.schluessel, false);
        }
    };

    const uebernimm = async (vorschlag: FesteKostenVorschlag, jahr: number) => {
        const schluessel = `vorschlag:${vorschlag.kontonummer}`;
        markiere(schluessel, true);
        try {
            await speichereFesteKosten(vorschlagAlsEingabe(vorschlag, jahr), null);
            toast.success(`„${vorschlag.bezeichnung}“ gespeichert.`);
            nachAenderung();
        } catch (err) {
            toast.error(fehlerText(err, `„${vorschlag.bezeichnung}“ konnte nicht gespeichert werden.`));
        } finally {
            markiere(schluessel, false);
        }
    };

    return {
        zeilen,
        hatUngespeicherte: zeilen.some((z) => z.geaendert),
        uebernimmtGerade: (kontonummer: string) => speichert.has(`vorschlag:${kontonummer}`),
        neueZeile, aendere, speichere, loesche, uebernimm,
        /** Ungespeicherte Eingaben verwerfen (Dialog geschlossen). */
        verwerfen: () => {
            setNeue([]);
            setBearbeitet({});
        },
    };
}
