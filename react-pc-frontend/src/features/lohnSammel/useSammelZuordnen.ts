import { useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useAbbrechbareAnfrage } from '../../hooks/useAbbrechbareAnfrage';
import { fehlerText } from '../../lib/apiFehler';
import { useAktiveMitarbeiter } from '../mitarbeiter/aktiveMitarbeiter';
import { pruefePdf } from '../../components/pdfDialog/pruefePdf';
import { KI_LIEST_NOCH, monatOptionenNachtrag, vormonat, type MonatJahr } from '../mitarbeiter/lohnNachtragen';
import { ersteSeite } from '../mitarbeiter/lohnSeiten';
import { zeitraumAusVorschlag } from '../mitarbeiter/lohnVorschlag';
import { ladeSammelVorschlag, speichereSammel, type SammelVorschlag } from './sammelApi';
import { erfolgText, leereZeile, pruefeSammel, zeilenAusVorschlag, type SammelZeile } from './sammelZuordnung';

const ERSATZ = 'Die KI konnte die PDF gerade nicht auslesen. Bitte die Zeilen selbst ausfüllen.';
const OHNE_PDF = 'Bitte zuerst die Sammel-PDF ablegen.';
const OHNE_MONAT = 'Bitte den Monat wählen.';

const gleicherMonat = (a: MonatJahr | null, jahr: string, monat: string) => !!a && String(a.jahr) === jahr && String(a.monat) === monat;

/**
 * Zustand für „Sammel-PDF zuordnen“: abgelegte PDF, Monat, eine Zeile je Abrechnung und Speichern in einem Rutsch.
 * Beim Ablegen liest die KI die PDF; Monat und Jahr übernimmt sie, solange der Nutzer sie nicht selbst gewählt hat.
 * „Schon vorhanden“ gilt nur für den Monat, für den die KI gefragt wurde.
 */
