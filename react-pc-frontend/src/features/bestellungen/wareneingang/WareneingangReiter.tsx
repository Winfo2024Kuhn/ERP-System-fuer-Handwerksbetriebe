import { useOptionalAuth } from '../../../auth/AuthContext';
import { Button, LinkKnopf } from '../../../components/ui/button';
import { ListenGeruest } from '../../../components/ui/listen-zeile';
import { Select } from '../../../components/ui/select-custom';
import { SuchFeld } from '../../../components/ui/such-feld';
import type { NachladeListe } from '../../../hooks/useNachladeListe';
import { SUCHE_MAX_LAENGE } from '../bestellungenNachladen';
import { ListeLeer, ListenFehler } from '../ListenHinweise';
import { LieferungenListe } from './LieferungenListe';
import { STAENDE } from './stand';
import type { WareneingangStand } from './useLieferungen';
import type { LieferungsFilter } from './wareneingangApi';
import { WareneingangInfo } from './wareneingangInfos';
import type { LieferungsZeile, LieferungStand } from './wareneingangTypen';

const STAND_OPTIONEN = [{ value: '', label: 'Alle Lieferungen' }, ...Object.entries(STAENDE).map(([value, { text }]) => ({ value, label: text }))];

interface Props {
    liste: NachladeListe<LieferungsZeile>;
    stand: WareneingangStand;
    filter: LieferungsFilter;
    onFilter: (filter: LieferungsFilter) => void;
    onOeffnen: (id: number) => void;
}

function Leer({ stand, filter, onFilter }: Pick<Props, 'stand' | 'filter' | 'onFilter'>) {
    const istAdmin = useOptionalAuth()?.isAdmin ?? false;
    if (filter.stand || filter.suche) {
        return (
            <ListeLeer titel={filter.suche ? `Keine Lieferung passt zu „${filter.suche}“.` : 'Keine Lieferung hat gerade diesen Stand.'}>
                <Button size="sm" variant="outline" className="mt-2" onClick={() => onFilter({ ...filter, stand: '', suche: '' })}>Alle Lieferungen anzeigen</Button>
            </ListeLeer>
        );
    }
    if (stand.erweitert === false) {
        return (
            <ListeLeer titel="Die Wareneingangskontrolle ist ausgeschaltet."
                text={`Eingeschaltet prüft die Werkstatt am Handy, ob die Ware zur Bestellung passt. Fehlt etwas, steht es hier, und die Rechnung wird zurückgestellt.${istAdmin ? '' : ' Ein Admin schaltet sie unter „Einstellungen“ ein.'}`}>
                {istAdmin && <LinkKnopf size="sm" className="mt-2" to="/einstellungen#zeiterfassung/wareneingang">Zur Einstellung</LinkKnopf>}
            </ListeLeer>
        );
    }
    if (filter.projektId !== undefined) {
        return <ListeLeer titel="Noch keine Lieferung zu diesem Projekt." text="Lieferungen erscheinen hier, sobald ihre Rechnung diesem Projekt zugeordnet ist. Das geht unter „Bestellungen“ im Reiter „Rechnung zuordnen“." />;
    }
    return <ListeLeer titel="Noch keine Lieferung." text="Die Werkstatt scannt den Lieferschein am Handy unter „Ware angekommen“. Danach steht die Lieferung hier." />;
}

/** Inhalt des Reiters „Wareneingang“, in Bestellungen und im Projekt derselbe. */
export function WareneingangReiter({ liste, stand, filter, onFilter, onOeffnen }: Props) {
    const imProjekt = filter.projektId !== undefined;
    if (stand.keinRecht) {
        return <ListeLeer titel="Dir fehlt das Recht, Lieferscheine zu sehen." text="Ein Admin vergibt es unter „Einstellungen“, „Abteilungen & Rechte“." />;
    }
    // Ausgeschaltet gibt es diesen Stand nicht, der Filter bliebe immer leer
    const optionen = stand.erweitert === false ? STAND_OPTIONEN.filter(o => o.value !== 'NICHT_KONTROLLIERT') : STAND_OPTIONEN;
    const nichtsDa = liste.eintraege.length === 0 && !filter.stand && !filter.suche;
    return (
        <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1 text-sm text-slate-500">
                    <p>{imProjekt ? 'Welche Ware für dieses Projekt kam, wer sie geprüft hat und was dabei herauskam.' : 'Was angekommen ist. Offene Reklamationen und ungeprüfte Ware stehen oben.'}</p>
                    <WareneingangInfo />
                </div>
                {!nichtsDa && (
                    <div className="flex flex-wrap items-center gap-3">
                        {imProjekt && <SuchFeld wert={filter.suche} onSuche={suche => onFilter({ ...filter, suche })} beschriftung="Lieferungen durchsuchen" platzhalter="Lieferant, Nummer, Artikel, Charge …" maxLaenge={SUCHE_MAX_LAENGE} className="w-72" />}
                        <Select aria-label="Stand" options={optionen} value={filter.stand} onChange={wert => onFilter({ ...filter, stand: wert as LieferungStand | '' })} className="w-56" />
                    </div>
                )}
            </div>
            {stand.erweitert === false && liste.eintraege.length > 0 && (
                <p className="text-sm text-slate-600">Die Wareneingangskontrolle ist ausgeschaltet. Rechnungen werden deshalb nicht zurückgestellt.</p>
            )}
            {liste.eintraege.length > 0 ? <LieferungenListe liste={liste} onOeffnen={onOeffnen} ohneProjekt={imProjekt} />
                : liste.laedt || !stand.geprueft ? <ListenGeruest text="Lieferungen werden geladen" />
                    : liste.fehler ? <ListenFehler name="Lieferungen nicht geladen" text={liste.fehler} onNeuLaden={liste.neuLaden} />
                        : <Leer stand={stand} filter={filter} onFilter={onFilter} />}
        </div>
    );
}
