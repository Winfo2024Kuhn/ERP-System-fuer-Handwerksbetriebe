import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { lohnabrechnungTitel } from './lohnabrechnungListe';
import { trageLohnabrechnungNach } from './lohnabrechnungApi';
import {
    monatOptionenNachtrag, nachtragVollstaendig, pruefeBruttolohn, pruefePdf,
    type MonatJahr, type NachtragFelder,
} from './lohnNachtragen';

interface Optionen {
    mitarbeiter?: { id: number; name: string };
    vorgabe: MonatJahr;
    heute: Date;
    onGespeichert: () => void;
    onSchliessen: () => void;
}

/** Zustand, Prüfung und Senden für „Lohnabrechnung nachtragen“. */
export function useLohnNachtragen({ mitarbeiter, vorgabe, heute, onGespeichert, onSchliessen }: Optionen) {
    const toast = useToast();
    const [felder, setFelder] = useState<NachtragFelder>({
        mitarbeiterId: mitarbeiter ? String(mitarbeiter.id) : '',
        jahr: String(vorgabe.jahr),
        monat: String(vorgabe.monat),
        bruttolohn: '',
    });
    const [mitarbeiterName, setMitarbeiterName] = useState(mitarbeiter?.name ?? '');
    const [datei, setDatei] = useState<File | null>(null);
    const [dateiFehler, setDateiFehler] = useState<string | null>(null);
    const [bruttoFehler, setBruttoFehler] = useState<string | null>(null);
    const [sendet, setSendet] = useState(false);

    const waehleMitarbeiter = (id: string, name: string) => {
        setFelder(f => ({ ...f, mitarbeiterId: id }));
        setMitarbeiterName(name);
    };

    const waehleJahr = (jahr: string) => setFelder(f => {
        const gesperrt = monatOptionenNachtrag(Number(jahr), heute).find(o => o.value === f.monat)?.disabled;
        return { ...f, jahr, monat: gesperrt ? '' : f.monat };
    });

    const waehleMonat = (monat: string) => setFelder(f => ({ ...f, monat }));

    const setzeBruttolohn = (bruttolohn: string) => {
        setFelder(f => ({ ...f, bruttolohn }));
        setBruttoFehler(null);
    };

    const waehleDatei = (neu: File | null) => {
        const fehler = neu ? pruefePdf(neu) : null;
        setDateiFehler(fehler);
        setDatei(fehler ? null : neu);
    };

    const speichern = () => {
        if (sendet || !nachtragVollstaendig(felder)) return;
        const brutto = pruefeBruttolohn(felder.bruttolohn);
        if (!brutto.ok) {
            setBruttoFehler(brutto.meldung);
            return;
        }
        const zeitraum = { jahr: Number(felder.jahr), monat: Number(felder.monat) };
        setSendet(true);
        trageLohnabrechnungNach({ mitarbeiterId: Number(felder.mitarbeiterId), ...zeitraum, bruttolohn: brutto.wert, datei })
            .then(() => {
                toast.success(`Lohnabrechnung für ${mitarbeiterName}, ${lohnabrechnungTitel(zeitraum)} gespeichert.`);
                setSendet(false);
                onGespeichert();
                onSchliessen();
            })
            .catch(err => {
                setSendet(false);
                toast.error(fehlerText(err, 'Die Lohnabrechnung konnte nicht gespeichert werden.'));
            });
    };

    return {
        felder, datei, dateiFehler, bruttoFehler, sendet,
        vollstaendig: nachtragVollstaendig(felder),
        waehleMitarbeiter, waehleJahr, waehleMonat, setzeBruttolohn, waehleDatei, speichern,
    };
}

export type LohnNachtragen = ReturnType<typeof useLohnNachtragen>;
