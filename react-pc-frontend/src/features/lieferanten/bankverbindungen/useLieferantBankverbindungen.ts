import { useCallback, useEffect, useRef, useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { apiJson, fehlerText } from '../../../lib/apiFehler';
import { formatIban, normalisiereIban } from '../../../lib/iban';
import { BESTAETIGUNG_FAELLT_WEG, sortiereBankverbindungen, zuAnfrage, type BankverbindungEntwurf, type LieferantBankverbindung } from './bankverbindung';

const LADEN_FEHLER = 'Bankverbindungen konnten nicht geladen werden.';
const JSON_HEADER = { 'Content-Type': 'application/json' };

interface Antwort {
    eintraege: LieferantBankverbindung[];
    darfBestaetigen: boolean;
}

/**
 * Bankverbindungen eines Lieferanten: lädt beim Einbinden (Reiter offen), legt an, ändert,
 * bestätigt (nach Rückfrage) und schaltet aktiv/inaktiv. Gelöscht wird nie.
 * `liste === undefined` heißt „lädt noch“, `fehler` „Laden ist gescheitert“.
 */
export function useLieferantBankverbindungen(lieferantId: number) {
    const toast = useToast();
    const confirm = useConfirm();
    const basis = `/api/lieferanten/${lieferantId}/bankverbindungen`;
    const [stand, setStand] = useState<{ liste?: LieferantBankverbindung[]; darfBestaetigen: boolean }>({ darfBestaetigen: false });
    const [fehler, setFehler] = useState(false);
    const [ladeRunde, setLadeRunde] = useState(0);
    const [speichert, setSpeichert] = useState(false);
    const [inArbeitId, setInArbeitId] = useState<number | null>(null);
    const beschaeftigt = useRef(false);

    useEffect(() => {
        const abbruch = new AbortController();
        apiJson<Antwort>(basis, { signal: abbruch.signal }, LADEN_FEHLER)
            .then((daten) => {
                setStand({ liste: sortiereBankverbindungen(daten.eintraege ?? []), darfBestaetigen: daten.darfBestaetigen === true });
                setFehler(false);
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                setFehler(true);
                toast.error(fehlerText(err, LADEN_FEHLER));
            });
        return () => abbruch.abort();
    }, [basis, ladeRunde, toast]);

    /** Neu laden; die bisherige Liste bleibt bis zur Antwort stehen. */
    const neuLaden = useCallback(() => {
        setFehler(false);
        setLadeRunde(r => r + 1);
    }, []);

    const ersetze = (neu: LieferantBankverbindung) => setStand(vorher => ({
        ...vorher,
        liste: sortiereBankverbindungen([...(vorher.liste ?? []).filter(b => b.id !== neu.id), neu]),
    }));

    /** Exklusiv: nur eine Aktion zur Zeit. */
    const einzeln = async (id: number | null, aktion: () => Promise<void>) => {
        if (beschaeftigt.current) return;
        beschaeftigt.current = true;
        if (id === null) setSpeichert(true); else setInArbeitId(id);
        try {
            await aktion();
        } finally {
            beschaeftigt.current = false;
            setSpeichert(false);
            setInArbeitId(null);
        }
    };

    /** Legt an (`id === null`) oder ändert; danach neu laden (Standard gilt nur für eine). Liefert true bei Erfolg. */
    const speichern = async (entwurf: BankverbindungEntwurf, id: number | null): Promise<boolean> => {
        let ok = false;
        await einzeln(null, async () => {
            try {
                await apiJson<LieferantBankverbindung>(id === null ? basis : `${basis}/${id}`, {
                    method: id === null ? 'POST' : 'PUT', headers: JSON_HEADER, body: JSON.stringify(zuAnfrage(entwurf)),
                }, 'Bankverbindung konnte nicht gespeichert werden.');
                ok = true;
                const iban = formatIban(normalisiereIban(entwurf.iban));
                toast.success(id === null ? `Bankverbindung ${iban} angelegt.` : `Bankverbindung ${iban} gespeichert.`);
                neuLaden();
            } catch (err) {
                toast.error(fehlerText(err, 'Bankverbindung konnte nicht gespeichert werden.'));
            }
        });
        return ok;
    };

    const bestaetigen = async (b: LieferantBankverbindung): Promise<void> => {
        const ja = await confirm({
            title: 'Bankverbindung bestätigen',
            message: `${formatIban(b.iban)}: Hast du die Bankverbindung beim Lieferanten telefonisch geprüft? Ruf dafür die bekannte Nummer an, nicht die auf der Rechnung.`,
            confirmLabel: 'Ja, telefonisch geprüft',
            cancelLabel: 'Noch nicht',
            variant: 'warning',
            standardFokus: 'abbrechen',
        });
        if (!ja) return;
        await einzeln(b.id, async () => {
            try {
                ersetze(await apiJson<LieferantBankverbindung>(`${basis}/${b.id}/bestaetigen`, { method: 'POST' },
                    'Bankverbindung konnte nicht bestätigt werden.'));
                toast.success(`${formatIban(b.iban)} bestätigt. Sie kommt jetzt in Überweisungen.`);
            } catch (err) {
                toast.error(fehlerText(err, 'Bankverbindung konnte nicht bestätigt werden.'));
            }
        });
    };

    const aktivSetzen = async (b: LieferantBankverbindung, aktiv: boolean): Promise<void> => {
        const ersatz = aktiv ? 'Bankverbindung konnte nicht aktiviert werden.' : 'Bankverbindung konnte nicht deaktiviert werden.';
        if (aktiv && b.bestaetigt && !stand.darfBestaetigen) {
            const ja = await confirm({
                title: 'Bankverbindung aktivieren',
                message: `${formatIban(b.iban)}: ${BESTAETIGUNG_FAELLT_WEG}`,
                confirmLabel: 'Trotzdem aktivieren',
                cancelLabel: 'Abbrechen',
                variant: 'warning',
                standardFokus: 'abbrechen',
            });
            if (!ja) return;
        }
        await einzeln(b.id, async () => {
            try {
                const neu = await apiJson<LieferantBankverbindung>(`${basis}/${b.id}/aktiv`, {
                    method: 'PATCH', headers: JSON_HEADER, body: JSON.stringify({ aktiv }),
                }, ersatz);
                ersetze(neu);
                if (aktiv) {
                    // Ohne Recht hebt der Server die Bestätigung beim Reaktivieren auf.
                    const bestaetigungWeg = b.bestaetigt && !neu.bestaetigt;
                    toast.success(`${formatIban(b.iban)} ist wieder aktiv${bestaetigungWeg ? ' (nicht bestätigt)' : ''}.`);
                } else {
                    toast.success(`${formatIban(b.iban)} deaktiviert. Sie kommt nicht mehr in Überweisungen.`, {
                        aktion: { label: 'Wieder aktivieren', onClick: () => void aktivSetzen(b, true) },
                    });
                }
            } catch (err) {
                toast.error(fehlerText(err, ersatz));
            }
        });
    };

    return {
        liste: stand.liste,
        darfBestaetigen: stand.darfBestaetigen,
        fehler,
        neuLaden,
        speichern,
        speichert,
        bestaetigen,
        aktivSetzen,
        inArbeitId,
    };
}
