import { useState } from 'react';
import { Coins, Receipt, Sparkles } from 'lucide-react';
import { Card } from '../../../components/ui/card';
import { ListenGeruest, OeffnenZeile } from '../../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { StatusChip } from '../../../components/ui/status-chip';
import { useToast } from '../../../components/ui/toast';
import { ZuordnungModal } from '../../../components/ZuordnungModal';
import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import { ListenFehler } from '../ListenHinweise';
import { belegTitel, type OffenerBeleg } from './belegkostenApi';
import type { BelegeOhneBestellungStand } from './useBelegeOhneBestellung';

interface Props {
    belege: BelegeOhneBestellungStand;
    /** Ein Beleg wurde zugeordnet: die Seite neu laden. */
    onGeaendert: () => void;
}

/** Abschnitt „Belege ohne Bestellung“: Kassenbons und geprüfte Rechnungen, deren Kosten noch niemandem gehören. Klick ordnet zu. */
export function BelegeOhneBestellung({ belege, onGeaendert }: Props) {
    const toast = useToast();
    const [offen, setOffen] = useState<OffenerBeleg | null>(null);
    const { eintraege, gesamt, laedt, laedtMehr, fehler, keinRecht, neuLaden, mehrLaden } = belege;
    if (keinRecht) return null;
    const geladen = eintraege.length > 0 || (!laedt && !fehler);
    return (
        <section aria-label="Belege ohne Bestellung" className="space-y-3">
            <div>
                <h2 className="text-base font-semibold text-slate-900">Belege ohne Bestellung{geladen && ` (${gesamt})`}</h2>
                <p className="text-sm text-slate-600">Kassenbons und geprüfte Rechnungen, die noch zu keinem Projekt und keiner Kostenstelle gehören.</p>
            </div>
            {eintraege.length > 0 ? (
                <Card className="overflow-hidden">
                    <ul className="divide-y divide-slate-100" aria-busy={laedt}>
                        {eintraege.map((b) => <Zeile key={b.id} beleg={b} onOeffnen={() => setOffen(b)} />)}
                    </ul>
                    {gesamt > eintraege.length && <MehrLadenLeiste className="border-t border-slate-200 px-4 py-3" angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={mehrLaden} />}
                </Card>
            ) : laedt ? <ListenGeruest text="Belege werden geladen" />
                : fehler ? <ListenFehler name="Belege nicht geladen" text={fehler} onNeuLaden={neuLaden} />
                    : <p className="text-sm text-slate-600">Kein Beleg wartet auf die Zuordnung.</p>}
            {offen && (
                <ZuordnungModal belegId={offen.id} dokumentNummer={belegTitel(offen)} lieferantName={offen.lieferantName} pdfUrl={offen.pdfUrl} previewMimeType={offen.mimeType}
                    onClose={() => setOffen(null)} onSuccess={() => { toast.success('Kosten zugeordnet.'); onGeaendert(); }} />
            )}
        </section>
    );
}

function Zeile({ beleg: b, onOeffnen }: { beleg: OffenerBeleg; onOeffnen: () => void }) {
    const titel = b.lieferantName || b.beschreibung || belegTitel(b);
    const nummer = titel === belegTitel(b) ? null : belegTitel(b);
    // Wie im Zuordnungsfenster: Kosten zählen netto, wenn der Beleg es ausweist.
    const netto = b.betragNetto != null;
    return (
        <OeffnenZeile titel={titel} zweck="Kosten zuordnen" onOeffnen={onOeffnen} unterzeile={[nummer, formatDatum(b.belegDatum), titel === b.beschreibung ? null : b.beschreibung].filter(Boolean).join(' · ')}>
            {b.vorschlagKostenstelle && <span className="inline-flex items-center gap-1 text-sm text-rose-700"><Sparkles className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />Vorschlag: {b.vorschlagKostenstelle.bezeichnung}</span>}
            {b.bar ? <StatusChip art="neutral" symbol={Coins}>Bar bezahlt</StatusChip> : b.kassenbon && <StatusChip art="neutral" symbol={Receipt}>Kassenbon</StatusChip>}
            <span className="min-w-24 text-right"><span className="block font-semibold tabular-nums text-slate-900">{formatEur((netto ? b.betragNetto : b.betragBrutto) ?? 0)}</span><span className="block text-xs text-slate-600">{netto ? 'Netto' : 'Brutto'}</span></span>
        </OeffnenZeile>
    );
}
