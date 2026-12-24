import { ladeEinstellungen, ladeTelefonbuchStatus } from '../../../features/telefon/api';
import { TelefonbuchAbgleichEinstellung } from '../../../features/telefon/TelefonbuchAbgleichEinstellung';
import { useWaehlTelefon } from '../../../features/telefon/useWaehlTelefon';
import { WaehlTelefonEinstellung } from '../../../features/telefon/WaehlTelefonEinstellung';
import { BereichThemen, type BereichProps } from '../BereichThemen';
import { useEinstellung } from '../useEinstellung';
import { AeltereAnrufeKarte } from './telefon/AeltereAnrufeKarte';
import { FritzboxKarte } from './telefon/FritzboxKarte';
import { telefonThemen } from './telefon/telefonThemen';

/** Reiter „Telefon“: Anbindung der FRITZ!Box, Telefon an diesem Rechner, Telefonbuch, ältere Anrufe. */
export function TelefonSettingsSection({ thema, onThema, onSaved }: BereichProps) {
    const einstellungen = useEinstellung('telefon', ladeEinstellungen, 'Die Telefon-Einstellungen konnten nicht geladen werden.');
    const telefonbuch = useEinstellung('telefonbuch', ladeTelefonbuchStatus, 'Der Stand des FRITZ!Box-Telefonbuchs konnte nicht geladen werden.');
    const { telefon } = useWaehlTelefon();
    const gruppen = telefonThemen({ einstellungen: einstellungen.wert, telefon, telefonbuch: telefonbuch.wert });
    return (
        <BereichThemen reiter="telefon" ariaLabel="Themen des Telefons" gruppen={gruppen} thema={thema} onThema={onThema}>
            {(offen) => {
                switch (offen) {
                    case 'rechner': return <WaehlTelefonEinstellung />;
                    case 'telefonbuch': return <TelefonbuchAbgleichEinstellung einstellung={telefonbuch} telefonAnbindungAktiv={einstellungen.wert?.aktiv} />;
                    case 'abrufen': return <AeltereAnrufeKarte anbindungAktiv={!!einstellungen.wert?.aktiv} />;
                    default: return <FritzboxKarte einstellung={einstellungen} onSaved={onSaved} />;
                }
            }}
        </BereichThemen>
    );
}
