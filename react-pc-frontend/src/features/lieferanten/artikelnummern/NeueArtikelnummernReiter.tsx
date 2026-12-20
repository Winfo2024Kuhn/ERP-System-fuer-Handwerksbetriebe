import { useId, useState } from 'react';
import { CheckCircle2 } from 'lucide-react';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { ArtikelnummerZeile } from './ArtikelnummerZeile';
import { ArtikelWaehlenDialog } from './ArtikelWaehlenDialog';
import type { OffeneArtikelnummer } from './offeneArtikelnummern';
import type { OffeneArtikelnummernListe } from './useOffeneArtikelnummern';

const INFO_HINTERGRUND = 'Preise aus Rechnungen, Angeboten und Auftragsbestätigungen dieses Lieferanten werden automatisch übernommen – aber nur, wenn die Artikelnummer des Lieferanten bei einem deiner Artikel hinterlegt ist. Hier stehen Positionen, deren Nummer noch keinem Artikel zugeordnet ist, zum Beispiel weil der Lieferant seine Nummern geändert hat.';
const INFO_WIRKUNG = 'Beim Zuordnen merkt sich das Programm die neue Nummer am Artikel und übernimmt den Preis aus dem neuesten Beleg. Künftige Belege mit dieser Nummer aktualisieren den Preis dann von selbst. Ältere Belege überschreiben keinen neueren Preis. Passt die Einheit nicht (Stückpreis bei einem Artikel in Kilogramm), bleibt der Preis unverändert. „Ignorieren“ blendet die Nummer dauerhaft aus.';

function Platzhalter() {
    return (
        <div role="status" aria-label="Neue Artikelnummern werden geladen" className="rounded-lg border border-slate-200 bg-white divide-y divide-slate-100">
            {[0, 1, 2].map((i) => (
                <div key={i} className="px-4 py-4 space-y-2">
                    <div className="h-4 w-1/3 rounded bg-slate-100 motion-safe:animate-pulse" />
                    <div className="h-3 w-1/2 rounded bg-slate-100 motion-safe:animate-pulse" />
                </div>
            ))}
        </div>
    );
}

interface Props {
    liste: OffeneArtikelnummernListe;
}

/**
 * Reiter „Neue Artikelnummern“ des Lieferanten: Positionen aus seinen Belegen,
 * deren Nummer keinem eigenen Artikel zugeordnet ist. Zuordnen übernimmt den Preis.
 */
export function NeueArtikelnummernReiter({ liste }: Props) {
    const titelId = useId();
    const [auswahlFuer, setAuswahlFuer] = useState<OffeneArtikelnummer | null>(null);
    const { eintraege, gesamt, laedt, fehler, sendet } = liste;

    const ausAuswahlZuordnen = (artikelId: number) => {
        if (!auswahlFuer) return;
        void liste.zuordnen(auswahlFuer, artikelId).then((ok) => { if (ok) setAuswahlFuer(null); });
    };

    let inhalt;
    if (eintraege.length === 0 && laedt) {
        inhalt = <Platzhalter />;
    } else if (eintraege.length === 0 && fehler) {
        inhalt = (
            <div className="rounded-lg border border-slate-200 bg-white px-4 py-8 flex justify-center">
                <VerbindungsHinweis text={fehler} onErneut={liste.neuLaden} />
            </div>
        );
    } else if (eintraege.length === 0) {
        inhalt = (
            <p className="flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-4 py-6 text-sm text-slate-600">
                <CheckCircle2 className="w-4 h-4 text-emerald-600" aria-hidden="true" />
                Alle Artikelnummern sind zugeordnet.
            </p>
        );
    } else {
        inhalt = (
            <>
                <ul className="rounded-lg border border-slate-200 bg-white shadow-sm divide-y divide-slate-100">
                    {eintraege.map((eintrag) => (
                        <ArtikelnummerZeile
                            key={eintrag.externeArtikelnummer}
                            eintrag={eintrag}
                            sendet={sendet === eintrag.externeArtikelnummer}
                            onZuordnen={(artikelId) => void liste.zuordnen(eintrag, artikelId)}
                            onWaehlen={() => setAuswahlFuer(eintrag)}
                            onIgnorieren={() => void liste.ignorieren(eintrag)}
                        />
                    ))}
                </ul>
                <MehrLadenLeiste
                    className="mt-3"
                    angezeigt={eintraege.length}
                    gesamt={gesamt}
                    laedtMehr={liste.laedtMehr}
                    onMehrLaden={liste.mehrLaden}
                />
            </>
        );
    }

    return (
        <section aria-labelledby={titelId} className="space-y-4">
            <div>
                <div className="flex items-center gap-2">
                    <h2 id={titelId} className="text-lg font-semibold text-slate-900">Neue Artikelnummern zuordnen</h2>
                    <HintergrundInfo titel="Neue Artikelnummern" hintergrund={INFO_HINTERGRUND} wirkung={INFO_WIRKUNG} />
                </div>
                <p className="mt-1 text-sm text-slate-500">
                    Diese Positionen stehen in Belegen des Lieferanten, ihre Preise werden erst nach dem Zuordnen übernommen.
                </p>
            </div>
            {inhalt}
            <ArtikelWaehlenDialog
                offen={auswahlFuer !== null}
                nummer={auswahlFuer?.externeArtikelnummer ?? ''}
                sendet={auswahlFuer !== null && sendet === auswahlFuer.externeArtikelnummer}
                onSchliessen={() => setAuswahlFuer(null)}
                onWaehlen={(artikel) => ausAuswahlZuordnen(artikel.id)}
            />
        </section>
    );
}
