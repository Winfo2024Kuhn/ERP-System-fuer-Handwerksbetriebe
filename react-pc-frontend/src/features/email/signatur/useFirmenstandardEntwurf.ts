import { useCallback, useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { ladeFirmenstandard, SignaturFehler, speichereFirmenstandard, type Firmenstandard } from './signaturApi';
import { gleicheDaten, type SignaturDaten } from './signaturDaten';

type Entwurf = Pick<Firmenstandard, 'daten' | 'handyAusMitarbeiter' | 'festnetzAusMitarbeiter'>;

const entwurfAus = ({ daten, handyAusMitarbeiter, festnetzAusMitarbeiter }: Firmenstandard): Entwurf => ({ daten, handyAusMitarbeiter, festnetzAusMitarbeiter });

const neuErstellt = (anzahl: number) => (anzahl === 1 ? '1 Signatur neu erstellt.' : `${anzahl} Signaturen neu erstellt.`);

/** Entwurf des Firmenstandards samt Speichern. Hat ihn inzwischen jemand anderes geändert, bleibt der Entwurf stehen. */
export function useFirmenstandardEntwurf(standard: Firmenstandard, onNeuerStand: (standard: Firmenstandard) => void) {
    const toast = useToast();
    const confirm = useConfirm();
    const [entwurf, setEntwurf] = useState(() => entwurfAus(standard));
    /** Zählt hoch, wenn „Neu laden“ den Entwurf ganz ersetzt. */
    const [fassung, setFassung] = useState(0);
    const [speichert, setSpeichert] = useState(false);
    /** Meldung des Servers, wenn der Stand veraltet war (409). */
    const [konflikt, setKonflikt] = useState<string | null>(null);

    const aendere = useCallback((teil: Partial<Entwurf>) => setEntwurf((e) => ({ ...e, ...teil })), []);
    const aendereDaten = useCallback((teil: Partial<SignaturDaten>) => setEntwurf((e) => ({ ...e, daten: { ...e.daten, ...teil } })), []);

    const sende = async (version: number | null) => {
        setSpeichert(true);
        try {
            const { standard: neu, aktualisiert } = await speichereFirmenstandard({ ...entwurf, version });
            onNeuerStand(neu);
            setEntwurf(entwurfAus(neu));
            setKonflikt(null);
            toast.success(`Firmenstandard gespeichert. ${neuErstellt(aktualisiert)}`);
        } catch (err) {
            if (err instanceof SignaturFehler && err.status === 409) setKonflikt(err.message);
            else toast.error(fehlerText(err, 'Firmenstandard konnte nicht gespeichert werden.'));
        } finally {
            setSpeichert(false);
        }
    };

    const speichern = async () => {
        if (!standard.vorhanden && !await confirm({
            title: 'Firmenstandard für alle einführen?',
            message: 'Alle aktiven Benutzer bekommen sofort eine Signatur nach diesem Firmenstandard. Selbst gestaltete Signaturen werden nicht mehr verwendet.',
            confirmLabel: 'Speichern', cancelLabel: 'Abbrechen', variant: 'warning',
        })) return;
        await sende(standard.version);
    };

    const holeStand = async (danach: (neu: Firmenstandard) => Promise<void> | void) => {
        setSpeichert(true);
        try {
            await danach(await ladeFirmenstandard());
        } catch (err) {
            toast.error(fehlerText(err, 'Firmenstandard konnte nicht geladen werden.'));
        } finally {
            setSpeichert(false);
        }
    };

    return {
        entwurf, fassung, aendere, aendereDaten, speichert, konflikt, speichern,
        geaendert: entwurf.handyAusMitarbeiter !== standard.handyAusMitarbeiter
            || entwurf.festnetzAusMitarbeiter !== standard.festnetzAusMitarbeiter
            || !gleicheDaten(entwurf.daten, standard.daten),
        /** Eigene Eingaben auf den neuesten Stand setzen. */
        trotzdemSpeichern: () => holeStand((neu) => sende(neu.version)),
        /** Eingaben verwerfen und den neuesten Stand zeigen. */
        neuLaden: () => holeStand((neu) => {
            onNeuerStand(neu);
            setEntwurf(entwurfAus(neu));
            setFassung((n) => n + 1);
            setKonflikt(null);
        }),
    };
}
