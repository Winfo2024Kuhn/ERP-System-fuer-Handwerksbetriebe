import { useCallback, useMemo, useState } from 'react';
import { useConfirm, type ConfirmOptions } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { firmenEntwurf, istGeaendert, pruefeFirmenEntwurf } from './firmaEntwurf';
import type { FirmaAendern, FirmenEntwurf, FirmenPruefFeld, Firmeninformation, GewerkOption } from './firmaTypen';

/** Wo trotz neuer Einstellung zuerst die alte Umsatzsteuer gilt. */
const ausnahmen = (bisher: 'mit' | 'ohne') => `Gibt es im Auftrag schon eine Rechnung ${bisher} Umsatzsteuer, entsteht auch die nächste so, `
    + 'ebenso eine neue Rechnung aus Storno und die Auftragsbestätigung, wenn ein Kunde ein altes Angebot online annimmt.';

/** Rückfrage vor dem Speichern, wenn der Schalter „Kleinunternehmer“ umgelegt wurde. */
const rueckfrageKleinunternehmer = (an: boolean): ConfirmOptions => ({
    title: an ? 'Als Kleinunternehmer ohne Umsatzsteuer rechnen?' : 'Wieder mit Umsatzsteuer rechnen?',
    message: `Neue Angebote, Auftragsbestätigungen und Rechnungen entstehen ${an ? 'ohne' : 'wieder mit'} Umsatzsteuer. Bestehende Dokumente bleiben, wie sie sind. Ausnahmen: ${ausnahmen(an ? 'mit' : 'ohne')}`,
    confirmLabel: 'Speichern',
    cancelLabel: 'Abbrechen',
    variant: 'warning',
    standardFokus: 'abbrechen',
});

/** Firmendaten und Gewerke laden, im Formular ändern, prüfen und speichern. */
export function useFirmaDaten() {
    const toast = useToast();
    const confirm = useConfirm();
    const showError = toast.error;
    /**
     * Entwurf und zuletzt gespeicherter Stand (für „Ungespeichert“, „Verwerfen“ und die Rückfrage zum Kleinunternehmer).
     * Zusammen gehalten, damit „Verwerfen“ immer den neuesten gespeicherten Stand nimmt.
     */
    const [{ firma, gespeichert }, setStand] = useState<{ firma: FirmenEntwurf | null; gespeichert: FirmenEntwurf | null }>({ firma: null, gespeichert: null });
    const [gewerke, setGewerke] = useState<GewerkOption[]>([]);
    const [speichert, setSpeichert] = useState(false);

    const setzeGespeichert = useCallback((daten: Firmeninformation) => {
        const stand = firmenEntwurf(daten);
        setStand({ firma: stand, gespeichert: stand });
    }, []);

    // Die Ladefunktionen sind Promise-Ketten: Zustand wird erst gesetzt, wenn die Antwort da ist.
    const ladeFirma = useCallback(() => fetch('/api/firma')
        .then(async (res) => {
            if (!res.ok) throw new Error('Firmendaten konnten nicht geladen werden.');
            setzeGespeichert(await res.json());
        })
        .catch((e) => {
            console.error('Fehler beim Laden der Firmendaten', e);
            showError('Firmendaten konnten nicht geladen werden.');
        }), [setzeGespeichert, showError]);

    const ladeGewerke = useCallback(() => fetch('/api/lohn-stammdaten/gewerke?nurAktive=true')
        .then(async (res) => {
            if (!res.ok) throw new Error('Gewerke konnten nicht geladen werden.');
            setGewerke(await res.json());
        })
        .catch((e) => {
            console.error('Fehler beim Laden der Gewerke', e);
            showError('Gewerke konnten nicht geladen werden.');
        }), [showError]);

    const aendern: FirmaAendern = useCallback(
        (teil) => setStand(prev => (prev.firma ? { ...prev, firma: { ...prev.firma, ...teil } } : prev)),
        [],
    );

    /** Hochladen und Löschen des Logos wirken sofort auf dem Server, also auch auf den gespeicherten Stand. */
    const logoGeaendert = useCallback((logoDateiname: string) => {
        const uebernehmen = (prev: FirmenEntwurf | null) => (prev ? { ...prev, logoDateiname } : prev);
        setStand(prev => ({ firma: uebernehmen(prev.firma), gespeichert: uebernehmen(prev.gespeichert) }));
    }, []);

    const verwerfen = useCallback(() => setStand(prev => ({ ...prev, firma: prev.gespeichert })), []);
    const ungespeichert = useMemo(() => !!firma && !!gespeichert && istGeaendert(firma, gespeichert), [firma, gespeichert]);

    /**
     * Prüft und speichert; `true`, wenn der Server gespeichert hat.
     * Hält die Prüfung an, bekommt `beiPruefFehler` das Feld (die Seite öffnet dann dessen Thema).
     */
    const speichern = async (beiPruefFehler?: (feld: FirmenPruefFeld) => void): Promise<boolean> => {
        if (!firma) return false;
        const pruefung = pruefeFirmenEntwurf(firma);
        if (!pruefung.ok) {
            toast.error(pruefung.meldung);
            beiPruefFehler?.(pruefung.feld);
            return false;
        }
        const kleinunternehmer = firma.kleinunternehmer === true;
        if (kleinunternehmer !== (gespeichert?.kleinunternehmer === true) && !(await confirm(rueckfrageKleinunternehmer(kleinunternehmer)))) return false;
        setSpeichert(true);
        try {
            const res = await fetch('/api/firma', {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(pruefung.payload)
            });
            if (res.ok) {
                setzeGespeichert(await res.json());
                toast.success('Firmendaten gespeichert.');
                return true;
            }
            toast.error('Firmendaten konnten nicht gespeichert werden.');
            return false;
        } catch (e) {
            console.error('Fehler beim Speichern', e);
            toast.error('Firmendaten konnten nicht gespeichert werden.');
            return false;
        } finally {
            setSpeichert(false);
        }
    };

    return { firma, gespeichert, ungespeichert, gewerke, speichert, ladeFirma, ladeGewerke, aendern, logoGeaendert, verwerfen, speichern };
}
