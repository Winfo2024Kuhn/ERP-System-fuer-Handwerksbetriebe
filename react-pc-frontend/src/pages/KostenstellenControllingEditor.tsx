import { useMemo } from 'react';
import { Plus } from 'lucide-react';
import { Button } from '../components/ui/button';
import { PageLayout } from '../components/layout/PageLayout';
import { GeloeschteKostenstellen } from '../components/firma/GeloeschteKostenstellen';
import { useToast } from '../components/ui/toast';
import { KostenstelleDialog } from '../features/kostenstellen/KostenstelleDialog';
import { KostenstellenFilterLeiste } from '../features/kostenstellen/KostenstellenFilterLeiste';
import { KostenstellenKennzahlen } from '../features/kostenstellen/KostenstellenKennzahlen';
import { KostenstellenListe } from '../features/kostenstellen/KostenstellenListe';
import { artZaehler, filtereNachArt, filtereNachSuche, sortiere, summiere } from '../features/kostenstellen/uebersichtLogik';
import { useDarfKostenstellenVerwalten } from '../features/kostenstellen/useDarfKostenstellenVerwalten';
import { useKostenstelleDialog } from '../features/kostenstellen/useKostenstelleDialog';
import { useUebersichtAdresse } from '../features/kostenstellen/useKostenstellenAdresse';
import { useKostenstellenAktionen } from '../features/kostenstellen/useKostenstellenAktionen';
import { useGeloeschteKostenstellen, useKostenstellenAuswertung } from '../features/kostenstellen/useKostenstellenAuswertung';

/** Seite „Kostenstellen“: setzt Filter, Kennzahlen, Kacheln und Dialoge zusammen. Teile und Logik: `features/kostenstellen/`. */
export default function KostenstellenControllingEditor() {
    const toast = useToast();
    const darfVerwalten = useDarfKostenstellenVerwalten();
    const { filter, setze, jahrHeute } = useUebersichtAdresse();
    const auswertung = useKostenstellenAuswertung(filter.jahr, filter.monat, toast.error);
    const geloeschte = useGeloeschteKostenstellen(darfVerwalten, toast.error);

    const neuLaden = () => {
        auswertung.neuLaden();
        geloeschte.neuLaden();
    };
    const dialog = useKostenstelleDialog(neuLaden);
    const aktionen = useKostenstellenAktionen(neuLaden);

    const { kostenstellen } = auswertung;
    const ansicht = useMemo(() => {
        const gefunden = filtereNachSuche(kostenstellen, filter.suche);
        const angezeigt = sortiere(filtereNachArt(gefunden, filter.art), filter.sortierung);
        return { arten: artZaehler(gefunden), angezeigt, summen: summiere(angezeigt), gesamtKosten: summiere(kostenstellen).summe };
    }, [kostenstellen, filter.suche, filter.art, filter.sortierung]);

    const oeffneNeu = () => dialog.oeffneNeu(kostenstellen.length + 1);
    const fertigGeladen = !auswertung.zeigtPlatzhalter && !auswertung.fehler;

    return (
        <PageLayout
            ribbonCategory="Finanzen & Controlling"
            title="KOSTENSTELLEN"
            subtitle="Kosten aus Lieferantenrechnungen und Belegen je Kostenstelle, mit Vergleich zum Vorjahr"
            actions={darfVerwalten && (
                <>
                    {fertigGeladen && kostenstellen.length === 0 && (
                        <Button variant="outline" onClick={aktionen.standardAnlegen} disabled={aktionen.legtStandardAn}>
                            Neue Standard-Kostenstellen
                        </Button>
                    )}
                    <Button onClick={oeffneNeu}>
                        <Plus className="h-4 w-4" aria-hidden="true" />
                        Neue Kostenstelle
                    </Button>
                </>
            )}
        >
            <KostenstellenFilterLeiste filter={filter} jahrHeute={jahrHeute} arten={ansicht.arten} onFilter={setze} />
            <KostenstellenKennzahlen
                jahr={filter.jahr}
                monat={filter.monat}
                summe={ansicht.summen.summe}
                vorjahr={ansicht.summen.vorjahr}
                anzahl={ansicht.angezeigt.length}
                anzahlGesamt={kostenstellen.length}
                laedt={!fertigGeladen}
            />
            <KostenstellenListe
                kostenstellen={ansicht.angezeigt}
                hatKostenstellen={kostenstellen.length > 0}
                gesamtKosten={ansicht.gesamtKosten}
                zeitraum={{ jahr: filter.jahr, monat: filter.monat }}
                jahrHeute={jahrHeute}
                suche={filter.suche}
                laedt={auswertung.zeigtPlatzhalter}
                fehler={auswertung.fehler}
                onErneut={auswertung.neuLaden}
                onFilterZuruecksetzen={() => setze({ suche: '', art: 'ALLE' })}
                onNeu={darfVerwalten ? oeffneNeu : undefined}
                onBearbeiten={darfVerwalten ? dialog.oeffneBearbeiten : undefined}
                onLoeschen={darfVerwalten ? ks => { void aktionen.loeschen(ks); } : undefined}
            />
            {darfVerwalten && (
                <GeloeschteKostenstellen
                    kostenstellen={geloeschte.geloeschte}
                    wiederherstellendeId={aktionen.wiederherstellendeId}
                    onWiederherstellen={aktionen.wiederherstellen}
                />
            )}
            <KostenstelleDialog dialog={dialog} />
        </PageLayout>
    );
}
