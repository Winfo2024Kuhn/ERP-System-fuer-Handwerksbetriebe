import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Banknote, ShoppingCart } from 'lucide-react';
import { KasseAnleitungDialog } from '../components/kasse/KasseAnleitungDialog';
import { KasseEinstellungenDialog } from '../components/kasse/KasseEinstellungenDialog';
import { PageLayout } from '../components/layout/PageLayout';
import { Button } from '../components/ui/button';
import { KeinRechtKarte } from '../components/ui/kein-recht-karte';
import { MonatsExportDialog } from '../features/belege/MonatsExportDialog';
import { OffenerBeleg } from '../features/belege/OffenerBeleg';
import { useBuchhaltungStammdaten } from '../features/belege/useBuchhaltungStammdaten';
import { useSeitenAdresse } from '../features/belege/useSeitenAdresse';
import { WasStehtWoInfo } from '../features/belege/WasStehtWoInfo';
import { abschlussMonat } from '../features/kasse/abschluss/abschluss';
import { AbschlussDialog } from '../features/kasse/abschluss/AbschlussDialog';
import { AusgabeDialog } from '../features/kasse/buchen/AusgabeDialog';
import { EinnahmeDialog } from '../features/kasse/buchen/EinnahmeDialog';
import { GeldbewegungDialog } from '../features/kasse/buchen/GeldbewegungDialog';
import { GehaltDialog } from '../features/kasse/gehalt/GehaltDialog';
import { KassenbuchKarte } from '../features/kasse/KassenbuchKarte';
import { KasseHinweise } from '../features/kasse/KasseHinweise';
import { KasseKennzahlen } from '../features/kasse/KasseKennzahlen';
import type { FaelligesGehalt } from '../features/kasse/kasseTypen';
import { monatAus } from '../features/kasse/monat';
import { useKasse } from '../features/kasse/useKasse';
import { WeitereMenue, type WeitereWahl } from '../features/kasse/WeitereMenue';
import { ZaehlDialog } from '../features/kasse/zaehlen/ZaehlDialog';
import { heuteIso } from '../lib/datum';

type Fenster = WeitereWahl | 'AUSGABE' | 'EINNAHME' | 'ZAEHLEN';

const GEMERKT = ['monat', 'suche'] as const;

/** Seite „Kasse“: nur Bargeld. Monat, Suche, offener Beleg und Abschluss stehen in der Adresse. */
export default function KasseSeite() {
    const navigate = useNavigate();
    const adresse = useSeitenAdresse('kasse', GEMERKT);
    const { wert, setze, schliesse } = adresse;
    const monat = monatAus(wert('monat'), heuteIso());
    const kasse = useKasse(monat);
    const stammdaten = useBuchhaltungStammdaten();
    const [fenster, setFenster] = useState<Fenster | null>(null);
    const [gehalt, setGehalt] = useState<FaelligesGehalt | null>(null);

    const { uebersicht, kassenbuch, neuLaden } = kasse;
    const zu = () => setFenster(null);
    const fertig = () => { setFenster(null); neuLaden(); };
    const zuBelegen = () => navigate('/belege');
    const gehaltOeffnen = () => setGehalt(uebersicht?.ehegattengehalt ?? null);
    // Prüfen und Gehalt gehen vom Abschluss aus auf; er kommt danach frisch gerechnet zurück.
    const imAbschluss = wert('abschluss') !== null;

    const aktionen = (
        <div className="flex flex-wrap gap-2 max-sm:w-full">
            <Button type="button" className="max-sm:min-h-11 max-sm:w-full" onClick={() => setFenster('AUSGABE')}><ShoppingCart className="h-4 w-4" aria-hidden="true" />Geld ausgegeben</Button>
            <Button type="button" variant="outline" className="max-sm:min-h-11 max-sm:flex-1" onClick={() => setFenster('EINNAHME')}><Banknote className="h-4 w-4" aria-hidden="true" />Geld eingenommen</Button>
            <WeitereMenue onWaehle={setFenster} />
        </div>
    );

    return (
        <PageLayout ribbonCategory="Buchhaltung" title="Kasse" subtitle="Dein Bargeld: was drin ist, was reinkam und was rausging." titelInfo={<WasStehtWoInfo />} actions={kasse.keinRecht ? undefined : aktionen}>
            {kasse.keinRecht ? <KeinRechtKarte wofuer="die Kasse" /> : (
                <>
                    <KasseKennzahlen uebersicht={uebersicht} kassenbuch={kassenbuch} monat={monat} veraltet={kasse.veraltet} />
                    <KasseHinweise uebersicht={uebersicht} onPruefen={() => setze({ pruefen: 'bar' })} onGehalt={gehaltOeffnen} />
                    <KassenbuchKarte monat={monat} suche={wert('suche') ?? ''} kassenbuch={kassenbuch} veraltet={kasse.veraltet} fehler={kasse.fehler} onNeuLaden={neuLaden}
                        onMonat={(neu) => setze({ monat: neu })} onSuche={(suche) => setze({ suche }, { ersetzen: true })} onOeffne={(belegId) => setze({ belegId })}
                        onZaehlen={() => setFenster('ZAEHLEN')} onAbschluss={() => setze({ abschluss: 1 })} />
                    <OffenerBeleg seite="KASSE" adresse={adresse} stammdaten={stammdaten} fertigKnopf={imAbschluss ? 'Weiter mit dem Abschluss' : undefined} onGeaendert={neuLaden} />
                </>
            )}

            {imAbschluss && !wert('pruefen') && !wert('belegId') && !gehalt && uebersicht && kassenbuch && (
                <AbschlussDialog monat={abschlussMonat(kassenbuch.letzterAbschluss, heuteIso()).monat} uebersicht={uebersicht} onClose={() => schliesse('abschluss')} onGeaendert={neuLaden}
                    onPruefen={(pruefen) => setze({ pruefen })} onGehalt={gehaltOeffnen} onZuBelegen={zuBelegen} />
            )}
            {gehalt && <GehaltDialog gehalt={gehalt} onClose={() => setGehalt(null)} onGeaendert={neuLaden} />}

            {fenster === 'AUSGABE' ? <AusgabeDialog sachkonten={stammdaten.sachkonten} onClose={zu} onGebucht={fertig} onZuBelegen={zuBelegen} />
            : fenster === 'EINNAHME' ? <EinnahmeDialog sachkonten={stammdaten.sachkonten} onClose={zu} onGebucht={fertig} />
            : fenster === 'ZAEHLEN' ? <ZaehlDialog onClose={zu} onGespeichert={fertig} />
            : fenster === 'EXPORT' ? <MonatsExportDialog offen onClose={zu} />
            : fenster === 'EINSTELLUNGEN' ? <KasseEinstellungenDialog sachkonten={stammdaten.sachkonten} onClose={zu} onSaved={fertig} />
            : fenster === 'ANLEITUNG' ? <KasseAnleitungDialog onClose={zu} />
            : fenster && <GeldbewegungDialog art={fenster} onClose={zu} onGebucht={fertig} />}
        </PageLayout>
    );
}
