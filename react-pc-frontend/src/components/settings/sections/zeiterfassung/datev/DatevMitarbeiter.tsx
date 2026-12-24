import { STUNDENART_TEXT, mitPersonalnummer, mitStundenart } from '../../../../../features/monatsabschluss/datevRegeln';
import type { Stundenart } from '../../../../../features/monatsabschluss/types';
import { cn } from '../../../../../lib/utils';
import { Select } from '../../../../ui/select-custom';
import { LadeFehler } from '../../../EinstellungsKarte';
import type { Einstellung } from '../../../useEinstellung';
import { useFehlerToast } from '../../../useFehlerToast';
import type { MitarbeiterEintrag } from '../zeiterfassungApi';
import { PersonalnummerInfo, StundenartInfo } from '../ZeiterfassungInfos';
import { DatevAbschnitt, NummerFeld, type DatevTeilProps } from './DatevFelder';
import { KOPF, KOPFZELLE, TABELLE, ZELLE } from './datevTabelle';

interface DatevMitarbeiterProps extends DatevTeilProps {
    mitarbeiter: Einstellung<MitarbeiterEintrag[]>;
}

/** Personalnummer und abweichende Stundenart je Mitarbeiter. */
export function DatevMitarbeiter({ mitarbeiter, ...teil }: DatevMitarbeiterProps) {
    useFehlerToast(mitarbeiter.fehler);
    return (
        <DatevAbschnitt titel="Mitarbeiter" erklaerung="Personalnummer aus dem Lohnprogramm des Steuerbüros. Die Stunden-Auswahl je Mitarbeiter geht erst mit Personalnummer.">
            {mitarbeiter.laedt
                ? <div role="status" aria-label="Mitarbeiter werden geladen" className="h-32 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                : mitarbeiter.fehler
                    ? <LadeFehler text={mitarbeiter.fehler} onNeuLaden={mitarbeiter.neuLaden} />
                    : <Tabelle liste={mitarbeiter.wert ?? []} {...teil} />}
        </DatevAbschnitt>
    );
}

function Tabelle({ liste, config, speichert, onChange }: DatevTeilProps & { liste: MitarbeiterEintrag[] }) {
    if (!liste.length) return <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-500">Noch keine Mitarbeiter.</p>;
    const optionen = [
        { value: '', label: `Wie Betrieb (${STUNDENART_TEXT[config.stundenart].kurz})` },
        { value: 'SOLL', label: STUNDENART_TEXT.SOLL.kurz },
        { value: 'IST', label: STUNDENART_TEXT.IST.kurz },
    ];
    return (
        <div className="overflow-hidden rounded-lg border border-slate-200">
            <table className={TABELLE}>
                <thead className={KOPF}>
                    <tr>
                        <th scope="col" className={KOPFZELLE}>Mitarbeiter</th>
                        <th scope="col" className={cn(KOPFZELLE, 'w-60')}><span className="inline-flex items-center gap-1">Personalnummer<PersonalnummerInfo /></span> <span className="font-normal text-slate-500">(1–5 Ziffern)</span></th>
                        <th scope="col" className={cn(KOPFZELLE, 'w-72')}><span className="inline-flex items-center gap-1">Stunden ans Steuerbüro<StundenartInfo /></span></th>
                    </tr>
                </thead>
                <tbody>
                    {liste.map((m) => {
                        const eintrag = config.personalnummern.find((p) => p.mitarbeiterId === m.id);
                        const personalnummer = eintrag?.personalnummer ?? '';
                        const ohneNummer = personalnummer === '';
                        return (
                            <tr key={m.id} className="border-t border-slate-100">
                                <th scope="row" className={cn(ZELLE, 'break-words text-left font-medium text-slate-900')}>
                                    {m.name}
                                    {!m.aktiv && <span className="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-xs font-normal text-slate-600">Deaktiviert</span>}
                                </th>
                                <td className={ZELLE}>
                                    <NummerFeld ariaLabel={`Personalnummer für ${m.name}`} value={personalnummer}
                                        onChange={(nummer) => onChange(mitPersonalnummer(config, m.id, nummer))} />
                                </td>
                                <td className={ZELLE}>
                                    <div title={ohneNummer ? 'Bitte zuerst eine Personalnummer eintragen.' : undefined}>
                                        <Select aria-label={`Stunden ans Steuerbüro für ${m.name}`} disabled={speichert || ohneNummer}
                                            value={eintrag?.stundenart ?? ''} options={optionen}
                                            onChange={(v) => onChange(mitStundenart(config, m.id, v === '' ? null : v as Stundenart))} />
                                    </div>
                                </td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
        </div>
    );
}
