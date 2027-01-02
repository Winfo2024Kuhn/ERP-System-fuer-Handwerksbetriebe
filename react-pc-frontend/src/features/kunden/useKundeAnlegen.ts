import { useEffect, useState } from 'react';
import type { KundeDuplikatTreffer } from '../../components/KundeDuplikatHinweis';
import { useToast } from '../../components/ui/toast';
import { angabenFuerArt, pruefeSteuerAngaben, type KundenArt } from '../../lib/kundenSteuerAngaben';
import { ohneReineVorwahl } from '../../lib/phoneUtils';
import { pruefeZahlungszielTage } from '../../lib/zahlungsziel';
import type { Kunde } from '../../types';
import { anredeNachArtwechsel } from './kundenArt';
import { kundenSpeichernFehler } from './kundenSpeichernFehler';
import { useKundenSkonto } from './skonto/useKundenSkonto';

export interface KundeAnlegenDaten {
    kundenart: KundenArt;
    name: string;
    kundennummer: string;
    anrede: string;
    ustIdNr: string;
    leitwegId: string;
    strasse: string;
    plz: string;
    ort: string;
    telefon: string;
    mobiltelefon: string;
    email: string;
    /** Als Text: Beim Tippen darf das Feld kurz leer sein, ohne auf 8 zu springen. */
    zahlungsziel: string;
}

const START: KundeAnlegenDaten = {
    kundenart: 'PRIVAT', name: '', kundennummer: '', anrede: '',
    ustIdNr: '', leitwegId: '', strasse: '', plz: '', ort: '', telefon: '', mobiltelefon: '',
    email: '', zahlungsziel: '8',
};

/**
 * Zustand und Speichern von „Neuen Kunden anlegen“ (Projekt anlegen, Anfrage):
 * Prüfung vor dem Senden, POST /api/kunden, Duplikat-Rückfrage (409 mit Treffern)
 * und Kundennummer-Konflikt (409 ohne Treffer). Fehler des Servers als Toast.
 */
