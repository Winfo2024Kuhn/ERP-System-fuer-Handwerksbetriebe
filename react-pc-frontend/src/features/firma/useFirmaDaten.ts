import { useCallback, useState } from 'react';
import { useConfirm, type ConfirmOptions } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { firmenEntwurf, pruefeFirmenEntwurf } from './firmaEntwurf';
import type { FirmaAendern, FirmenEntwurf, Firmeninformation, GewerkOption } from './firmaTypen';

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
    const [firma, setFirma] = useState<FirmenEntwurf | null>(null);
    /** Zuletzt gespeicherter Schalterstand; weicht der Entwurf ab, fragt das Speichern nach. */
    const [kleinunternehmerGespeichert, setKleinunternehmerGespeichert] = useState(false);
    const [gewerke, setGewerke] = useState<GewerkOption[]>([]);
    const [speichert, setSpeichert] = useState(false);

    const setzeGespeichert = useCallback((daten: Firmeninformation) => {
        setFirma(firmenEntwurf(daten));
        setKleinunternehmerGespeichert(daten.kleinunternehmer === true);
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
        (teil) => setFirma(prev => (prev ? { ...prev, ...teil } : prev)),
        [],
    );

    /** Prüft und speichert; `true`, wenn der Server gespeichert hat. */
    const speichern = async (): Promise<boolean> => {
        if (!firma) return false;
        const pruefung = pruefeFirmenEntwurf(firma);
        if (!pruefung.ok) { toast.error(pruefung.meldung); return false; }
        const kleinunternehmer = firma.kleinunternehmer === true;
        if (kleinunternehmer !== kleinunternehmerGespeichert && !(await confirm(rueckfrageKleinunternehmer(kleinunternehmer)))) return false;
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

    return { firma, gewerke, speichert, ladeFirma, ladeGewerke, aendern, speichern };
}
