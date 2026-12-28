import { useState } from 'react';
import type { MouseEvent } from 'react';
import { useAuth } from '../auth/AuthContext';
import { ZeitkontoKorrekturenModal } from '../components/ZeitkontoKorrekturenModal';
import { useMonatsabschlussBerechtigung } from '../features/monatsabschluss/useMonatsabschlussBerechtigung';
import { DayEditorModal } from '../features/zeitkalender/DayEditorModal';
import { JahresUebersicht } from '../features/zeitkalender/JahresUebersicht';
import { MonatFestgeschriebenDialog } from '../features/zeitkalender/MonatFestgeschriebenDialog';
import { MonatsabschlussKasten } from '../features/zeitkalender/MonatsabschlussKasten';
import { MonatsRaster } from '../features/zeitkalender/MonatsRaster';
import { MonatsUebersicht } from '../features/zeitkalender/MonatsUebersicht';
import { RechtsklickMenue } from '../features/zeitkalender/RechtsklickMenue';
import { ZeitkalenderKopf } from '../features/zeitkalender/ZeitkalenderKopf';
import { ZeitkalenderSteuerung } from '../features/zeitkalender/ZeitkalenderSteuerung';
import type { KalenderTag } from '../features/zeitkalender/kalenderTypen';
import { tagSperre } from '../features/zeitkalender/tagSperre';
import { useBuchungsListen } from '../features/zeitkalender/useBuchungsListen';
import { useKalenderAuswahl } from '../features/zeitkalender/useKalenderAuswahl';
import { useMonatsabschlussStand } from '../features/zeitkalender/useMonatsabschlussStand';
import { useMonatsabschlussZuruecksetzen } from '../features/zeitkalender/useMonatsabschlussZuruecksetzen';
import { useMonatsKalender } from '../features/zeitkalender/useMonatsKalender';
import { useRechtsklickMenue } from '../features/zeitkalender/useRechtsklickMenue';
import { useTagAusLink } from '../features/zeitkalender/useTagAusLink';
import { useTageAuswahl } from '../features/zeitkalender/useTageAuswahl';
import { useTagesansicht } from '../features/zeitkalender/useTagesansicht';
import { useZeitkorrekturRegel } from '../features/zeitkalender/useZeitkorrekturRegel';

