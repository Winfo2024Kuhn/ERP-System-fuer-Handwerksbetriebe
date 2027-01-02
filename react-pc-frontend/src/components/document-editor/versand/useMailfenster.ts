import { useRef, useState } from 'react';
import { AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN, type AusgangsGeschaeftsDokument } from '../../../types';
import { notifyDokumentChanged } from '../../../lib/dokumentChannel';
import { useToast } from '../../ui/toast';
import type { VorDemSendenErgebnis } from '../../../features/email/compose/emailComposeTypen';
import { zeigeServerHinweis } from '../../../lib/serverHinweis';
import { steuerAusDokument } from '../../../lib/umsatzsteuer';
import { apiJson, leseServerSatz } from '../../../lib/apiFehler';
import { brauchtBuchungsWarnung } from '../helpers';
import { pruefeVorERechnung } from '../eRechnungPruefung';
import type { PdfFormat } from '../EmailFormatDialog';
import { erzeugePdf, legePdfAb, pdfEndpunkt } from './pdfAblage';
import { ladeMailText } from './mailText';
import { abweichungVomPdf, pdfStandAus, pdfVeraltetMeldung, type PdfStand } from './pdfStand';
import { legtPdfBeimMailenAb, mailPdfDateiname, pruefeFormat } from './versandRegeln';
import type { VersandKontext } from './versandTypen';

const VERMERK_FEHLT = 'Die E-Mail ist verschickt, der Versand konnte aber nicht am Dokument vermerkt werden.';

const PRUEFUNG_FEHLT = 'Die E-Mail wurde nicht gesendet: Es ließ sich nicht prüfen, ob das PDF noch zum Dokument passt. Bitte versuch es noch einmal.';

/** Dateiname aus der Antwort von pdf-speichern; unlesbare Antwort hält den Versand nicht auf. */
async function dateinameAusAntwort(res: Response): Promise<string | null> {
    try {
        return ((await res.json()) as { dateiname?: string }).dateiname ?? null;
    } catch (e) {
        console.warn('Antwort der PDF-Ablage nicht lesbar:', e);
        return null;
    }
}

export interface MailVorbereitung {
    format: PdfFormat;
    gueltigkeitTage: number | null;
    mitFreigabe: boolean;
    entwurf: boolean;
}

/**
 * Mailfenster des Dokumenteditors: PDF erzeugen und anhängen, Text aus der
 * Vorlage holen, Rechnungen erst beim Senden buchen, danach Versand vermerken.
 */
