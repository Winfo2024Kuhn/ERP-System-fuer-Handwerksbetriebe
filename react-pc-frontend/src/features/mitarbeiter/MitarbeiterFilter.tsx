import { HintergrundInfo } from '../../components/ui/info-button';
import { Select } from '../../components/ui/select-custom';
import { SuchFeld } from '../../components/ui/such-feld';
import { STATUS_OPTIONEN, type StatusFilter, type UebersichtFilter } from './mitarbeiterSeite';
import type { Abteilung } from './mitarbeiterTypen';

interface Props {
    suche: string;
    abteilungId: number | null;
    status: StatusFilter;
    abteilungen: Abteilung[];
    onSuche: (text: string) => void;
    onFilter: (teil: Partial<UebersichtFilter>) => void;
}

const BESCHRIFTUNG = 'mb-1 flex h-5 items-center gap-1 text-xs font-medium text-slate-600';

/** Suche, Abteilung und Status der Mitarbeiter-Übersicht; gefiltert wird beim Server, jeder Wechsel springt auf Seite 1. */
export function MitarbeiterFilter({ suche, abteilungId, status, abteilungen, onSuche, onFilter }: Props) {
    const abteilungsOptionen = [
        { value: '', label: 'Alle Abteilungen' },
        ...abteilungen.map(a => ({ value: String(a.id), label: a.name })),
    ];
    return (
        <>
            <SuchFeld wert={suche} onSuche={onSuche} beschriftung="Mitarbeiter suchen" platzhalter="Name oder E-Mail" className="w-64" />
            <div className="w-48">
                <span className={BESCHRIFTUNG}>Abteilung</span>
                <Select
                    aria-label="Abteilung"
                    value={abteilungId === null ? '' : String(abteilungId)}
                    options={abteilungsOptionen}
                    placeholder="Alle Abteilungen"
                    onChange={wert => onFilter({ abteilungId: wert ? Number(wert) : null })}
                />
            </div>
            <div className="w-36">
                <span className={BESCHRIFTUNG}>
                    Status
                    <HintergrundInfo
                        titel="Aktiv und nicht aktiv"
                        hintergrund="Ausgeschiedene Mitarbeiter werden nicht gelöscht. Sie stehen auf „nicht aktiv“, ihre Zeiten, Lohnabrechnungen und Dokumente bleiben gespeichert."
                        wirkung="Der Filter blendet sie in dieser Übersicht nur aus oder ein. Ob jemand aktiv ist, stellen Sie im Mitarbeiter unter „Bearbeiten“ im Bereich „Status“ ein. Nicht aktive Mitarbeiter können sich nicht anmelden."
                    />
                </span>
                <Select
                    aria-label="Status"
                    value={status}
                    options={STATUS_OPTIONEN}
                    onChange={wert => onFilter({ status: wert as StatusFilter })}
                />
            </div>
        </>
    );
}