export function useSammelZuordnen({ heute, onGespeichert, onSchliessen }: { heute: Date; onGespeichert: () => void; onSchliessen: () => void }) {
    const toast = useToast();
    const { mitarbeiter, ausgeschiedene, laedt: mitarbeiterLaden } = useAktiveMitarbeiter();
    const [pdf, setPdf] = useState<{ datei: File | null; nr: number; fehler: string | null }>({ datei: null, nr: 0, fehler: null });
    const [zeitraum, setZeitraum] = useState(() => {
        const start = vormonat(heute);
        return { jahr: String(start.jahr), monat: String(start.monat), vorgeschlagen: false };
    });
    const [zeilen, setZeilen] = useState<SammelZeile[]>([]);
    const [vorschlagFuer, setVorschlagFuer] = useState<MonatJahr | null>(null);
    const [aktiv, setAktiv] = useState<number | null>(null);
    const [sendet, setSendet] = useState(false);
    const naechsterSchluessel = useRef(1);
    const zeitraumBeruehrt = useRef(false);
    const zeitraumRef = useRef(zeitraum);
    useEffect(() => { zeitraumRef.current = zeitraum; }, [zeitraum]);

    const uebernimm = (v: SammelVorschlag) => {
        const gefragt = { jahr: Number(zeitraumRef.current.jahr), monat: Number(zeitraumRef.current.monat) };
        const neu = zeilenAusVorschlag(v, naechsterSchluessel.current);
        const liste = neu.length > 0 ? neu : [leereZeile(naechsterSchluessel.current)];
        naechsterSchluessel.current += liste.length;
        setZeilen(liste);
        setAktiv(liste[0].schluessel);
        setVorschlagFuer({ jahr: v.jahr ?? gefragt.jahr, monat: v.monat ?? gefragt.monat });
        const ausPdf = zeitraumAusVorschlag(v, { jahr: gefragt.jahr, heute, beruehrt: zeitraumBeruehrt.current ? ['zeitraum'] : [] });
        if (ausPdf) setZeitraum({ jahr: String(ausPdf.jahr), monat: String(ausPdf.monat), vorgeschlagen: true });
    };

    const datei = pdf.datei;
    const vorschlag = useAbbrechbareAnfrage(datei ? `sammel-${pdf.nr}` : null, signal => (datei
        ? ladeSammelVorschlag(datei, { jahr: Number(zeitraumRef.current.jahr), monat: Number(zeitraumRef.current.monat) }, signal)
        : Promise.reject(new Error(ERSATZ))), uebernimm, ERSATZ);

    const waehleDatei = (neu: File | null) => {
        const meldung = neu ? pruefePdf(neu) : null;
        if (meldung) {
            setPdf(p => ({ ...p, fehler: meldung }));
            toast.error(meldung);
            return;
        }
        setZeilen([]);
        setAktiv(null);
        setVorschlagFuer(null);
        setPdf(p => ({ datei: neu, nr: p.nr + 1, fehler: null }));
    };

    const waehleZeitraum = (teil: { jahr?: string; monat?: string }) => {
        zeitraumBeruehrt.current = true;
        setZeitraum(z => {
            const jahr = teil.jahr ?? z.jahr;
            let monat = teil.monat ?? z.monat;
            if (monatOptionenNachtrag(Number(jahr), heute).find(o => o.value === monat)?.disabled) monat = '';
            return { jahr, monat, vorgeschlagen: false };
        });
    };

    const aendereZeile = (schluessel: number, teil: Partial<Pick<SammelZeile, 'mitarbeiterId' | 'seiten' | 'bruttolohn'>>) =>
        setZeilen(liste => liste.map(z => (z.schluessel === schluessel ? { ...z, ...teil, ausKi: false } : z)));

    const fuegeZeileHinzu = () => {
        const neu = leereZeile(naechsterSchluessel.current++);
        setZeilen(liste => [...liste, neu]);
        setAktiv(neu.schluessel);
    };

    const entferneZeile = (schluessel: number) => setZeilen(liste => liste.filter(z => z.schluessel !== schluessel));

    const name = (id: string) => [...mitarbeiter, ...ausgeschiedene].find(m => String(m.id) === id)?.name ?? '';
    const vorhandenGilt = gleicherMonat(vorschlagFuer, zeitraum.jahr, zeitraum.monat);
    const pruefung = pruefeSammel(zeilen, { seitenGesamt: vorschlag.ergebnis?.seitenGesamt ?? null, name, vorhandenGilt });
    const sperrgrund = vorschlag.laedt ? KI_LIEST_NOCH : !datei ? OHNE_PDF : !zeitraum.monat ? OHNE_MONAT : pruefung.grund;
    const aktiveZeile = zeilen.find(z => z.schluessel === aktiv) ?? zeilen[0];

    const speichern = () => {
        if (sendet || sperrgrund || !datei) return;
        const monat = { jahr: Number(zeitraum.jahr), monat: Number(zeitraum.monat) };
        const anzahl = pruefung.speicherbar.length;
        setSendet(true);
        speichereSammel({ datei, ...monat, zuordnungen: pruefung.speicherbar })
            .then(() => {
                toast.success(erfolgText(anzahl, monat));
                setSendet(false);
                onGespeichert();
                onSchliessen();
            })
            .catch(err => {
                setSendet(false);
                toast.error(fehlerText(err, 'Die Lohnabrechnungen konnten nicht gespeichert werden.'));
            });
    };

    return {
        datei, dateiFehler: pdf.fehler, zeitraum, zeilen, pruefung, sperrgrund, sendet,
        // Ausgeschiedene als eigene Gruppe darunter: die letzte Abrechnung kommt oft nach dem Austritt.
        mitarbeiterOptionen: [
            ...mitarbeiter.map(m => ({ value: String(m.id), label: m.name })),
            ...ausgeschiedene.map(m => ({ value: String(m.id), label: m.name, gruppe: 'Ausgeschieden' })),
        ],
        mitarbeiterLaden,
        kiLiest: vorschlag.laedt,
        hinweis: vorschlag.fehler ?? vorschlag.ergebnis?.hinweis ?? null,
        seitenGesamt: vorschlag.ergebnis?.seitenGesamt ?? null,
        /** Monat, für den „schon vorhanden“ gilt (Name in der Zeile). */
        vorhandenMonat: vorhandenGilt ? vorschlagFuer : null,
        sprungSeite: ersteSeite(aktiveZeile?.seiten ?? null),
        name, waehleDatei, waehleZeitraum, aendereZeile, fuegeZeileHinzu, entferneZeile, setAktiv, speichern,
    };
}

export type SammelZuordnen = ReturnType<typeof useSammelZuordnen>;
