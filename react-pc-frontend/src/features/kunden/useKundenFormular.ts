import { useEffect, useState } from 'react';
import type { KundeDuplikatTreffer } from '../../components/KundeDuplikatHinweis';
import { useToast } from '../../components/ui/toast';
import { ohneReineVorwahl } from '../../lib/phoneUtils';
import { pruefeZahlungszielTage } from '../../lib/zahlungsziel';
import type { KundeDetail } from '../../types';
import { pruefeGeburtstag } from './kundenGeburtstag';
import { kundenSpeichernFehler } from './kundenSpeichernFehler';

const MAX_EMAILS = 5;

/** Eine E-Mail-Zeile im Formular; `id` ist der stabile React-Schlüssel beim Entfernen. */
export interface EmailZeile {
    id: number;
    wert: string;
}

let naechsteEmailId = 0;
const emailZeile = (wert: string): EmailZeile => ({ id: ++naechsteEmailId, wert });

function startEmails(kunde: KundeDetail): EmailZeile[] {
    return (kunde.kundenEmails?.length ? kunde.kundenEmails : ['']).map(emailZeile);
}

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

/** Zustand und Speichern des Kundenformulars (Anlegen und Bearbeiten, inkl. Doppel-Eintrag-Prüfung). */
export function useKundenFormular({ kunde, isCreating, onSave }: Optionen) {
    const toast = useToast();
    const [formData, setFormData] = useState<KundeDetail>(kunde);
    // Als Text: Beim Tippen darf das Feld kurz leer sein, ohne auf 8 zu springen.
    const [zahlungszielText, setZahlungszielText] = useState(String(kunde.zahlungsziel ?? 8));
    const [emailZeilen, setEmails] = useState<EmailZeile[]>(() => startEmails(kunde));
    const emails = emailZeilen.map(z => z.wert);
    const [error, setError] = useState('');
    const [saving, setSaving] = useState(false);
    const [autoKundennummer, setAutoKundennummer] = useState(isCreating && !kunde.kundennummer);
    const [duplikate, setDuplikate] = useState<KundeDuplikatTreffer[] | null>(null);

    // Kommt ein anderer Kunde herein, startet das Formular mit dessen Daten neu.
    const [vorlage, setVorlage] = useState(kunde);
    if (vorlage !== kunde) {
        setVorlage(kunde);
        setFormData(kunde);
        setEmails(startEmails(kunde));
        setZahlungszielText(String(kunde.zahlungsziel ?? 8));
        setError('');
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

    const setAutomatisch = (an: boolean) => {
        setAutoKundennummer(an);
        if (!an) setFormData(prev => ({ ...prev, kundennummer: '' }));
    };

    const emailAendern = (index: number, value: string) => setEmails(prev => prev.map((zeile, i) => i === index ? { ...zeile, wert: value } : zeile));
    const emailHinzufuegen = () => setEmails(prev => (prev.length < MAX_EMAILS ? [...prev, emailZeile('')] : prev));
    const emailEntfernen = (index: number) => setEmails(prev => {
        const next = prev.filter((_, i) => i !== index);
        return next.length === 0 ? [emailZeile('')] : next;
    });

    /** Prüft die Eingaben; liefert die Fehlermeldung oder den fertigen Request-Körper. */
    const baueAnfrage = (): { fehler: string } | { payload: KundeDetail } => {
        if (!formData.name.trim()) return { fehler: 'Bitte einen Kundennamen angeben.' };
        if ((!isCreating || !autoKundennummer) && !formData.kundennummer.trim()) {
            return { fehler: 'Bitte eine Kundennummer angeben oder "Automatisch" aktivieren.' };
        }
        const zahlungsziel = pruefeZahlungszielTage(zahlungszielText);
        if (!zahlungsziel.gueltig) return { fehler: zahlungsziel.meldung };
        return {
            payload: {
                ...formData,
                kundennummer: (isCreating && autoKundennummer) ? '' : formData.kundennummer.trim(),
                // Die vorgeschlagene Ortsvorwahl allein ist keine Telefonnummer.
                telefon: ohneReineVorwahl(formData.telefon),
                mobiltelefon: ohneReineVorwahl(formData.mobiltelefon),
                kundenEmails: [...new Set(emails.map(e => e.trim()).filter(Boolean))],
                zahlungsziel: zahlungsziel.tage,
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
            setError(anfrage.fehler);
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
                const fehler = kundenSpeichernFehler(await res.json().catch(() => null));
                // Prüffehler am Geburtstag (Server: @PastOrPresent) wie die eigene Prüfung als Toast.
                if (fehler.geburtstag) {
                    toast.error(fehler.meldung);
                    return;
                }
                throw new Error(fehler.meldung);
            }

            const antwort = await res.json().catch(() => payload);
            // Die Antwort (KundeListItemDto) enthält den Geburtstag nicht mehr (Datenminimierung):
            // den eingegebenen Wert behalten, falls die Akte danach nicht neu geladen werden kann.
            onSave({ ...antwort, geburtstag: payload.geburtstag });
        } catch (err: unknown) {
            setError(err instanceof Error ? err.message : 'Speichern fehlgeschlagen.');
        } finally {
            setSaving(false);
        }
    };

    return {
        formData, setFormData, setFeld,
        zahlungszielText, setZahlungszielText,
        emails, emailZeilen, emailAendern, emailHinzufuegen, emailEntfernen, maxEmails: MAX_EMAILS,
        autoKundennummer, setAutomatisch,
        error, saving, speichern,
        duplikate, setDuplikate,
    };
}
