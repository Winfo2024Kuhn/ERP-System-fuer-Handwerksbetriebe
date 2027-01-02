import { useCallback, useLayoutEffect, useRef, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { useSearchParams } from 'react-router-dom';
import DocumentPreviewModal from '../components/DocumentPreviewModal';
import { Button } from '../components/ui/button';
import { Reiter, ReiterPanel } from '../components/ui/reiter';
import { SuchFeld } from '../components/ui/such-feld';
import { useToast } from '../components/ui/toast';
import { BelegeOhneBestellung } from '../features/bestellungen/belegkosten/BelegeOhneBestellung';
import { useBelegeOhneBestellung } from '../features/bestellungen/belegkosten/useBelegeOhneBestellung';
import { SUCHE_MAX_LAENGE, SUCHE_MIN_LAENGE, gesamtJeGruppe, wirksameSuche } from '../features/bestellungen/bestellungenNachladen';
import { istBestellTab, OFFENE_TABS, tabLeiste, type BestellTab } from '../features/bestellungen/bestellungenTabs';
import { DokumentSuchenDialog } from '../features/bestellungen/DokumentSuchenDialog';
import { AnsichtSchalter } from '../features/bestellungen/AnsichtSchalter';
import type { DokumentenKette, FassungsVorschlag } from '../features/bestellungen/ketteTypen';
import type { VorschlagsTyp } from '../features/bestellungen/kettenVorschlag';
import { KettenZuordnung } from '../features/bestellungen/KettenZuordnung';
import { OffeneListe } from '../features/bestellungen/OffeneListe';
import { RechnungHochladenFenster } from '../features/bestellungen/rechnungHochladen/RechnungHochladenFenster';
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
import { LieferungFenster } from '../features/bestellungen/wareneingang/nachweis/LieferungFenster';
import { useLieferungen, useWareneingangStand } from '../features/bestellungen/wareneingang/useLieferungen';
import { useOffeneLieferung } from '../features/bestellungen/wareneingang/useOffeneLieferung';
import type { LieferungsFilter } from '../features/bestellungen/wareneingang/wareneingangApi';
import { WareneingangReiter } from '../features/bestellungen/wareneingang/WareneingangReiter';

const ID_PREFIX = 'bestellungen';
const ALLE_LIEFERUNGEN: LieferungsFilter = { stand: '', suche: '' };

/** Einkauf → Bestellungen: vorne die offene Arbeit in Tabs, rechts Vergangenes, darüber eine Suche über alles. */
export default function BestellungenUebersicht() {
    const toast = useToast();
    const { heute, erneuere } = useHeute();
    const [adresse, setAdresse] = useSearchParams();
    const tabWunsch = adresse.get('tab');
    const tab: BestellTab = istBestellTab(tabWunsch) ? tabWunsch : 'bestellt';
    const [ansicht, setAnsicht] = useAnsicht();
    const [aufgeklappt, setAufgeklappt] = useState<ReadonlySet<string>>(new Set());
    const [suchtext, setSuchtext] = useState('');
    const [filter, setFilter] = useState<VergangeneFilter>(KEIN_FILTER);
    const [lieferFilter, setLieferFilter] = useState<LieferungsFilter>(ALLE_LIEFERUNGEN);
    const [vorschau, setVorschau] = useState<{ url: string; title: string } | null>(null);
    const [dokumentSuche, setDokumentSuche] = useState<{ kette: DokumentenKette; startTyp: VorschlagsTyp | null } | null>(null);
    /** Bestelldokument, zu dem eine Rechnung hochgeladen wird. Liegt hier: Die Karte verschwindet beim Neuladen, das Fenster nicht. */
    const [hochladenZu, setHochladenZu] = useState<number | null>(null);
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

    const wareneingang = useWareneingangStand(toast.error);
    const darfLieferungen = wareneingang.geprueft && !wareneingang.keinRecht;
    const zeigtLieferungen = suche === '' && tab === 'wareneingang';
    const lieferungen = useLieferungen(darfLieferungen && zeigtLieferungen, lieferFilter, toast.error);
    const lieferungsTreffer = useLieferungen(darfLieferungen && suche !== '', { ...ALLE_LIEFERUNGEN, suche }, toast.error);
    const lieferung = useOffeneLieferung();
    const belege = useBelegeOhneBestellung(suche !== '' || tab === 'zuordnen', suche, toast.error);

    const ladeAlles = () => {
        erneuere();
        offen.neuLaden();
        wareneingang.neuLaden();
        belege.neuLaden();
        if (suche) {
            treffer.neuLaden();
            vergangeneTreffer.aktualisiere();
            if (darfLieferungen) lieferungsTreffer.aktualisiere();
        }
        if (zeigtVergangene) vergangene.aktualisiere();
        if (zeigtLieferungen && darfLieferungen) lieferungen.aktualisiere();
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
            rechnungHochladen: setHochladenZu,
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
                    <p className="mt-1 text-slate-500">Vorne steht, was noch zu tun ist: angefragt, bestellt, angekommen, Kosten zuordnen.</p>
                </div>
                <div className="flex flex-col gap-2 sm:flex-row sm:items-center lg:flex-1 lg:justify-end">
                    <div ref={suchzeile} className="relative sm:min-w-64 sm:max-w-sm sm:flex-1">
                        <SuchFeld wert={suchtext} onSuche={setSuchtext} beschriftung="Bestellungen durchsuchen" maxLaenge={SUCHE_MAX_LAENGE}
                            platzhalter="Lieferant, Nummer, Betrag, Datum …" />
                        {zuKurz && <p role="status" className="mt-1 text-xs text-slate-500 sm:absolute sm:left-0 sm:top-full">Bitte mindestens {SUCHE_MIN_LAENGE} Zeichen eingeben.</p>}
                    </div>
                    <Button variant="outline" size="sm" disabled={offen.laedt} onClick={neuLaden}>
                        <RefreshCw className={offen.laedt ? 'h-4 w-4 motion-safe:animate-spin' : 'h-4 w-4'} aria-hidden="true" />
                        Neu laden
                    </Button>
                </div>
            </div>

            <Reiter
                reiter={tabLeiste(offen.daten && gesamtJeGruppe(offen.daten, heute), wareneingang.zuTun, belege.anzahl)}
                aktiv={suche ? null : tab}
                onWechsel={neu => { setAdresse({ tab: neu }, { replace: true }); setSuchtext(''); }}
                ariaLabel="Bestellstatus"
                idPrefix={ID_PREFIX}
            />
            {suche ? (
                <div ref={inhalt} role="region" aria-label="Suchergebnisse">
                    <SuchTreffer suche={suche} laufend={treffer} vergangene={vergangeneTreffer} umfeld={umfeld}
                        lieferungen={wareneingang.keinRecht ? null : lieferungsTreffer} onLieferung={lieferung.oeffne} belege={belege} onBelegZugeordnet={neuLaden}
                        onBeenden={() => { setSuchtext(''); suchEingabe()?.focus(); }} />
                </div>
            ) : (
                <ReiterPanel idPrefix={ID_PREFIX} id={tab} ref={inhalt} className="space-y-4">
                    {tab === 'vergangene' ? (
                        <VergangeneListe liste={vergangene} filter={filter} onFilter={setFilter} umfeld={umfeld} />
                    ) : tab === 'wareneingang' ? (
                        <WareneingangReiter liste={lieferungen} stand={wareneingang} filter={lieferFilter} onFilter={setLieferFilter} onOeffnen={lieferung.oeffne} />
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
                            {tab === 'zuordnen' && <BelegeOhneBestellung belege={belege} onGeaendert={neuLaden} />}
                        </>
                    )}
                </ReiterPanel>
            )}

            {lieferung.offen !== null && (
                <LieferungFenster key={lieferung.offen} id={lieferung.offen} onSchliessen={lieferung.schliesse}
                    onGeaendert={neu => { lieferungen.ersetze(neu); lieferungsTreffer.ersetze(neu); neuLaden(); }} />
            )}
            {vorschau && <DocumentPreviewModal doc={vorschau} onClose={() => setVorschau(null)} />}
            {dokumentSuche && (
                <DokumentSuchenDialog kette={dokumentSuche.kette} startTyp={dokumentSuche.startTyp} onClose={() => setDokumentSuche(null)}
                    onVerknuepft={() => { setDokumentSuche(null); neuLaden(); }} />
            )}
            {hochladenZu !== null && <RechnungHochladenFenster bestellDokumentId={hochladenZu} onClose={gespeichert => { setHochladenZu(null); if (gespeichert) neuLaden(); }} />}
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
