import { useCallback, useLayoutEffect, useRef, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import DocumentPreviewModal from '../components/DocumentPreviewModal';
import { Button } from '../components/ui/button';
import { Reiter, ReiterPanel } from '../components/ui/reiter';
import { SuchFeld } from '../components/ui/such-feld';
import { useToast } from '../components/ui/toast';
import { BelegkostenKnopf } from '../features/bestellungen/belegkosten/BelegkostenKnopf';
import { SUCHE_MAX_LAENGE, SUCHE_MIN_LAENGE, gesamtJeGruppe, wirksameSuche } from '../features/bestellungen/bestellungenNachladen';
import { OFFENE_TABS, tabLeiste } from '../features/bestellungen/bestellungenTabs';
import { DokumentSuchenDialog } from '../features/bestellungen/DokumentSuchenDialog';
import { AnsichtSchalter } from '../features/bestellungen/AnsichtSchalter';
import type { DokumentenKette, FassungsVorschlag, KartenOrt } from '../features/bestellungen/ketteTypen';
import type { VorschlagsTyp } from '../features/bestellungen/kettenVorschlag';
import { KettenZuordnung } from '../features/bestellungen/KettenZuordnung';
import { OffeneListe } from '../features/bestellungen/OffeneListe';
import { SuchTreffer } from '../features/bestellungen/SuchTreffer';
import { merkeNaechsteKarte } from '../features/bestellungen/naechsteKarte';
import { useBestellungsAktionen, type SammelText } from '../features/bestellungen/useBestellungsAktionen';
import type { BestellungsUmfeld } from '../features/bestellungen/umfeld';
import { useAnsicht } from '../features/bestellungen/useAnsicht';
import { useHeute } from '../features/bestellungen/useHeute';
import type { SpeicherErgebnis } from '../features/bestellungen/useKartenSperre';
import { useUebersicht } from '../features/bestellungen/useUebersicht';
import { KEIN_FILTER, useVergangene, type VergangeneFilter } from '../features/bestellungen/vergangeneLaden';
import { FassungsVergleich } from '../features/bestellungen/vorschlag/FassungsVergleich';
import { NeueVersionDialog } from '../features/bestellungen/vorschlag/NeueVersionDialog';
import { VergangeneListe } from '../features/bestellungen/VergangeneListe';

const ID_PREFIX = 'bestellungen';

/** Einkauf → Bestellungen: vorne die offene Arbeit in Tabs, rechts Vergangenes, darüber eine Suche über alles. */
export default function BestellungenUebersicht() {
    const toast = useToast();
    const { heute, erneuere } = useHeute();
    const [tab, setTab] = useState<KartenOrt>('bestellt');
    const [ansicht, setAnsicht] = useAnsicht();
    const [aufgeklappt, setAufgeklappt] = useState<ReadonlySet<string>>(new Set());
    const [suchtext, setSuchtext] = useState('');
    const [filter, setFilter] = useState<VergangeneFilter>(KEIN_FILTER);
    /** Zählt hoch, wenn der Knopf „Belegkosten zuordnen“ seine Zahl frisch holen soll. */
    const [belegeStand, setBelegeStand] = useState(0);
    const [vorschau, setVorschau] = useState<{ url: string; title: string } | null>(null);
    const [dokumentSuche, setDokumentSuche] = useState<{ kette: DokumentenKette; startTyp: VorschlagsTyp | null } | null>(null);
    const [zuordnung, setZuordnung] = useState<{ kette: DokumentenKette; startId?: number } | null>(null);
    const [neueVersion, setNeueVersion] = useState<DokumentenKette | null>(null);
    const [vergleich, setVergleich] = useState<{ kette: DokumentenKette; frage: FassungsVorschlag } | null>(null);
    const inhalt = useRef<HTMLDivElement>(null);
    const suchzeile = useRef<HTMLDivElement>(null);

    const suche = wirksameSuche(suchtext);
    const zeigtVergangene = suche === '' && tab === 'vergangene';
    const offen = useUebersicht('', heute, toast.error);
    const treffer = useUebersicht(suche || null, heute, toast.error);
    const vergangene = useVergangene(zeigtVergangene, filter, '', toast.error);
    const vergangeneTreffer = useVergangene(suche !== '', KEIN_FILTER, suche, toast.error);

    const ladeAlles = () => {
        erneuere();
        offen.neuLaden();
        if (suche) {
            treffer.neuLaden();
            vergangeneTreffer.aktualisiere();
        }
        if (zeigtVergangene) vergangene.aktualisiere();
    };
    // Aktionen enden oft erst nach einem Tab-Wechsel: dann laden, was jetzt zu sehen ist, nicht was beim Klick zu sehen war
    const ladeAllesRef = useRef(ladeAlles);
    useLayoutEffect(() => { ladeAllesRef.current = ladeAlles; });
    const neuLaden = useCallback(() => ladeAllesRef.current(), []);
    const { beschaeftigt, sammelLaeuft, alleAblegen, ...aendern } = useBestellungsAktionen([offen, treffer], neuLaden);

    const suchEingabe = () => suchzeile.current?.querySelector('input');
    /** Wohin der Fokus geht, wenn keine Karte mehr da ist. */
    const fokusOhneKarten = () => (suche ? suchEingabe() : document.getElementById(`${ID_PREFIX}-reiter-${tab}`));

    /** Mit der Antwort verschwindet der Vorschlag samt Knopf. Der Fokus bleibt an der Karte. */
    const beantworte = async (kette: DokumentenKette, antwort: () => Promise<SpeicherErgebnis>) => {
        const weiter = merkeNaechsteKarte(inhalt.current, kette.id, fokusOhneKarten);
        const ergebnis = await antwort();
        weiter(true);
        return ergebnis;
    };

    const umfeld: BestellungsUmfeld = {
        heute,
        beschaeftigt,
        ansicht,
        onAnsicht: setAnsicht,
        offen: aufgeklappt,
        onAufklappen: id => setAufgeklappt(bisher => new Set(bisher.has(id) ? [...bisher].filter(x => x !== id) : [...bisher, id])),
        aktionen: {
            ...aendern,
            ablegen: kette => {
                merkeNaechsteKarte(inhalt.current, kette.id, fokusOhneKarten)();
                aendern.ablegen(kette);
            },
            zurueckholen: async kette => {
                const weiter = merkeNaechsteKarte(inhalt.current, kette.id, fokusOhneKarten);
                weiter(await aendern.zurueckholen(kette) !== 'ok');
            },
            oeffnePdf: dok => { if (dok.pdfUrl) setVorschau({ url: dok.pdfUrl, title: dok.dokumentNummer || dok.dateiname }); },
            rechnungSuchen: kette => setDokumentSuche({ kette, startTyp: 'RECHNUNG' }),
            dokumentHinzufuegen: kette => setDokumentSuche({ kette, startTyp: null }),
            projektZuordnen: (kette, startId) => setZuordnung({ kette, startId }),
            // Nur mit der Gutschrift: Gesucht wird, was zu ihr passt, nicht zur ganzen Bestellung
            rechnungZurGutschriftSuchen: (kette, gutschrift) => setDokumentSuche({ kette: { ...kette, dokumente: [gutschrift] }, startTyp: 'RECHNUNG' }),
            neueVersionFestlegen: setNeueVersion,
            fassungEntscheiden: (kette, ...rest) => beantworte(kette, () => aendern.fassungEntscheiden(kette, ...rest)),
            fassungVergleichen: (kette, frage) => setVergleich({ kette, frage }),
            fassungRueckgaengig: (kette, ...rest) => beantworte(kette, () => aendern.fassungRueckgaengig(kette, ...rest)),
            gutschriftZuordnen: (kette, ...rest) => beantworte(kette, () => aendern.gutschriftZuordnen(kette, ...rest)),
            gutschriftAblehnen: (kette, ...rest) => beantworte(kette, () => aendern.gutschriftAblehnen(kette, ...rest)),
            hochgeladen: neuLaden,
        },
    };
    const sammelAblegen = async (ketten: DokumentenKette[], text: SammelText) => {
        await alleAblegen(ketten, text);
        // Mit den Karten ist auch der Knopf weg
        merkeNaechsteKarte(inhalt.current, '', fokusOhneKarten)();
    };
    const zuKurz = suchtext.trim().length > 0 && !suche;

    return (
        <div className="min-h-screen space-y-5 bg-slate-50 p-6">
            <div className="flex flex-col justify-between gap-4 lg:flex-row lg:items-end">
                <div>
                    <p className="text-sm font-semibold uppercase tracking-wide text-rose-600">Einkauf</p>
                    <h1 className="text-3xl font-bold text-slate-900">BESTELLUNGEN</h1>
                    <p className="mt-1 text-slate-500">Vorne steht, was noch zu tun ist: angefragt, bestellt, Rechnung zuordnen.</p>
                </div>
                <div className="flex flex-col gap-2 sm:flex-row sm:items-center lg:flex-1 lg:justify-end">
                    <div ref={suchzeile} className="relative sm:min-w-64 sm:max-w-sm sm:flex-1">
                        <SuchFeld wert={suchtext} onSuche={setSuchtext} beschriftung="Bestellungen durchsuchen" maxLaenge={SUCHE_MAX_LAENGE}
                            platzhalter="Lieferant, Nummer, Betrag, Datum …" />
                        {zuKurz && <p role="status" className="mt-1 text-xs text-slate-500 sm:absolute sm:left-0 sm:top-full">Bitte mindestens {SUCHE_MIN_LAENGE} Zeichen eingeben.</p>}
                    </div>
                    <BelegkostenKnopf stand={belegeStand} onGeaendert={neuLaden} />
                    <Button variant="outline" size="sm" disabled={offen.laedt} onClick={() => { setBelegeStand(s => s + 1); neuLaden(); }}>
                        <RefreshCw className={offen.laedt ? 'h-4 w-4 motion-safe:animate-spin' : 'h-4 w-4'} aria-hidden="true" />
                        Neu laden
                    </Button>
                </div>
            </div>

            <Reiter
                reiter={tabLeiste(offen.daten && gesamtJeGruppe(offen.daten, heute))}
                aktiv={suche ? null : tab}
                onWechsel={neu => { setTab(neu); setSuchtext(''); }}
                ariaLabel="Bestellstatus"
                idPrefix={ID_PREFIX}
            />
            {suche ? (
                <div ref={inhalt} role="region" aria-label="Suchergebnisse">
                    <SuchTreffer suche={suche} laufend={treffer} vergangene={vergangeneTreffer} umfeld={umfeld}
                        onBeenden={() => { setSuchtext(''); suchEingabe()?.focus(); }} />
                </div>
            ) : (
                <ReiterPanel idPrefix={ID_PREFIX} id={tab} ref={inhalt} className="space-y-4">
                    {tab === 'vergangene' ? (
                        <VergangeneListe liste={vergangene} filter={filter} onFilter={setFilter} umfeld={umfeld} />
                    ) : (
                        <>
                            <div className="flex flex-wrap items-center justify-between gap-3">
                                <div className="flex items-center gap-1 text-sm text-slate-500">
                                    <p>{OFFENE_TABS[tab].erklaerung}</p>
                                    {OFFENE_TABS[tab].info}
                                </div>
                                <AnsichtSchalter umfeld={umfeld} />
                            </div>
                            <OffeneListe key={tab} tab={tab} uebersicht={offen} umfeld={umfeld} sammelLaeuft={sammelLaeuft} onAlleAblegen={sammelAblegen} />
                        </>
                    )}
                </ReiterPanel>
            )}

            {vorschau && <DocumentPreviewModal doc={vorschau} onClose={() => setVorschau(null)} />}
            {dokumentSuche && (
                <DokumentSuchenDialog kette={dokumentSuche.kette} startTyp={dokumentSuche.startTyp} onClose={() => setDokumentSuche(null)}
                    onVerknuepft={() => { setDokumentSuche(null); neuLaden(); }} />
            )}
            {neueVersion && (
                <NeueVersionDialog kette={neueVersion} onClose={() => setNeueVersion(null)}
                    speichern={(neu, alt) => aendern.fassungEntscheiden(neueVersion, neu, alt, 'NEUE_VERSION')} />
            )}
            {vergleich && (
                <FassungsVergleich lieferantName={vergleich.kette.lieferantName} frage={vergleich.frage} onClose={() => setVergleich(null)}
                    entscheiden={antwort => beantworte(vergleich.kette, () => aendern.fassungEntscheiden(vergleich.kette, vergleich.frage.neu, vergleich.frage.alt, antwort))} />
            )}
            {zuordnung && (
                <KettenZuordnung kette={zuordnung.kette} startId={zuordnung.startId} onSchliessen={gespeichert => { setZuordnung(null); if (gespeichert) neuLaden(); }} />
            )}
        </div>
    );
}
