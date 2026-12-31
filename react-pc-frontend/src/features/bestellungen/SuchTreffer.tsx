import type { ReactNode } from 'react';
import { X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { ListenGeruest } from '../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../hooks/useNachladeListe';
import { ladeStand } from './bestellungenNachladen';
import { OFFENE_TABS, OFFENE_TAB_FOLGE } from './bestellungenTabs';
import { BelegeOhneBestellung } from './belegkosten/BelegeOhneBestellung';
import type { BelegeOhneBestellungStand } from './belegkosten/useBelegeOhneBestellung';
import { AnsichtSchalter } from './AnsichtSchalter';
import { BestellungenLaden, BestellungsAnsicht } from './BestellungsAnsicht';
import { ListeLeer, ListenFehler } from './ListenHinweise';
import type { BestellungsUmfeld } from './umfeld';
import type { DokumentenKette } from './ketteTypen';
import type { Uebersicht } from './useUebersicht';
import { useScrollAnker } from './useScrollAnker';
import { VergangeneKarten } from './VergangeneListe';
import { LieferungenListe } from './wareneingang/LieferungenListe';
import type { LieferungsZeile } from './wareneingang/wareneingangTypen';

function Abschnitt({ titel, anzahl, children }: { titel: string; anzahl: number | null; children: ReactNode }) {
    return (
        <section aria-label={titel} className="space-y-3">
            <h2 className="text-base font-semibold text-slate-900">{titel}{anzahl !== null && <span className="tabular-nums"> ({anzahl})</span>}</h2>
            {children}
        </section>
    );
}

interface Props {
    suche: string;
    laufend: Uebersicht;
    vergangene: NachladeListe<DokumentenKette>;
    /** `null`: Der Nutzer darf keine Lieferungen sehen. */
    lieferungen: NachladeListe<LieferungsZeile> | null;
    onLieferung: (id: number) => void;
    belege: BelegeOhneBestellungStand;
    onBelegZugeordnet: () => void;
    umfeld: BestellungsUmfeld;
    onBeenden: () => void;
}

/** Treffer über alle Bestellungen: oben die offene Arbeit mit ihrem Tab, darunter Lieferungen, Belege ohne Bestellung und Vergangenes. */
export function SuchTreffer({ suche, laufend, vergangene, lieferungen, onLieferung, belege, onBelegZugeordnet, umfeld, onBeenden }: Props) {
    const { daten } = laufend;
    const { listeRef, merke } = useScrollAnker(laufend.laedtMehr, daten);
    const staende = daten ? OFFENE_TAB_FOLGE.map(tab => ladeStand(daten, OFFENE_TABS[tab].gruppe, umfeld.heute)) : [];
    const gesamt = staende.reduce((summe, s) => summe + s.gesamt, 0);
    const karten = daten ? OFFENE_TAB_FOLGE.flatMap(ort => daten[OFFENE_TABS[ort].gruppe].map(kette => ({ kette, ort }))) : [];
    const vergangeneFertig = !vergangene.laedt && !vergangene.fehler;
    const keineLieferung = !lieferungen || (!lieferungen.laedt && !lieferungen.fehler && lieferungen.eintraege.length === 0);
    const keinBeleg = belege.keinRecht || (!belege.laedt && !belege.fehler && belege.eintraege.length === 0);
    const garNichts = daten !== null && gesamt === 0 && keineLieferung && keinBeleg && vergangeneFertig && vergangene.eintraege.length === 0;

    return (
        <div className="space-y-6">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <p className="min-w-0 break-words text-sm text-slate-600">Treffer für „{suche}“ in allen Bestellungen</p>
                <div className="flex flex-wrap items-center gap-3">
                    <Button size="sm" variant="outline" onClick={onBeenden}>
                        <X className="h-4 w-4" aria-hidden="true" />
                        Suche beenden
                    </Button>
                    <AnsichtSchalter umfeld={umfeld} />
                </div>
            </div>
            {garNichts ? (
                <ListeLeer titel={`Keine Bestellung passt zu „${suche}“.`} text="Du kannst nach Lieferant, Nummer, Betrag oder Datum suchen, bei Lieferungen auch nach Artikel und Charge." />
            ) : (
                <>
                    <Abschnitt titel="Laufend" anzahl={daten ? gesamt : null}>
                        {!daten ? (laufend.fehler ? <ListenFehler text={laufend.fehler} onNeuLaden={laufend.neuLaden} /> : <BestellungenLaden ansicht={umfeld.ansicht} />)
                            : karten.length === 0 ? <p className="text-sm text-slate-500">Keine laufende Bestellung passt.</p>
                                : (
                                    <div ref={listeRef} className="space-y-4 [overflow-anchor:none]">
                                        <BestellungsAnsicht {...umfeld} name="Laufende Treffer" eintraege={karten} mitFundort />
                                        <MehrLadenLeiste angezeigt={karten.length} gesamt={gesamt} laedtMehr={laufend.laedtMehr}
                                            hatMehr={laufend.kannMehr && staende.some(s => !s.vollstaendig)}
                                            onMehrLaden={() => { merke(); laufend.mehrLaden(); }} />
                                    </div>
                                )}
                    </Abschnitt>
                    {lieferungen && (
                        <Abschnitt titel="Lieferungen" anzahl={lieferungen.eintraege.length > 0 || (!lieferungen.laedt && !lieferungen.fehler) ? lieferungen.gesamt : null}>
                            {lieferungen.eintraege.length > 0 ? <LieferungenListe liste={lieferungen} onOeffnen={onLieferung} />
                                : lieferungen.laedt ? <ListenGeruest text="Lieferungen werden geladen" />
                                    : lieferungen.fehler ? <ListenFehler name="Lieferungen nicht geladen" text={lieferungen.fehler} onNeuLaden={lieferungen.neuLaden} />
                                        : <p className="text-sm text-slate-500">Keine Lieferung passt.</p>}
                        </Abschnitt>
                    )}
                    {!keinBeleg && <BelegeOhneBestellung belege={belege} onGeaendert={onBelegZugeordnet} />}
                    <Abschnitt titel="Vergangene" anzahl={vergangeneFertig || vergangene.eintraege.length > 0 ? vergangene.gesamt : null}>
                        {vergangene.eintraege.length > 0 ? <VergangeneKarten liste={vergangene} umfeld={umfeld} />
                            : vergangene.laedt ? <BestellungenLaden ansicht={umfeld.ansicht} />
                                : vergangene.fehler ? <ListenFehler text={vergangene.fehler} onNeuLaden={vergangene.neuLaden} />
                                    : <p className="text-sm text-slate-500">Keine vergangene Bestellung passt.</p>}
                    </Abschnitt>
                </>
            )}
        </div>
    );
}
