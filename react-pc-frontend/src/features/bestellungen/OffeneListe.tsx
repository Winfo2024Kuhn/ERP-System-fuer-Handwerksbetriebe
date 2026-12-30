import { useMemo, useState } from 'react';
import { AlertCircle, ChevronDown, ChevronRight } from 'lucide-react';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import { teileNachAlter } from './bestellungenListe';
import { ladeStand } from './bestellungenNachladen';
import { MehrLadenInfo } from './bestellungenInfos';
import { OFFENE_TABS, type OffenerTab } from './bestellungenTabs';
import { BestellungenLaden, BestellungsAnsicht } from './BestellungsAnsicht';
import { ListeLeer, ListenFehler } from './ListenHinweise';
import type { BestellungsUmfeld } from './umfeld';
import type { DokumentenKette } from './ketteTypen';
import { SammelAblegen } from './SammelAblegen';
import type { SammelText } from './useBestellungsAktionen';
import { useScrollAnker } from './useScrollAnker';
import type { Uebersicht } from './useUebersicht';

/** „(n)“, wenn alles geladen ist, sonst „(n von m)“. */
const anzahlText = (geladen: number, gesamt: number) => (geladen >= gesamt ? `${geladen}` : `${geladen} von ${gesamt}`);

interface Props {
    tab: OffenerTab;
    uebersicht: Uebersicht;
    umfeld: BestellungsUmfeld;
    sammelLaeuft: boolean;
    onAlleAblegen: (ketten: DokumentenKette[], text: SammelText) => void;
}

/** Inhalt von „Angebote“, „Bestellt“ und „Rechnung zuordnen“: Karten, altes abgesetzt, „Mehr laden“. */
export function OffeneListe({ tab, uebersicht, umfeld, sammelLaeuft, onAlleAblegen }: Props) {
    const [aeltereOffen, setAeltereOffen] = useState(false);
    const { daten, laedt, laedtMehr, fehler, neuLaden } = uebersicht;
    const { listeRef, merke } = useScrollAnker(laedtMehr, daten);
    const angaben = OFFENE_TABS[tab];
    const ketten = daten?.[angaben.gruppe];
    const teile = useMemo(() => (tab === 'zuordnen' ? { aktuell: ketten ?? [], aelter: [] } : teileNachAlter(ketten ?? [], umfeld.heute)), [ketten, tab, umfeld.heute]);

    if (!daten || !ketten) return fehler ? <ListenFehler text={fehler} onNeuLaden={neuLaden} /> : <BestellungenLaden ansicht={umfeld.ansicht} />;

    const stand = ladeStand(daten, angaben.gruppe, umfeld.heute);
    if (ketten.length === 0) {
        if (stand.gesamt === 0) return <ListeLeer titel={angaben.leer} />;
        // Alles Geladene ist abgelegt, der Server hat aber noch mehr: Das Neuladen bringt den Rest
        if (fehler) return <ListenFehler text={fehler} onNeuLaden={neuLaden} />;
        if (laedt) return <BestellungenLaden ansicht={umfeld.ansicht} />;
    }
    const altGesamt = stand.alt?.gesamt ?? 0;
    const zeige = (liste: DokumentenKette[], name: string) => <BestellungsAnsicht {...umfeld} name={name} eintraege={liste.map(kette => ({ kette, ort: tab }))} />;
    const sammel = (art: 'angebote' | 'bestellungen') => (
        <SammelAblegen art={art} geladen={teile.aelter.length} gesamt={altGesamt} laeuft={sammelLaeuft} onAblegen={text => onAlleAblegen(teile.aelter, text)} />
    );
    const Pfeil = aeltereOffen ? ChevronDown : ChevronRight;

    return (
        <div ref={listeRef} className="space-y-6 [overflow-anchor:none]">
            {tab === 'bestellt' && teile.aelter.length > 0 && (
                <section aria-label="Seit über 2 Monaten keine Rechnung" className="space-y-3">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                        <h2 className="flex items-center gap-2 text-sm font-semibold text-amber-800">
                            <AlertCircle className="h-4 w-4" aria-hidden="true" />
                            Seit über 2 Monaten keine Rechnung ({anzahlText(teile.aelter.length, altGesamt)})
                        </h2>
                        {sammel('bestellungen')}
                    </div>
                    {zeige(teile.aelter, 'Seit über 2 Monaten keine Rechnung')}
                </section>
            )}
            {teile.aktuell.length > 0 ? (
                <section aria-label={tab === 'bestellt' ? 'Aktuelle Bestellungen' : angaben.label} className="space-y-3">
                    {tab === 'bestellt' && teile.aelter.length > 0 && (
                        <h2 className="text-sm font-semibold text-slate-700">Aktuell ({anzahlText(teile.aktuell.length, stand.gesamt - altGesamt)})</h2>
                    )}
                    {zeige(teile.aktuell, angaben.label)}
                </section>
            ) : tab === 'angebote' && <p className="text-sm text-slate-500">Keine neueren Angebote.</p>}
            {tab === 'angebote' && teile.aelter.length > 0 && (
                <section aria-label="Ältere Angebote" className="rounded-lg border border-slate-200 bg-white">
                    <div className="flex flex-wrap items-center justify-between gap-3 p-2 pr-3">
                        <button
                            type="button"
                            aria-expanded={aeltereOffen}
                            aria-controls="aeltere-angebote"
                            onClick={() => setAeltereOffen(v => !v)}
                            className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                        >
                            <Pfeil className="h-4 w-4" aria-hidden="true" />
                            Ältere Angebote ohne Bestellung ({anzahlText(teile.aelter.length, altGesamt)})
                        </button>
                        {sammel('angebote')}
                    </div>
                    {aeltereOffen && <div id="aeltere-angebote" className="border-t border-slate-100 p-4">{zeige(teile.aelter, 'Ältere Angebote')}</div>}
                </section>
            )}
            {!stand.vollstaendig && (
                <div className="flex items-center gap-1">
                    <MehrLadenLeiste className="flex-1" angezeigt={stand.geladen} gesamt={stand.gesamt} laedtMehr={laedtMehr} hatMehr={uebersicht.kannMehr}
                        onMehrLaden={() => { merke(); uebersicht.mehrLaden(); }} />
                    <MehrLadenInfo />
                </div>
            )}
        </div>
    );
}