/** Zeitkalender: Stunden eines Mitarbeiters im Monat ansehen, Tage öffnen und bearbeiten. Setzt nur zusammen. */
export default function ZeiterfassungKalender() {
    const { isAdmin } = useAuth();
    const auswahl = useKalenderAuswahl();
    const { mitarbeiterId, jahr, monat, schluessel, aktuellerMitarbeiter } = auswahl;
    const listen = useBuchungsListen();
    const monatsKalender = useMonatsKalender({ mitarbeiterId, jahr, monat, schluessel });
    const { kalender, laedt, saldo } = monatsKalender;
    const abschlussStand = useMonatsabschlussStand({ mitarbeiterId, jahr, monat, schluessel });
    const korrekturRegel = useZeitkorrekturRegel(isAdmin, mitarbeiterId ? schluessel : null);
    // „Monatsabschluss zurücksetzen" nur anbieten, wenn der Server es auch erlaubt – sonst endet der Klick in einem 403.
    // null = wird noch geprüft: dann weder Knopf noch „Recht fehlt“ zeigen.
    const abschlussRecht = useMonatsabschlussBerechtigung();
    const [korrekturenOffen, setKorrekturenOffen] = useState(false);

    const istGeschaeftsfuehrer = !!aktuellerMitarbeiter?.istGeschaeftsfuehrer;
    const mitarbeiterName = aktuellerMitarbeiter ? `${aktuellerMitarbeiter.vorname} ${aktuellerMitarbeiter.nachname}` : 'Mitarbeiter';
    const monatAbgeschlossen = !istGeschaeftsfuehrer && !!abschlussStand.abschluss?.festgeschrieben;

    const neuLaden = () => {
        korrekturRegel.neuLaden();
        return monatsKalender.laden();
    };

    const tagesansicht = useTagesansicht(monatAbgeschlossen);
    const zuruecksetzen = useMonatsabschlussZuruecksetzen(mitarbeiterId, schluessel, async () => {
        abschlussStand.neuLaden();
        await neuLaden();
        tagesansicht.monatIstOffen();
    });
    const sperreFuer = (datum: string) => tagSperre({ ...korrekturRegel, datum });
    const oeffneTag = (tag: KalenderTag) => {
        // Lag die Seite über Mitternacht offen, ist „heute“ veraltet: im Hintergrund neu prüfen.
        if (sperreFuer(tag.datum) === 'NICHT_HEUTE') korrekturRegel.neuLaden();
        tagesansicht.oeffnen(tag);
    };
    // Link aus einer Meldung: Tagesansicht des verlinkten Tages öffnen, sobald alles geladen ist.
    const tagAusLink = useTagAusLink({
        mitarbeiterId,
        tage: kalender?.tage ?? null,
        bereit: !laedt && kalender?.schluessel === schluessel && !abschlussStand.laedt && !korrekturRegel.laedt && auswahl.mitarbeiterGeladen,
        oeffneTag,
    });

    const markierung = useTageAuswahl(kalender?.tage ?? []);
    const menue = useRechtsklickMenue({ mitarbeiterId, auswahl: markierung, istAdmin: isAdmin, onGebucht: () => void neuLaden() });
    const beiRechtsklick = (e: MouseEvent, tag: KalenderTag) => {
        e.preventDefault();
        if (monatAbgeschlossen) tagesansicht.oeffnen(tag);
        // Ohne Admin-Recht bliebe nur die Korrektur, und die gibt es bei der Geschäftsführung nicht.
        else if (isAdmin || !istGeschaeftsfuehrer) menue.oeffnen(e, tag);
    };

    return (
        <div className="p-6 max-w-7xl mx-auto">
            <ZeitkalenderKopf stand={korrekturRegel} />

            <div className="space-y-6">
                <ZeitkalenderSteuerung
                    auswahl={auswahl}
                    laedt={laedt}
                    istAdmin={isAdmin}
                    onNeuLaden={() => void neuLaden()}
                    onKorrekturen={istGeschaeftsfuehrer ? undefined : () => setKorrekturenOffen(true)}
                />

                {mitarbeiterId && !istGeschaeftsfuehrer && (
                    <MonatsabschlussKasten
                        mitarbeiterId={mitarbeiterId} jahr={jahr} monat={monat}
                        abschluss={abschlussStand.abschluss} laedt={abschlussStand.laedt} fehler={abschlussStand.fehler}
                        onNeuLaden={abschlussStand.neuLaden} istAdmin={isAdmin}
                    />
                )}

                {kalender && (
                    <>
                        <MonatsUebersicht kalender={kalender} abschluss={abschlussStand.abschluss} monat={monat} istGeschaeftsfuehrer={istGeschaeftsfuehrer} />
                        {saldo && !istGeschaeftsfuehrer && <JahresUebersicht saldo={saldo} />}
                    </>
                )}

                <MonatsRaster
                    tage={kalender?.tage ?? null}
                    laedt={laedt}
                    auswahl={markierung}
                    onOeffnen={oeffneTag}
                    onRechtsklick={beiRechtsklick}
                />
            </div>

            {tagesansicht.tag && mitarbeiterId && (
                <DayEditorModal
                    key={tagesansicht.tag.datum}
                    tag={tagesansicht.tag}
                    markierung={tagAusLink.markierungFuer(tagesansicht.tag.datum)}
                    mitarbeiterId={mitarbeiterId}
                    projekte={listen.projekte}
                    arbeitsgaenge={listen.arbeitsgaenge}
                    onClose={() => {
                        tagesansicht.schliessen();
                        tagAusLink.linkBeenden();
                        void neuLaden();
                    }}
                    sperre={tagesansicht.monatNurAnsehen ? 'MONAT_ABGESCHLOSSEN' : sperreFuer(tagesansicht.tag.datum)}
                    onRegelNeuLaden={korrekturRegel.neuLaden}
                    onMonatsabschlussZuruecksetzen={tagesansicht.monatNurAnsehen && abschlussRecht === true ? () => zuruecksetzen.zuruecksetzen() : undefined}
                />
            )}

            {korrekturenOffen && mitarbeiterId && (
                <ZeitkontoKorrekturenModal
                    mitarbeiterId={mitarbeiterId}
                    mitarbeiterName={mitarbeiterName}
                    darfAendern={isAdmin}
                    onClose={() => setKorrekturenOffen(false)}
                    onUpdate={() => void neuLaden()}
                />
            )}

            {menue.offen && (
                <RechtsklickMenue
                    {...menue.offen}
                    zeitraum={markierung.zeitraum}
                    anzahlArbeitstage={markierung.arbeitstage.length}
                    istAdmin={isAdmin}
                    mitKorrektur={!istGeschaeftsfuehrer}
                    laeuft={menue.laeuft}
                    onBuchen={(typ, halberTag) => void menue.abwesenheitBuchen(typ, halberTag)}
                    onKorrektur={() => {
                        setKorrekturenOffen(true);
                        menue.schliessen();
                    }}
                    onSchliessen={menue.schliessen}
                />
            )}

            {tagesansicht.rueckfrage && (
                <MonatFestgeschriebenDialog
                    monat={monat} jahr={jahr} mitarbeiterName={mitarbeiterName}
                    istAdmin={isAdmin} abschlussRecht={abschlussRecht} laeuft={zuruecksetzen.laeuft}
                    onAbbrechen={() => {
                        tagesansicht.rueckfrageAbbrechen();
                        tagAusLink.linkBeenden();
                    }}
                    onAnsehen={tagesansicht.nurAnsehen}
                    onZuruecksetzen={() => void zuruecksetzen.zuruecksetzen(true)}
                />
            )}
        </div>
    );
}