export function useMailfenster(k: VersandKontext) {
    const toast = useToast();
    const [offen, setOffen] = useState(false);
    const [anhaenge, setAnhaenge] = useState<File[]>([]);
    const [text, setText] = useState('');
    /** Rechnung: gebucht wird erst beim Klick auf „E-Mail senden“. */
    const [buchungBeimSenden, setBuchungBeimSenden] = useState(false);
    const buchungsPdfRef = useRef<Blob | null>(null);
    /** Umsatzsteuer und Beträge beim Erzeugen dieses PDFs – Vergleich vor und nach dem Buchen. */
    const pdfStandRef = useRef<PdfStand | null>(null);
    // Ref statt State: muss synchron zwischen „PDF erzeugt“ und „Mail gesendet“ halten.
    // Nur ohne Entwurf darf der Versand vermerkt werden.
    const warEntwurfRef = useRef(false);

    /** @returns true, wenn das Mailfenster offen ist. Fehler zeigt ein Toast. */
    const vorbereiten = async ({ format, gueltigkeitTage, mitFreigabe, entwurf }: MailVorbereitung): Promise<boolean> => {
        try {
            pruefeFormat(format, k.dokumentTyp, entwurf);
            // Fehlende Leitweg-ID nur als Hinweis: Die Mail lässt sich vor dem Senden noch prüfen.
            if (format === 'zugferd') {
                await pruefeVorERechnung(k.kontextDaten.kundeId, hinweis => {
                    toast.warning(hinweis);
                    return true;
                });
            }
            if (!entwurf) k.versandDatum.uebernehmen();
            // Speichern liefert die aktuelle ID (React-State ist async).
            let dokumentId = k.dokument?.id ?? null;
            let stand = k.dokument;
            const gesichert = await k.sichern(!entwurf || !k.dokument?.id);
            if (!gesichert.ok) return false;
            if (gesichert.dokument) {
                stand = gesichert.dokument;
                dokumentId = stand.id;
            }
            // Rechnungen werden erst beim Senden gebucht (bucheVorDemSenden). Das PDF passt
            // trotzdem: Datum und Nummer stehen nach dem Speichern fest.
            const buchtBeimSenden = !entwurf && brauchtBuchungsWarnung(k.istRechnung, k.dokument);
            const anfrage = await k.createPdfRequest(false, entwurf);
            if (!anfrage) throw new Error('Konnte PDF-Anfrage nicht erstellen');
            const pdf = await erzeugePdf(pdfEndpunkt(format), anfrage);

            buchungsPdfRef.current = buchtBeimSenden ? pdf : null;
            pdfStandRef.current = stand && pdfStandAus(stand);
            let pdfDateiname: string | null = null;
            if (dokumentId && legtPdfBeimMailenAb({ entwurf, buchtBeimSenden, dokumentTyp: k.dokumentTyp, istRechnung: k.istRechnung })) {
                const res = await legePdfAb(dokumentId, pdf);
                if (res?.ok) pdfDateiname = await dateinameAusAntwort(res);
            }

            const typLabel = AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN.find(t => t.value === k.dokumentTyp)?.label || k.dokumentTyp;
            const dateiname = mailPdfDateiname({ typLabel, nummer: k.dokumentNummer, format, entwurf });
            const mailText = await ladeMailText(k, { steuersatz: (steuerAusDokument(stand) ?? k.leseSteuer()).satz, dokumentId, pdfDateiname, gueltigkeitTage, mitFreigabe });

            warEntwurfRef.current = entwurf;
            setBuchungBeimSenden(buchtBeimSenden);
            setAnhaenge([new File([pdf], dateiname, { type: 'application/pdf' })]);
            setText(mailText);
            setOffen(true);
            return true;
        } catch (err) {
            console.error('Fehler beim E-Mail-Versand vorbereiten:', err);
            toast.error('E-Mail konnte nicht vorbereitet werden: ' + (err instanceof Error ? err.message : ''));
            return false;
        }
    };

    /**
     * Läuft nach dem Klick auf „E-Mail senden“: Rechnung buchen. Scheitert das, geht
     * keine Mail raus. Danach wird das PDF für die Offenen Posten abgelegt.
     */
    const bucheVorDemSenden = async (): Promise<VorDemSendenErgebnis> => {
        // Schon vor dem Buchen veraltet (z. B. Umsatzsteuer umgestellt): gar nicht erst buchen.
        const vorher = abweichungVomPdf(pdfStandRef.current, k.dokument);
        if (vorher) {
            toast.error(pdfVeraltetMeldung(vorher, { gebucht: k.dokument?.gebucht === true, istRechnung: true }));
            return { weiter: false };
        }
        const gebucht = await k.bucheDokument();
        if (!gebucht) return { weiter: false };
        // Schlussrechnung: buchen() übernimmt den Betrag zum Buchungszeitpunkt. Weicht er vom
        // PDF ab (z. B. Abschlag inzwischen storniert), passt der Anhang nicht mehr.
        const nachher = abweichungVomPdf(pdfStandRef.current, gebucht);
        if (nachher) {
            buchungsPdfRef.current = null;
            toast.error(pdfVeraltetMeldung(nachher, { gebucht: true, istRechnung: true }));
            return { weiter: false };
        }
        const pdf = buchungsPdfRef.current;
        if (pdf && gebucht.id) {
            const res = await legePdfAb(gebucht.id, pdf);
            if (res?.ok) {
                buchungsPdfRef.current = null;
            } else {
                // Kein Grund, die Mail aufzuhalten: nur der Verweis in den Offenen Posten fehlt.
                toast.warning('Die Rechnung ist gebucht, das PDF konnte aber nicht bei den Offenen Posten '
                    + 'abgelegt werden. Die E-Mail wird trotzdem gesendet.');
            }
        }
        return { weiter: true, hinweisBeiSendefehler: 'Die Rechnung ist bereits gebucht. Bitte die E-Mail erneut senden.' };
    };

    /**
     * Alles, was beim Senden nicht gebucht wird (Angebot, AB, Entwurf): Zeigt das PDF noch
     * den Stand auf dem Server? In einem zweiten Tab kann er umgestellt worden sein.
     */
    const pruefeVorDemSenden = async (): Promise<VorDemSendenErgebnis> => {
        if (!k.dokument?.id) return { weiter: true };
        try {
            const aktuell = await apiJson<AusgangsGeschaeftsDokument>(
                `/api/ausgangs-dokumente/${encodeURIComponent(k.dokument.id)}`, undefined, PRUEFUNG_FEHLT);
            const abweichung = abweichungVomPdf(pdfStandRef.current, aktuell);
            if (!abweichung) return { weiter: true };
            toast.error(pdfVeraltetMeldung(abweichung, { gebucht: false, istRechnung: k.istRechnung }));
        } catch (err) {
            console.error('Dokument vor dem Senden nicht prüfbar:', err);
            toast.error(PRUEFUNG_FEHLT);
        }
        return { weiter: false };
    };

    const schliessen = () => {
        setOffen(false);
        setAnhaenge([]);
        setText('');
        warEntwurfRef.current = false;
        setBuchungBeimSenden(false);
        buchungsPdfRef.current = null;
        pdfStandRef.current = null;
    };

    /** Nach dem Senden: Versand vermerken (nicht beim Entwurf) und Verlauf neu starten. */
    const gesendet = async () => {
        const warEntwurf = warEntwurfRef.current;
        if (!warEntwurf && k.dokument?.id) {
            try {
                const res = await fetch(`/api/ausgangs-dokumente/${k.dokument.id}/email-versendet`, { method: 'POST' });
                if (res.ok) {
                    const aktualisiert = await res.json();
                    zeigeServerHinweis(toast, aktualisiert);
                    k.setDokument(aktualisiert);
                    notifyDokumentChanged({ projektId: k.projektId, anfrageId: k.anfrageId, dokumentId: aktualisiert.id });
                } else {
                    toast.warning(`${VERMERK_FEHLT} ${await leseServerSatz(res, '')}`.trim());
                }
            } catch (err) {
                console.error('Fehler beim Setzen des Versanddatums:', err);
                toast.warning(VERMERK_FEHLT);
            }
        }
        if (!warEntwurf) k.verlaufLeeren();
        schliessen();
    };

    return { offen, anhaenge, text, buchungBeimSenden, vorbereiten, vorDemSenden: buchungBeimSenden ? bucheVorDemSenden : pruefeVorDemSenden, schliessen, gesendet };
}
