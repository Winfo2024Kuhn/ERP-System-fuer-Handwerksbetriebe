import { useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { lohnabrechnungTitel } from './lohnabrechnungListe';
import { trageLohnabrechnungNach } from './lohnabrechnungApi';
import { KI_LIEST_NOCH, monatOptionenNachtrag, nachtragVollstaendig, type MonatJahr } from './lohnNachtragen';
import { seitenPflichtGrund } from './lohnSeiten';
import { zeitraumAusVorschlag } from './lohnVorschlag';
import { useLohnPdfFelder } from './useLohnPdfFelder';

interface Optionen {
    mitarbeiter?: { id: number; name: string };
    vorgabe: MonatJahr;
    zeitraumFest?: boolean;
    jahrFest?: boolean;
    heute: Date;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

const UNVOLLSTAENDIG = 'Bitte Mitarbeiter, Monat und Bruttolohn eintragen.';

/** Zustand, Prüfung und Senden für „Lohnabrechnung nachtragen“; Bruttolohn, PDF und KI über `useLohnPdfFelder`. */
export function useLohnNachtragen({ mitarbeiter, vorgabe, zeitraumFest, jahrFest, heute, onGespeichert, onSchliessen }: Optionen) {
    const toast = useToast();
    const [auswahl, setAuswahl] = useState({
        mitarbeiterId: mitarbeiter ? String(mitarbeiter.id) : '',
        mitarbeiterName: mitarbeiter?.name ?? '',
        jahr: String(vorgabe.jahr),
        monat: String(vorgabe.monat),
    });
    const [sendet, setSendet] = useState(false);
    const auswahlRef = useRef(auswahl);
    useEffect(() => { auswahlRef.current = auswahl; }, [auswahl]);

    const pdf = useLohnPdfFelder({
        mitarbeiterId: auswahl.mitarbeiterId ? Number(auswahl.mitarbeiterId) : null,
        jahr: Number(auswahl.jahr),
        monat: Number(auswahl.monat),
        startBrutto: '',
        zeitraumUebernehmen: (v, beruehrt) => {
            const zeitraum = zeitraumAusVorschlag(v, { zeitraumFest, jahrFest, jahr: Number(auswahlRef.current.jahr), heute, beruehrt });
            if (zeitraum) setAuswahl(a => ({ ...a, jahr: String(zeitraum.jahr), monat: String(zeitraum.monat) }));
            return !!zeitraum;
        },
    });

    const waehleMitarbeiter = (id: string, name: string) => setAuswahl(a => ({ ...a, mitarbeiterId: id, mitarbeiterName: name }));

    const waehleJahr = (jahr: string) => {
        pdf.zeitraumBeruehrt();
        setAuswahl(a => {
            const gesperrt = monatOptionenNachtrag(Number(jahr), heute).find(o => o.value === a.monat)?.disabled;
            return { ...a, jahr, monat: gesperrt ? '' : a.monat };
        });
    };

    const waehleMonat = (monat: string) => {
        pdf.zeitraumBeruehrt();
        setAuswahl(a => ({ ...a, monat }));
    };

    const vollstaendig = nachtragVollstaendig({ ...auswahl, bruttolohn: pdf.werte.bruttolohn });
    const sperrgrund = pdf.kiLiest ? KI_LIEST_NOCH
        : !vollstaendig ? UNVOLLSTAENDIG
            : pdf.seitenFehlen ? seitenPflichtGrund(auswahl.mitarbeiterName) : null;

    const speichern = () => {
        if (sendet || sperrgrund) return;
        const werte = pdf.pruefe();
        if (!werte) return;
        const zeitraum = { jahr: Number(auswahl.jahr), monat: Number(auswahl.monat) };
        setSendet(true);
        trageLohnabrechnungNach({ mitarbeiterId: Number(auswahl.mitarbeiterId), ...zeitraum, ...werte, datei: pdf.datei })
            .then(() => {
                toast.success(`Lohnabrechnung für ${auswahl.mitarbeiterName}, ${lohnabrechnungTitel(zeitraum)} gespeichert.`);
                setSendet(false);
                onGespeichert();
                onSchliessen();
            })
            .catch(err => {
                setSendet(false);
                toast.error(fehlerText(err, 'Die Lohnabrechnung konnte nicht gespeichert werden.'));
            });
    };

    return { auswahl, pdf, sendet, sperrgrund, waehleMitarbeiter, waehleJahr, waehleMonat, speichern };
}
