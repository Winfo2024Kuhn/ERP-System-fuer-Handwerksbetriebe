import { useState } from 'react';
import { giltAlsBezahlt } from '../../../components/kasse/zahlungsartRegeln';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import type { Beleg } from '../../../types';
import type { Kassenkonflikt } from '../../kasse/anfrage';
import { KasseFehler } from '../../kasse/anfrage';
import { bargeldLuecke } from '../../kasse/bargeld';
import { speichereBeleg } from '../belegeApi';
import { kassenstandDanach, kategorieBeimSpeichern, laeuftUeberKasse } from './kassenWirkung';
import { folgeSatz, platzVon } from './platz';
import { schonBezahltSatz } from './vorhandenesDokument';
import { bruttoVon, feldFehler, geltendeZahlungsart, hindernis, istBar, istBarausgabe, istFest, nurVorbelegtOffen, pruefAnfrage, pruefFormular, type PruefFormular } from './pruefFormular';

export interface Gespeichert {
    beleg: Beleg;
    geprueft: boolean;
    verlaesstKasse: boolean;
    /** Gewählter Zahlstand; `null`, wenn „Noch nicht“ nur vorn stand. */
    bezahlt: boolean | null;
}

interface Optionen {
    beleg: Beleg;
    stand: { saldo: number; mindestbestand: number } | null;
    /** Es gibt Eingaben, die beim Schließen verloren gingen. */
    onUngespeichert: (ungespeichert: boolean) => void;
    onGespeichert: (ergebnis: Gespeichert) => void;
}

/** Eingaben eines Belegs samt allem, was sich live daraus ergibt: Folge, Hindernis, Bargeld. */
export function usePruefFormular({ beleg, stand, onUngespeichert, onGespeichert }: Optionen) {
    const toast = useToast();
    const [f, setF] = useState(() => pruefFormular(beleg));
    const [geaendert, setGeaendert] = useState(false);
    const [gesehen, setGesehen] = useState(beleg);
    const [speichert, setSpeichert] = useState(false);
    const [absage, setAbsage] = useState<string | null>(null);
    const [konflikt, setKonflikt] = useState<Kassenkonflikt | null>(null);
    // Die KI ist fertig: neue Vorschläge nur übernehmen, wenn noch niemand etwas getippt hat.
    if (gesehen !== beleg) {
        setGesehen(beleg);
        if (!geaendert) setF(pruefFormular(beleg));
    }

    const setze = (teil: Partial<PruefFormular>) => {
        setF((alt) => ({ ...alt, ...teil }));
        setKonflikt(null);
        setAbsage(null);
        setGeaendert(true);
        onUngespeichert(true);
    };

    const fest = istFest(beleg);
    const bar = istBar(beleg, f);
    const verlaesstKasse = !fest && laeuftUeberKasse(beleg.belegKategorie) && !bar;
    const bezahlt = f.weg !== 'OFFEN' || giltAlsBezahlt(geltendeZahlungsart(beleg, f) ?? '');
    const platz = platzVon({ art: f.art, bar, bezahlt, mitLieferant: Boolean(f.lieferantId) });
    const brutto = bruttoVon(f);
    const danach = !fest && bar && stand && brutto !== null
        ? kassenstandDanach(stand.saldo, beleg, kategorieBeimSpeichern(beleg, geltendeZahlungsart(beleg, f) ?? ''), brutto) : null;
    const luecke = konflikt
        ? bargeldLuecke({ jetzt: Infinity, danach: konflikt.projizierterSaldo, mindestbestand: konflikt.mindestbestand })
        : danach !== null && stand ? bargeldLuecke({ jetzt: stand.saldo, danach, mindestbestand: stand.mindestbestand }) : null;
    const fehlt = hindernis(beleg, f);

    const fehler = feldFehler(beleg, f);
    const zwischenspeicherbar = beleg.status === 'NEU' && !fest;

    const speichere = (alsGeprueft: boolean) => {
        // Nur was noch auf die Prüfung wartet, darf unvollständig bleiben.
        const geprueft = alsGeprueft || !zwischenspeicherbar;
        if (speichert || Object.keys(fehler).length > 0 || (geprueft && (fehlt || (luecke && !konflikt)))) return;
        setSpeichert(true);
        setKonflikt(null);
        setAbsage(null);
        speichereBeleg(beleg.id, pruefAnfrage(beleg, f, geprueft)).then(
            (neu) => {
                setSpeichert(false);
                setGeaendert(false);
                onUngespeichert(false);
                onGespeichert({ beleg: neu, geprueft, verlaesstKasse, bezahlt: nurVorbelegtOffen(beleg, f) ? null : bezahlt });
            },
            (err: unknown) => {
                setSpeichert(false);
                if (err instanceof KasseFehler && err.konflikt) setKonflikt(err.konflikt);
                if (err instanceof KasseFehler && err.gesperrt && !err.konflikt) setAbsage(err.message);
                else toast.error(fehlerText(err, 'Der Beleg konnte nicht gespeichert werden.'));
            },
        );
    };

    return {
        /** Der Server lässt es so nicht zu und sagt, was stattdessen geht. Bleibt stehen, bis sich etwas ändert. */
        absage,
        f, setze, fest, bar, verlaesstKasse, geaendert, speichert, luecke, danach,
        barausgabe: istBarausgabe(beleg, f),
        hindernis: fehlt,
        feldFehler: fehler,
        zwischenspeicherbar,
        folge: fest ? 'Fest gebucht. Speichern ändert nur Konto und Notiz.'
            : (!verlaesstKasse && schonBezahltSatz(beleg, f)) || folgeSatz({ platz, bar, verlaesstKasse, bargeldDanach: danach, unklar: f.zahlstandUnklar && nurVorbelegtOffen(beleg, f) }),
        /** Nach dem Einlegen von Bargeld gilt wieder die eigene Rechnung mit dem neuen Stand. */
        vergissKonflikt: () => setKonflikt(null),
        speichere,
    };
}
