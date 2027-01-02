import { useEffect, useState } from 'react';
import type { KundeDuplikatTreffer } from '../../components/KundeDuplikatHinweis';
import { useToast } from '../../components/ui/toast';
import { alsKundenArt, angabenFuerArt, pruefeSteuerAngaben, type KundenArt } from '../../lib/kundenSteuerAngaben';
import { ohneReineVorwahl } from '../../lib/phoneUtils';
import { pruefeZahlungszielTage } from '../../lib/zahlungsziel';
import type { KundeDetail } from '../../types';
import { anredeNachArtwechsel } from './kundenArt';
import { pruefeGeburtstag } from './kundenGeburtstag';
import { kundenSpeichernFehler } from './kundenSpeichernFehler';
import { useKundenSkonto } from './skonto/useKundenSkonto';
import { useKundenEmailZeilen } from './useKundenEmailZeilen';

function ladeNaechsteKundennummer(): Promise<string> {
    return fetch('/api/kunden/next-kundennummer')
        .then(res => {
            if (!res.ok) throw new Error(`HTTP ${res.status}`);
            return res.json();
        })
        .then(data => data.kundennummer || '');
}

interface Optionen {
    kunde: KundeDetail;
    isCreating: boolean;
    onSave: (kunde: KundeDetail) => void;
}

type Anfrage = { fehler: string; toast?: boolean } | { payload: KundeDetail };

