import { useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { ListChecks, Loader2, Receipt, Upload } from 'lucide-react';
import { PageLayout } from '../components/layout/PageLayout';
import { Button } from '../components/ui/button';
import { Reiter, ReiterPanel, type ReiterEintrag } from '../components/ui/reiter';
import { KassenbonAblage } from '../features/belege/KassenbonAblage';
import { NochZuPruefen } from '../features/belege/NochZuPruefen';
import { OffenerBeleg } from '../features/belege/OffenerBeleg';
import { SteuerberaterKnopf } from '../features/belege/SteuerberaterKnopf';
import { useBelegHochladen } from '../features/belege/useBelegHochladen';
import { useBelegListe } from '../features/belege/useBelegListe';
import { useBuchhaltungStammdaten } from '../features/belege/useBuchhaltungStammdaten';
import { useEingangAnzahl } from '../features/belege/useEingangAnzahl';
import { useSeitenAdresse } from '../features/belege/useSeitenAdresse';
import { WasStehtWoInfo } from '../features/belege/WasStehtWoInfo';

type BelegReiter = 'offen' | 'kassenbons';

const REITER_ID = 'belege';
const GEMERKT = ['reiter', 'suche'] as const;

/** Seite „Belege“: Gescanntes prüfen und Kassenbons aufheben, die nicht bar bezahlt sind. */
export default function BelegeSeite() {
    const navigate = useNavigate();
    const adresse = useSeitenAdresse('belege', GEMERKT);
    const { wert, setze } = adresse;
    const reiter: BelegReiter = wert('reiter') === 'kassenbons' ? 'kassenbons' : 'offen';
    const suche = wert('suche') ?? '';
    const fensterOffen = wert('belegId') !== null || wert('pruefen') !== null;

    const { anzahl, neuLaden: zahlenNeu } = useEingangAnzahl();
    const rechnungen = useBelegListe(reiter === 'offen' ? 'rechnungen' : null, '', fensterOffen);
    const bons = useBelegListe(reiter === 'offen' ? 'bons' : null, '', fensterOffen);
    const kassenbons = useBelegListe(reiter === 'kassenbons' ? 'kassenbons' : null, suche, fensterOffen);
    const stammdaten = useBuchhaltungStammdaten();

    const { neuLaden: rechnungenNeu } = rechnungen;
    const { neuLaden: bonsNeu } = bons;
    const { neuLaden: kassenbonsNeu } = kassenbons;
    const neuLaden = useCallback(() => { zahlenNeu(); rechnungenNeu(); bonsNeu(); kassenbonsNeu(); }, [zahlenNeu, rechnungenNeu, bonsNeu, kassenbonsNeu]);
    const { dateiFeld, laedtHoch, waehleDatei, beiDatei } = useBelegHochladen(neuLaden);

    const offen = (anzahl?.rechnungen ?? 0) + (anzahl?.bons ?? 0);
    const eintraege: ReiterEintrag<BelegReiter>[] = [
        { id: 'offen', label: 'Noch zu prüfen', icon: <ListChecks className="h-4 w-4" aria-hidden="true" />, anzahl: offen || undefined },
        { id: 'kassenbons', label: 'Kassenbons', icon: <Receipt className="h-4 w-4" aria-hidden="true" /> },
    ];

    return (
        <PageLayout ribbonCategory="Buchhaltung" title="Belege" subtitle="Gescanntes prüfen und Kassenbons aufheben, die mit Karte bezahlt sind." titelInfo={<WasStehtWoInfo />}
            actions={
                <div className="flex flex-wrap gap-2 max-sm:w-full">
                    <SteuerberaterKnopf className="max-sm:min-h-11 max-sm:flex-1" />
                    <input ref={dateiFeld} type="file" accept="image/*,application/pdf" aria-label="Beleg hochladen" onChange={beiDatei} className="hidden" />
                    <Button type="button" variant="outline" className="max-sm:min-h-11 max-sm:flex-1" onClick={waehleDatei} disabled={laedtHoch}>
                        {laedtHoch ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <Upload className="h-4 w-4" aria-hidden="true" />}
                        Beleg hochladen
                    </Button>
                </div>
            }>
            <Reiter reiter={eintraege} aktiv={reiter} onWechsel={(id) => setze({ reiter: id === 'offen' ? null : id })} ariaLabel="Bereiche der Belege" idPrefix={REITER_ID} />
            <ReiterPanel idPrefix={REITER_ID} id={reiter}>
                {reiter === 'offen'
                    ? <NochZuPruefen anzahl={anzahl} rechnungen={rechnungen} bons={bons} onNeuLaden={neuLaden} onStart={() => setze({ pruefen: 'belege' })}
                        onOeffne={(beleg) => setze({ belegId: beleg.id, pruefen: 'belege' })} onZurKasse={() => navigate('/kasse?pruefen=bar')} />
                    : <KassenbonAblage liste={kassenbons} suche={suche} onSuche={(text) => setze({ suche: text }, { ersetzen: true })} onOeffne={(beleg) => setze({ belegId: beleg.id })} onNeuLaden={neuLaden} />}
            </ReiterPanel>
            <OffenerBeleg seite="BELEGE" adresse={adresse} stammdaten={stammdaten} onGeaendert={neuLaden} />
        </PageLayout>
    );
}
