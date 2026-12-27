import { heuteIso } from '../../../lib/datum';
import { mitSteuer } from '../../../lib/umsatzsteuer';
import { hauptansprechpartner, ladeKundenAnsprechpartner } from '../../../features/ansprechpartner/kundenAnsprechpartner';
import { vollerName } from '../../../features/ansprechpartner/ansprechpartnerAnrede';
import { DEFAULT_ZAHLUNGSZIEL_TAGE } from '../helpers';
import { faelligkeitIso } from './versandRegeln';
import type { VersandKontext } from './versandTypen';

type MailTextKontext = Pick<VersandKontext,
    'dokumentTyp' | 'dokumentNummer' | 'betreff' | 'kontextDaten' | 'zahlbetragNetto' | 'anfrageId' | 'leseDatum'>;

interface MailTextAngaben {
    /** Umsatzsteuersatz des Dokuments als Anteil. */
    steuersatz: number;
    dokumentId: number | null;
    pdfDateiname: string | null;
    gueltigkeitTage: number | null;
    mitFreigabe: boolean;
}

/**
 * Wen die Mail anspricht: die Hauptperson des Kunden, sonst die Angaben aus dem Dokument.
 * Klappt das Laden nicht, bleibt es bei den Angaben des Dokuments (Name und Anrede stimmen auch dort).
 */
async function leseAnsprache(daten: MailTextKontext['kontextDaten']) {
    const ausDokument = {
        anrede: daten.anrede || null,
        ansprechpartner: daten.ansprechpartner || '',
        recipient: daten.kundenEmails?.[0] ?? null,
    };
    if (!daten.kundeId) return ausDokument;
    try {
        const haupt = hauptansprechpartner(await ladeKundenAnsprechpartner(daten.kundeId));
        if (!haupt) return ausDokument;
        return { anrede: haupt.anrede, ansprechpartner: vollerName(haupt), recipient: haupt.email || ausDokument.recipient };
    } catch (e) {
        console.warn('Ansprechpartner für den E-Mail-Text konnten nicht geladen werden:', e);
        return ausDokument;
    }
}

/**
 * Lässt den E-Mail-Text aus der Vorlage des Backends erzeugen. Rechnungsdatum
 * und Fälligkeit kommen aus dem Datum oben auf dem Dokument. Klappt das nicht,
 * bleibt der Text leer und der Anwender schreibt selbst.
 */
export async function ladeMailText(k: MailTextKontext, angaben: MailTextAngaben): Promise<string> {
    const rechnungsdatum = k.leseDatum() || heuteIso();
    const zahlungszielTage = k.kontextDaten.zahlungsziel ?? DEFAULT_ZAHLUNGSZIEL_TAGE;
    const ansprache = await leseAnsprache(k.kontextDaten);
    try {
        const res = await fetch('/api/email/template', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                dokumentTyp: k.dokumentTyp,
                ...ansprache,
                kundenName: k.kontextDaten.kundenName || '',
                bauvorhaben: k.kontextDaten.projektBauvorhaben || k.betreff || '',
                projektnummer: k.kontextDaten.projektnummer || '',
                dokumentnummer: k.dokumentNummer || '',
                rechnungsdatum,
                faelligkeitsdatum: faelligkeitIso(rechnungsdatum, zahlungszielTage),
                betrag: k.zahlbetragNetto
                    ? `${mitSteuer(k.zahlbetragNetto, angaben.steuersatz).toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} €`
                    : undefined,
                dokumentId: angaben.dokumentId,
                isAnfrage: !!k.anfrageId,
                pdfDateiname: angaben.pdfDateiname,
                gueltigkeitTage: angaben.gueltigkeitTage,
                mitFreigabe: angaben.mitFreigabe,
            }),
        });
        if (!res.ok) return '';
        const vorlage = await res.json() as { body?: string };
        return vorlage.body || '';
    } catch (e) {
        console.warn('E-Mail-Template konnte nicht geladen werden:', e);
        return '';
    }
}
