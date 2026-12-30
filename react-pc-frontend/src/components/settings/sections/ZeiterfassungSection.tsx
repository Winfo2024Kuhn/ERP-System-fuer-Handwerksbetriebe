import { BereichThemen, type BereichProps } from '../BereichThemen';
import { DatevEinstellungenKarte } from './zeiterfassung/DatevEinstellungenKarte';
import { HandyAppKarte } from './zeiterfassung/HandyAppKarte';
import { ResturlaubKarte } from './zeiterfassung/ResturlaubKarte';
import { StartDerZeiterfassungKarte } from './zeiterfassung/StartDerZeiterfassungKarte';
import { SteuerberaterStundenartKarte } from './zeiterfassung/SteuerberaterStundenartKarte';
import { UrlaubEintrittsjahrKarte } from './zeiterfassung/UrlaubEintrittsjahrKarte';
import { WareneingangKarte } from './zeiterfassung/WareneingangKarte';
import { ZeitkorrekturenKarte } from './zeiterfassung/ZeitkorrekturenKarte';
import { ZugangVonUnterwegsKarte } from './zeiterfassung/ZugangVonUnterwegsKarte';
import { useZeiterfassungEinstellungen } from './zeiterfassung/useZeiterfassungEinstellungen';
import { zeiterfassungThemen } from './zeiterfassung/zeiterfassungStand';

/** Reiter Zeiterfassung: Regeln für Arbeitszeit und Urlaub, Übergabe ans Steuerbüro, Handy-App. */
export function ZeiterfassungSection({ thema, onThema, onSaved }: BereichProps) {
    const e = useZeiterfassungEinstellungen();
    const gruppen = zeiterfassungThemen({
        start: e.start.wert, resturlaub: e.resturlaub.wert, eintrittsjahr: e.eintrittsjahr.wert,
        zeitkorrekturen: e.zeitkorrekturen.wert, steuerberater: e.steuerberater.wert, datev: e.datev.wert, zugang: e.zugang.wert,
        wareneingang: e.wareneingang.wert,
    });
    return (
        <BereichThemen reiter="zeiterfassung" ariaLabel="Themen der Zeiterfassung" gruppen={gruppen} thema={thema} onThema={onThema}>
            {(offen) => {
                switch (offen) {
                    case 'resturlaub': return <ResturlaubKarte einstellung={e.resturlaub} onSaved={onSaved} />;
                    case 'eintrittsjahr': return <UrlaubEintrittsjahrKarte einstellung={e.eintrittsjahr} onSaved={onSaved} />;
                    case 'zeitkorrekturen': return <ZeitkorrekturenKarte einstellung={e.zeitkorrekturen} onSaved={onSaved} />;
                    case 'steuerberater': return <SteuerberaterStundenartKarte einstellung={e.steuerberater} onSaved={onSaved} />;
                    case 'datev': return <DatevEinstellungenKarte einstellung={e.datev} onSaved={onSaved} />;
                    case 'handy': return <HandyAppKarte />;
                    case 'unterwegs': return <ZugangVonUnterwegsKarte einstellung={e.zugang} onSaved={onSaved} />;
                    case 'wareneingang': return <WareneingangKarte einstellung={e.wareneingang} onSaved={onSaved} />;
                    default: return <StartDerZeiterfassungKarte einstellung={e.start} onSaved={onSaved} />;
                }
            }}
        </BereichThemen>
    );
}