/** Zustand und Speichern des Kundenformulars (Anlegen und Bearbeiten, inkl. Doppel-Eintrag-Prüfung). */
export function useKundenFormular({ kunde, isCreating, onSave }: Optionen) {
    const toast = useToast();
    const [formData, setFormData] = useState<KundeDetail>(kunde);
    // Als Text: Beim Tippen darf das Feld kurz leer sein, ohne auf 8 zu springen.
    const [zahlungszielText, setZahlungszielText] = useState(String(kunde.zahlungsziel ?? 8));
    const skonto = useKundenSkonto(kunde);
    const mails = useKundenEmailZeilen(kunde.kundenEmails);
    const [error, setError] = useState('');
    const [saving, setSaving] = useState(false);
    const [autoKundennummer, setAutoKundennummer] = useState(isCreating && !kunde.kundennummer);
    const [duplikate, setDuplikate] = useState<KundeDuplikatTreffer[] | null>(null);
    /** Nach einem gescheiterten Speicherversuch zeigen die Steuerfelder ihre Meldungen sofort. */
    const [steuerFehlerZeigen, setSteuerFehlerZeigen] = useState(false);
    const kundenart = alsKundenArt(formData.kundenart);

    // Kommt ein anderer Kunde herein, startet das Formular mit dessen Daten neu.
    const [vorlage, setVorlage] = useState(kunde);
    if (vorlage !== kunde) {
        setVorlage(kunde);
        setFormData(kunde);
        mails.emailsZuruecksetzen(kunde.kundenEmails);
        setZahlungszielText(String(kunde.zahlungsziel ?? 8));
        skonto.zuruecksetzen(kunde);
        setError('');
        setSteuerFehlerZeigen(false);
    }

    // Nächste verfügbare Kundennummer laden
    useEffect(() => {
        if (isCreating && autoKundennummer) {
            ladeNaechsteKundennummer()
                .then(kundennummer => setFormData(prev => ({ ...prev, kundennummer })))
                .catch(() => toast.error('Nächste Kundennummer konnte nicht geladen werden.'));
        }
    }, [isCreating, autoKundennummer, toast]);

    const setFeld = <K extends keyof KundeDetail>(field: K, value: KundeDetail[K]) => {
        setFormData(prev => ({ ...prev, [field]: value }));
    };

    /** Neue Kundenart; bei der Neuanlage passt sich die vorbelegte Anrede an. */
    const artWaehlen = (art: KundenArt) => {
        setFormData(prev => ({
            ...prev,
            kundenart: art,
            anrede: isCreating ? anredeNachArtwechsel(prev.anrede, art) : prev.anrede,
        }));
    };

    const setAutomatisch = (an: boolean) => {
        setAutoKundennummer(an);
        if (!an) setFormData(prev => ({ ...prev, kundennummer: '' }));
    };

    /** Prüft die Eingaben; liefert die Fehlermeldung oder den fertigen Request-Körper. */
    const baueAnfrage = (): Anfrage => {
        if (!formData.name.trim()) return { fehler: 'Bitte einen Kundennamen angeben.' };
        if ((!isCreating || !autoKundennummer) && !formData.kundennummer.trim()) {
            return { fehler: 'Bitte eine Kundennummer angeben oder "Automatisch" aktivieren.' };
        }
        const steuer = pruefeSteuerAngaben(kundenart, formData);
        const steuerFehler = steuer.leitwegId ?? steuer.ustIdNr;
        if (steuerFehler) return { fehler: steuerFehler, toast: true };
        const zahlungsziel = pruefeZahlungszielTage(zahlungszielText);
        if (!zahlungsziel.gueltig) return { fehler: zahlungsziel.meldung };
        const skontoFelder = skonto.baueFelder();
        if ('fehler' in skontoFelder) return skontoFelder;
        // Den Namen des Hauptansprechpartners leitet der Server ab; das Skonto kommt nur mit, wenn es hier änderbar ist.
        const { ansprechspartner: _abgeleitet, skontoRegel: _regel, skontoProzent: _prozent, skontoTage: _tage, ...eingaben } = formData;
        void [_abgeleitet, _regel, _prozent, _tage];
        return {
            payload: {
                ...eingaben,
                ...angabenFuerArt(kundenart, formData),
                kundennummer: (isCreating && autoKundennummer) ? '' : formData.kundennummer.trim(),
                // Die vorgeschlagene Ortsvorwahl allein ist keine Telefonnummer.
                telefon: ohneReineVorwahl(formData.telefon),
                mobiltelefon: ohneReineVorwahl(formData.mobiltelefon),
                kundenEmails: [...new Set(mails.emails.map(e => e.trim()).filter(Boolean))],
                zahlungsziel: zahlungsziel.tage,
                ...skontoFelder.felder,
                geburtstag: formData.geburtstag || null,
            },
        };
    };

    const speichern = async (duplikatBestaetigt: boolean) => {
        setError('');
        const geburtstagFehler = pruefeGeburtstag(formData.geburtstag);
        if (geburtstagFehler) {
            toast.error(geburtstagFehler);
            return;
        }
        const anfrage = baueAnfrage();
        if ('fehler' in anfrage) {
            if (anfrage.toast) {
                // USt-IdNr./Leitweg-ID: Meldung am Feld und als Toast.
                setSteuerFehlerZeigen(true);
                toast.error(anfrage.fehler);
            } else {
                setError(anfrage.fehler);
            }
            return;
        }
        const { payload } = anfrage;

        setSaving(true);
        try {
            const headers: Record<string, string> = { 'Content-Type': 'application/json' };
            if (duplikatBestaetigt) headers['X-Duplikat-Bestaetigt'] = 'true';
            const res = await fetch(isCreating ? '/api/kunden' : `/api/kunden/${kunde.id}`, {
                method: isCreating ? 'POST' : 'PUT',
                headers,
                body: JSON.stringify(payload),
            });

            // 409 mit Treffer-Liste = Duplikat-Verdacht
            if (res.status === 409 && isCreating) {
                const body = await res.json().catch(() => null);
                if (body && Array.isArray(body.duplikate) && body.duplikate.length > 0) {
                    setDuplikate(body.duplikate);
                    return;
                }
                setError(body?.message || 'Kundennummer ist bereits vergeben.');
                return;
            }

            if (!res.ok) {
                // Prüffehler des Servers (Geburtstag, USt-IdNr., Leitweg-ID …) als Toast mit seinem Wortlaut.
                toast.error(kundenSpeichernFehler(await res.json().catch(() => null)).meldung);
                return;
            }

            const antwort = await res.json().catch(() => payload);
            // Die Antwort (KundeListItemDto) enthält den Geburtstag nicht mehr (Datenminimierung):
            // den eingegebenen Wert behalten, falls die Akte danach nicht neu geladen werden kann.
            onSave({ ...antwort, geburtstag: payload.geburtstag });
        } catch (err: unknown) {
            toast.error(err instanceof Error && err.message
                ? `Kunde konnte nicht gespeichert werden: ${err.message}`
                : 'Kunde konnte nicht gespeichert werden.');
        } finally {
            setSaving(false);
        }
    };

    return {
        formData, setFormData, setFeld,
        kundenart, artWaehlen, steuerFehlerZeigen,
        zahlungszielText, setZahlungszielText, skonto,
        ...mails,
        autoKundennummer, setAutomatisch,
        error, saving, speichern,
        duplikate, setDuplikate,
    };
}