export function useKundeAnlegen(onSuccess: (kunde: Kunde) => void) {
    const toast = useToast();
    const [daten, setDaten] = useState<KundeAnlegenDaten>(START);
    const skonto = useKundenSkonto({});
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [kundennummerError, setKundennummerError] = useState<string | null>(null);
    const [autoKundennummer, setAutoKundennummer] = useState(true);
    const [duplikate, setDuplikate] = useState<KundeDuplikatTreffer[] | null>(null);
    const [steuerFehlerZeigen, setSteuerFehlerZeigen] = useState(false);

    useEffect(() => {
        if (!autoKundennummer) return;
        fetch('/api/kunden/next-kundennummer')
            .then(res => {
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                return res.json();
            })
            .then(data => setDaten(prev => ({ ...prev, kundennummer: data.kundennummer || '' })))
            .catch(() => toast.error('Nächste Kundennummer konnte nicht geladen werden.'));
    }, [autoKundennummer, toast]);

    const setFeld = <K extends keyof KundeAnlegenDaten>(feld: K, wert: KundeAnlegenDaten[K]) => {
        setDaten(prev => ({ ...prev, [feld]: wert }));
        if (feld === 'kundennummer') setKundennummerError(null);
    };

    const artWaehlen = (art: KundenArt) =>
        setDaten(prev => ({ ...prev, kundenart: art, anrede: anredeNachArtwechsel(prev.anrede, art) }));

    const setAutomatisch = (an: boolean) => {
        setAutoKundennummer(an);
        if (!an) setDaten(prev => ({ ...prev, kundennummer: '' }));
    };

    /** Prüft die Eingaben; liefert die Fehlermeldung oder den Request-Körper. */
    const baueAnfrage = (): { fehler: string; steuer?: boolean } | { payload: Record<string, unknown> } => {
        if (!daten.name.trim()) return { fehler: 'Bitte einen Kundennamen angeben.' };
        if (!autoKundennummer && !daten.kundennummer.trim()) {
            return { fehler: 'Bitte eine Kundennummer angeben oder "Automatisch" aktivieren.' };
        }
        const steuer = pruefeSteuerAngaben(daten.kundenart, daten);
        const steuerFehler = steuer.leitwegId ?? steuer.ustIdNr;
        if (steuerFehler) return { fehler: steuerFehler, steuer: true };
        const zahlungsziel = pruefeZahlungszielTage(daten.zahlungsziel);
        if (!zahlungsziel.gueltig) return { fehler: zahlungsziel.meldung };
        const skontoFelder = skonto.baueFelder();
        if ('fehler' in skontoFelder) return skontoFelder;
        return {
            payload: {
                name: daten.name.trim(),
                kundennummer: autoKundennummer ? '' : daten.kundennummer.trim(),
                ...angabenFuerArt(daten.kundenart, daten),
                anrede: daten.anrede || null,
                strasse: daten.strasse.trim() || null,
                plz: daten.plz.trim() || null,
                ort: daten.ort.trim() || null,
                telefon: ohneReineVorwahl(daten.telefon) || null,
                mobiltelefon: ohneReineVorwahl(daten.mobiltelefon) || null,
                zahlungsziel: zahlungsziel.tage,
                ...skontoFelder.felder,
                kundenEmails: daten.email.trim() ? [daten.email.trim()] : [],
            },
        };
    };

    /** Führt den POST aus. Bei 409 mit Treffern öffnet sich die Duplikat-Rückfrage. */
    const speichern = async (bestaetigt: boolean): Promise<void> => {
        setError(null);
        const anfrage = baueAnfrage();
        if ('fehler' in anfrage) {
            if (anfrage.steuer) {
                setSteuerFehlerZeigen(true);
                toast.error(anfrage.fehler);
            } else {
                setError(anfrage.fehler);
            }
            return;
        }
        setSaving(true);
        setKundennummerError(null);
        try {
            const headers: Record<string, string> = { 'Content-Type': 'application/json' };
            if (bestaetigt) headers['X-Duplikat-Bestaetigt'] = 'true';
            const res = await fetch('/api/kunden', { method: 'POST', headers, body: JSON.stringify(anfrage.payload) });

            if (res.status === 409) {
                const body = await res.json().catch(() => ({}));
                if (body && Array.isArray(body.duplikate) && body.duplikate.length > 0) {
                    setDuplikate(body.duplikate);
                    return;
                }
                setKundennummerError(body?.message || 'Kundennummer ist bereits vergeben.');
                return;
            }
            if (!res.ok) {
                toast.error(kundenSpeichernFehler(await res.json().catch(() => null)).meldung);
                return;
            }
            onSuccess(await res.json());
        } catch (err) {
            toast.error(err instanceof Error && err.message
                ? `Kunde konnte nicht gespeichert werden: ${err.message}`
                : 'Kunde konnte nicht gespeichert werden.');
        } finally {
            setSaving(false);
        }
    };

    /** Bestehenden Kunden aus Hinweis oder Rückfrage übernehmen; ohne Akte die Treffer-Daten. */
    const bestehendenWaehlen = async (treffer: KundeDuplikatTreffer) => {
        setDuplikate(null);
        try {
            const res = await fetch(`/api/kunden/${treffer.id}`);
            if (res.ok) {
                onSuccess(await res.json());
                return;
            }
        } catch (err) {
            console.warn('Kunden-Detail konnte nicht geladen werden, Treffer-Daten werden übernommen:', err);
        }
        onSuccess({
            id: treffer.id,
            name: treffer.name,
            kundennummer: treffer.kundennummer,
            ansprechspartner: treffer.ansprechspartner,
            strasse: treffer.strasse,
            plz: treffer.plz,
            ort: treffer.ort,
            kundenEmails: treffer.kundenEmails,
        } as Kunde);
    };

    return {
        daten, setFeld, setDaten, artWaehlen, skonto,
        autoKundennummer, setAutomatisch,
        saving, error, kundennummerError, steuerFehlerZeigen,
        speichern, duplikate, setDuplikate, bestehendenWaehlen,
    };
}
