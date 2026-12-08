import { useCallback, useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { fehlerText } from '../../lib/apiFehler';
import { erstelleAnmeldeCode, ladeAnmeldeCode, qrBildAdresse, type AnmeldeCodeStand } from './anmeldeCode';
import type { Mitarbeiter } from './mitarbeiterTypen';

/** Rufname für Texte im Dialog („Max meldet sich …“). */
export const rufname = (m: Mitarbeiter | null) => m?.vorname?.trim() || 'Der Mitarbeiter';

/**
 * Anmelde-Code (QR-Code) für die Handy-App. Der Code kommt nicht mit der Mitarbeiterliste,
 * sondern wird erst beim Öffnen des Dialogs geladen. Ein neu erstellter Code (POST) hat
 * Vorrang vor einer späten Ladeantwort und gilt nur, solange der Dialog offen ist; beim
 * nächsten Öffnen sagt der Server, ob er noch anzeigbar ist.
 *
 * `onHatCode` setzt `hatAnmeldeCode` am Mitarbeiter, damit der Kopf-Knopf stimmt.
 */
export function useAnmeldeCode(mitarbeiter: Mitarbeiter | null, onHatCode: (mitarbeiterId: number) => void) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [offen, setOffen] = useState(false);
    const [frisch, setFrisch] = useState<{ fuer: number; stand: AnmeldeCodeStand } | null>(null);
    const [erstellt, setErstellt] = useState(false);
    const [kopiert, setKopiert] = useState(false);
    // Zählt neu erstellte Codes, damit das QR-Bild neu lädt (siehe `qrBildAdresse`).
    const [bildFassung, setBildFassung] = useState(0);

    const id = mitarbeiter?.id ?? null;
    const geladen = useGeladeneDaten<AnmeldeCodeStand>(
        offen && id !== null ? String(id) : null,
        signal => ladeAnmeldeCode(id as number, signal),
        toast.error,
        'Code konnte nicht geladen werden.',
    );

    const frischerStand = frisch && frisch.fuer === id ? frisch.stand : null;
    const stand = frischerStand ?? (geladen.laedt || geladen.veraltet ? null : geladen.daten);

    const oeffnen = useCallback((wert: boolean) => {
        setOffen(wert);
        setKopiert(false);
        if (!wert) setFrisch(null);
    }, []);

    const erstellen = async (meldung?: string) => {
        if (!mitarbeiter) return;
        setErstellt(true);
        try {
            const neu = await erstelleAnmeldeCode(mitarbeiter.id);
            setFrisch({ fuer: mitarbeiter.id, stand: neu });
            setBildFassung(f => f + 1);
            setKopiert(false);
            setOffen(true);
            onHatCode(mitarbeiter.id);
            if (meldung) toast.success(meldung);
        } catch (err) {
            toast.error(fehlerText(err, 'Neuer Code konnte nicht erstellt werden.'));
        } finally {
            setErstellt(false);
        }
    };

    // Ersetzt einen bestehenden Code: Jedes Handy mit dem alten Code ist danach abgemeldet.
    const ersetzen = async () => {
        if (!mitarbeiter) return;
        if (!await confirmDialog({
            title: 'Neuen Code erstellen?',
            message: `Der bisherige Code gilt danach sofort nicht mehr. Jedes Handy, das damit angemeldet ist, wird abgemeldet. ${rufname(mitarbeiter)} meldet sich mit dem neuen QR-Code wieder an.`,
            variant: 'danger',
            confirmLabel: 'Neuen Code erstellen',
            standardFokus: 'abbrechen',
        })) return;
        await erstellen('Neuer Code erstellt. Der alte gilt nicht mehr.');
    };

    // Rückfall, wenn die Handy-Kamera den QR-Code nicht lesen kann: Code abtippen oder weiterschicken.
    const kopieren = async (code: string) => {
        try {
            await navigator.clipboard.writeText(code);
            setKopiert(true);
            setTimeout(() => setKopiert(false), 2000);
        } catch {
            toast.error('Code konnte nicht kopiert werden. Bitte von Hand markieren und kopieren.');
        }
    };

    const herunterladen = () => {
        if (!mitarbeiter) return;
        window.open(qrBildAdresse(mitarbeiter.id, 600, bildFassung), '_blank');
    };

    return {
        offen,
        setOffen: oeffnen,
        stand,
        laedt: !frischerStand && geladen.laedt,
        fehler: frischerStand ? null : geladen.fehler,
        neuLaden: geladen.neuLaden,
        erstellt,
        kopiert,
        bildFassung,
        erstellen: () => erstellen(),
        ersetzen,
        kopieren,
        herunterladen,
    };
}

export type AnmeldeCode = ReturnType<typeof useAnmeldeCode>;
