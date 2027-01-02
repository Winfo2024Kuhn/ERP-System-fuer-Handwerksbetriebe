import { useToast } from '../../ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { aktuellesJahr } from '../../../lib/datum';
import { ladeSkontoVorgabe } from '../../../lib/skontoApi';
import { BereichThemen, type BereichProps } from '../BereichThemen';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { useEinstellung } from '../useEinstellung';
import { ladeMahnverfahren } from './mahnverfahren/mahnverfahrenApi';
import { formularAus as mahnFormularAus, mahnverfahrenStand } from './mahnverfahren/mahnverfahrenFormular';
import { MahnverfahrenKarte } from './mahnverfahren/MahnverfahrenKarte';
import { holeNummernProtokoll, ladeNummernRegeln } from './nummern/nummernApi';
import { NummernBereichKarte } from './nummern/NummernBereichKarte';
import { NummernProtokoll } from './nummern/NummernProtokoll';
import { bereichVon, nummernThemen } from './nummern/nummernThemen';
import type { NummernRegel } from './nummern/nummernTypen';
import { SkontoKarte } from './skonto/SkontoKarte';
import { formularAus, skontoStand } from './skonto/skontoFormular';

const SKONTO_THEMA = 'skonto';
const MAHN_THEMA = 'mahnungen';

/**
 * Reiter „Nummern & Belege“: Muster und Zählweise der Nummern für Aufträge,
 * Dokumente und Anfragen, je Bereich ein Thema, dazu das Skonto auf
 * Kundenrechnungen und die automatischen Mahnungen. Prüfung und Beispiele der
 * Nummern kommen vom Server, damit hier keine zweite Regelsammlung entsteht.
 * Nummern, Skonto und Mahnungen laden und speichern getrennt: Fällt eines aus,
 * gehen die anderen weiter.
 */
export function NummernSettingsSection({ thema, onThema, onSaved }: BereichProps) {
    const toast = useToast();
    const protokoll = useNachladeListe('nummern-protokoll', holeNummernProtokoll, toast.error);
    const regeln = useEinstellung('nummern-regeln', ladeNummernRegeln, 'Die Regeln für Nummern konnten nicht geladen werden.');

    const skonto = useEinstellung('skonto', async (signal) => formularAus(await ladeSkontoVorgabe(signal)), 'Die Einstellung fürs Skonto konnte nicht geladen werden.');
    const mahnungen = useEinstellung('mahnverfahren', async (signal) => mahnFormularAus(await ladeMahnverfahren(signal)), 'Die Einstellung für Mahnungen konnte nicht geladen werden.');

    const uebernimm = (neu: NummernRegel) => {
        regeln.setWert((bisher) => bisher.map((r) => (r.bereich === neu.bereich ? neu : r)));
        protokoll.neuLaden();
        onSaved?.();
    };
    const ladeAlles = () => {
        regeln.neuLaden();
        protokoll.neuLaden();
    };
    const aenderungen = protokoll.laedt || protokoll.fehler ? null : protokoll.gesamt;

    const gruppen = [
        ...nummernThemen(regeln.wert, aenderungen, aktuellesJahr()),
        {
            titel: 'Kundenrechnungen', eintraege: [
                { id: SKONTO_THEMA, label: 'Skonto', stand: skontoStand(skonto.wert) },
                { id: MAHN_THEMA, label: 'Mahnungen', stand: mahnverfahrenStand(mahnungen.wert) },
            ],
        },
    ];

    return (
        <BereichThemen reiter="nummern" ariaLabel="Themen für Nummern und Belege" gruppen={gruppen} thema={thema} onThema={onThema}>
            {(offen) => {
                if (offen === SKONTO_THEMA) return <SkontoKarte stand={skonto} onSaved={onSaved} />;
                if (offen === MAHN_THEMA) return <MahnverfahrenKarte stand={mahnungen} onSaved={onSaved} />;
                const bereich = bereichVon(offen);
                if (!bereich) return <NummernProtokoll liste={protokoll} />;
                const regel = regeln.wert?.find((r) => r.bereich === bereich);
                // Beim Neuladen nach einem Konflikt bleibt das Formular stehen, bis der neue Stand da ist.
                if (!regel) return <EinstellungsKarte titel="Nummern" stand={regeln} />;
                return <NummernBereichKarte key={bereich} regel={regel} onGespeichert={uebernimm} onVeraltet={ladeAlles} />;
            }}
        </BereichThemen>
    );
}
