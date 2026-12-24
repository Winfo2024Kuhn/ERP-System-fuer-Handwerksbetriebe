import type { TelefonbuchStatus, TelefonEinstellungen } from '../../../../features/telefon/types';
import type { ThemenGruppe } from '../../../themen/themen';

interface TelefonStaende {
    einstellungen: Pick<TelefonEinstellungen, 'aktiv' | 'letzterFehler'> | null;
    /** An diesem Rechner gewähltes Telefon. */
    telefon: string | null;
    telefonbuch: Pick<TelefonbuchStatus, 'aktiv' | 'anzahlEintraege'> | null;
}

/** Themen des Reiters „Telefon“ mit ihrem Stand. */
export function telefonThemen({ einstellungen, telefon, telefonbuch }: TelefonStaende): ThemenGruppe[] {
    return [{
        eintraege: [
            { id: 'fritzbox', label: 'FRITZ!Box', stand: einstellungen ? fritzboxStand(einstellungen) : undefined },
            { id: 'rechner', label: 'Telefon an diesem Rechner', stand: telefon ?? 'noch keins ausgewählt' },
            { id: 'telefonbuch', label: 'FRITZ!Box-Telefonbuch', stand: telefonbuch ? telefonbuchStand(telefonbuch) : undefined },
            { id: 'abrufen', label: 'Ältere Anrufe abrufen' },
        ],
    }];
}

function fritzboxStand({ aktiv, letzterFehler }: NonNullable<TelefonStaende['einstellungen']>): string {
    if (!aktiv) return 'ausgeschaltet';
    return letzterFehler ? 'letzter Abruf mit Fehler' : 'eingeschaltet';
}

function telefonbuchStand({ aktiv, anzahlEintraege }: NonNullable<TelefonStaende['telefonbuch']>): string {
    if (!aktiv) return 'wird nicht übertragen';
    return anzahlEintraege === 1 ? '1 Eintrag' : `${anzahlEintraege ?? 0} Einträge`;
}
