import { useCallback, useEffect, useState } from 'react';
import { PageLayout } from '../components/layout/PageLayout';
import { ThemenRahmen } from '../components/themen/ThemenRahmen';
import { UngespeichertBereich } from '../components/themen/UngespeichertBereich';
import { useUngespeichertWache } from '../components/themen/useUngespeichert';
import { VerbindungsHinweis } from '../components/ui/lade-anzeige';
import { Reiter, ReiterPanel } from '../components/ui/reiter';
import { FirmendatenReiter } from '../features/firma/firmendaten/FirmendatenReiter';
import { firmaStand } from '../features/firma/firmaStand';
import { FIRMA_REITER, FIRMA_THEMEN, schreibeFirmaAdresse, themaZuFeld, type FirmaThema } from '../features/firma/firmaThemen';
import { LohnStammdatenReiter } from '../features/firma/lohn/LohnStammdatenReiter';
import { useLohnStammdaten } from '../features/firma/lohn/useLohnStammdaten';
import { OrganigrammReiter } from '../features/firma/organigramm/OrganigrammReiter';
import { SteuerberaterDialog } from '../features/firma/SteuerberaterDialog';
import { SteuerberaterReiter } from '../features/firma/SteuerberaterReiter';
import { SteuerpruefungReiter } from '../features/firma/steuerpruefung/SteuerpruefungReiter';
import { UnfallversicherungReiter } from '../features/firma/UnfallversicherungReiter';
import { useFirmaDaten } from '../features/firma/useFirmaDaten';
import { useFirmaOrt } from '../features/firma/useFirmaOrt';
import { useFirmenLogo } from '../features/firma/useFirmenLogo';
import { useSteuerberaterKontakte } from '../features/firma/useSteuerberaterKontakte';
import { useSteuerberaterUnterlagen } from '../features/firma/useSteuerberaterUnterlagen';

/** Seite „Firma“ (/firma): Reiter oben, links die Themen des Reiters, rechts genau ein Thema. */
export default function FirmaEditor() {
    const wache = useUngespeichertWache();
    const { ort, wechsle, oeffne } = useFirmaOrt(wache);
    const { reiter, thema } = ort;
    const [loading, setLoading] = useState(true);

    const daten = useFirmaDaten();
    const kontakte = useSteuerberaterKontakte();
    const unterlagen = useSteuerberaterUnterlagen(reiter === 'steuerberater', ort.reiter === 'steuerberater' ? ort.thema : 'kontakte');
    const lohn = useLohnStammdaten(reiter === 'lohn-stammdaten');
    const { firma, gespeichert } = daten;
    const logo = useFirmenLogo(firma?.logoDateiname, daten.logoGeaendert);

    const { ladeFirma, ladeGewerke } = daten;
    const ladeSteuerberater = kontakte.laden;
    const ladeJahre = unterlagen.ladeJahre;
    const ladeAlles = useCallback(
        () => Promise.all([ladeFirma(), ladeSteuerberater(), ladeJahre(), ladeGewerke()]).finally(() => setLoading(false)),
        [ladeFirma, ladeSteuerberater, ladeJahre, ladeGewerke],
    );
    // Der Ladezustand startet mit true; er endet, wenn alle Grunddaten da sind.
    useEffect(() => { void ladeAlles(); }, [ladeAlles]);

    // Steht das falsch ausgefüllte Feld in einem anderen Thema, geht dieses auf.
    const speichern = () => daten.speichern(feld => oeffne(themaZuFeld(feld)));

    const stand: Partial<Record<FirmaThema, string>> = {
        ...(gespeichert && firmaStand(gespeichert)),
        ...(gespeichert && { gewerk: gespeichert.gewerkName || 'Noch kein Gewerk gewählt' }),
        ...(reiter === 'lohn-stammdaten' && lohn.stand),
    };

    const inhalt = () => {
        if (loading) return <LadeGeruest />;
        if (ort.reiter === 'lohn-stammdaten') return <LohnStammdatenReiter thema={ort.thema} lohn={lohn} />;
        if (ort.reiter === 'steuerberater') return <SteuerberaterReiter thema={ort.thema} kontakte={kontakte} unterlagen={unterlagen} />;
        if (ort.reiter === 'steuerpruefung') return <SteuerpruefungReiter thema={ort.thema} />;
        if (ort.reiter === 'organigramm') return <OrganigrammReiter thema={ort.thema} />;
        if (!firma) {
            return (
                <div className="flex justify-center rounded-lg border border-slate-200 bg-white py-16">
                    <VerbindungsHinweis text="Ohne die Firmendaten gibt es hier nichts zu bearbeiten." onErneut={() => { setLoading(true); void ladeAlles(); }} />
                </div>
            );
        }
        const entwurf = { firma, aendern: daten.aendern, ungespeichert: daten.ungespeichert, speichert: daten.speichert, verwerfen: daten.verwerfen };
        if (ort.reiter === 'unfallversicherung') {
            return <UnfallversicherungReiter thema={ort.thema} entwurf={entwurf} gewerke={daten.gewerke} onSpeichern={speichern} />;
        }
        return <FirmendatenReiter thema={ort.thema} entwurf={{ ...entwurf, onSpeichern: () => void speichern() }} logo={logo} />;
    };

    const reiterName = FIRMA_REITER.find(r => r.id === reiter)!.label;
    return (
        <PageLayout kompakt ribbonCategory="Vorlagen & Stammdaten" title="Firmeninformationen" subtitle="Stammdaten deines Betriebs, Steuerberater, Steuerprüfung und Organigramm">
            <UngespeichertBereich wache={wache}>
                <Reiter
                    reiter={FIRMA_REITER.map(r => (r.id === 'steuerberater' && !loading ? { ...r, anzahl: kontakte.steuerberater.length } : r))}
                    aktiv={reiter}
                    onWechsel={r => wechsle(r)}
                    ariaLabel="Bereiche der Firma"
                    idPrefix="firma"
                />
                <ReiterPanel idPrefix="firma" id={reiter}>
                    <ThemenRahmen
                        gruppen={[{ eintraege: FIRMA_THEMEN[reiter].map(t => ({ ...t, stand: stand[t.id] })) }]}
                        aktiv={thema}
                        onWechsel={id => void wechsle(reiter, id as FirmaThema)}
                        hrefFuer={id => `/firma?${schreibeFirmaAdresse(new URLSearchParams(), reiter, id as FirmaThema).toString()}`}
                        ariaLabel={`Themen: ${reiterName}`}
                    >
                        {inhalt()}
                    </ThemenRahmen>
                </ReiterPanel>
            </UngespeichertBereich>
            <SteuerberaterDialog kontakte={kontakte} />
        </PageLayout>
    );
}

function LadeGeruest() {
    return (
        <div role="status" aria-label="Firmendaten werden geladen" className="space-y-5 rounded-lg border border-slate-200 bg-white p-6">
            <div className="h-6 w-48 rounded bg-slate-200 motion-safe:animate-pulse" />
            <div className="grid gap-5 md:grid-cols-2">
                {[0, 1, 2, 3, 4, 5].map(i => <div key={i} className="h-10 rounded bg-slate-100 motion-safe:animate-pulse" />)}
            </div>
        </div>
    );
}
