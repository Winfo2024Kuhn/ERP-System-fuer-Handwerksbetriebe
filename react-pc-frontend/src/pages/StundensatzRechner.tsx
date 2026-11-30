import { PageLayout } from '../components/layout/PageLayout';
import { Schrittleiste } from '../components/ui/schrittleiste';
import { Select } from '../components/ui/select-custom';
import { jahrOptionen } from '../features/bwa/bwaFormat';
import { UebernehmenAktion } from '../features/stundensatz/SchrittErgebnis';
import { SchrittInhalt } from '../features/stundensatz/SchrittInhalt';
import { StundensatzZusammenfassung } from '../features/stundensatz/StundensatzZusammenfassung';
import { SchrittFuss, StundensatzFehler, StundensatzLaden } from '../features/stundensatz/StundensatzZustaende';
import { SCHRITTE, type SchrittId } from '../features/stundensatz/schritte';
import { useStundensatzAdresse } from '../features/stundensatz/useStundensatzAdresse';
import { useStundensatzDaten } from '../features/stundensatz/useStundensatzDaten';

/**
 * Seite „Stundensatz ausrechnen“ (/stundensatz-rechner?jahr=&schritt=): setzt
 * Jahr, Schrittleiste, Schritt und Zusammenfassung zusammen. Teile und Logik
 * liegen in `features/stundensatz/`, die BWA-Bausteine in `features/bwa/`.
 */
export default function StundensatzRechner() {
    const { jahr, schritt, setJahr, setSchritt } = useStundensatzAdresse();
    const daten = useStundensatzDaten(jahr);
    const { ergebnis } = daten;
    const wechsle = (id: SchrittId) => { setSchritt(id); window.scrollTo?.({ top: 0 }); };

    return (
        <PageLayout
            ribbonCategory="Vorlagen & Stammdaten"
            title="Stundensatz ausrechnen"
            subtitle="Lohnkosten + laufende Kosten ÷ verkaufbare Stunden + Wagnis + Gewinn"
            actions={(
                <div className="flex items-center gap-2">
                    <span className="text-sm text-slate-700">Jahr</span>
                    <Select aria-label="Jahr" className="w-28" options={jahrOptionen(jahr)} value={String(jahr)} onChange={wert => setJahr(Number(wert))} />
                </div>
            )}
        >
            <Schrittleiste schritte={SCHRITTE} aktiv={schritt} onWaehle={id => wechsle(id as SchrittId)} beschriftung="Schritte zum Stundensatz" />
            {!ergebnis ? (
                daten.fehler && !daten.laedt
                    ? <StundensatzFehler meldung={daten.fehler} onErneut={daten.neuLaden} />
                    : <StundensatzLaden />
            ) : (
                <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_17rem]">
                    <div className="min-w-0 space-y-6">
                        <SchrittInhalt schritt={schritt} ergebnis={ergebnis} speichere={daten.speichere} neuLaden={daten.neuLaden} />
                        <SchrittFuss schritt={schritt} onWechsel={wechsle} abschluss={<UebernehmenAktion ergebnis={ergebnis} onUebernommen={daten.neuLaden} />} />
                    </div>
                    <aside aria-label="Zusammenfassung" className="lg:sticky lg:top-4">
                        <StundensatzZusammenfassung
                            ergebnis={ergebnis}
                            rechnet={daten.speichert || daten.laedt}
                            onSaetzeAnsehen={schritt === 'ergebnis' ? undefined : () => wechsle('ergebnis')}
                        />
                    </aside>
                </div>
            )}
        </PageLayout>
    );
}
