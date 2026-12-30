import { normalisiereKonfiguration } from '../../../../features/monatsabschluss/datevRegeln';
import { useEinstellung } from '../../useEinstellung';
import { bereinigeRegel } from './urlaubsverfall';
import { zeiterfassungApi } from './zeiterfassungApi';

const ladeResturlaub = () => zeiterfassungApi.ladeUrlaubsverfall().then(bereinigeRegel);
const ladeDatev = () => zeiterfassungApi.ladeDatev().then(normalisiereKonfiguration);

/** Alle Einstellungen des Reiters „Zeiterfassung“, je einmal geladen für Verzeichnis und Karte. */
export function useZeiterfassungEinstellungen() {
    return {
        start: useEinstellung('start', zeiterfassungApi.ladeStart, 'Der Start der Zeiterfassung konnte nicht geladen werden.'),
        resturlaub: useEinstellung('resturlaub', ladeResturlaub, 'Die Regel für Resturlaub konnte nicht geladen werden.'),
        eintrittsjahr: useEinstellung('eintrittsjahr', zeiterfassungApi.ladeUrlaubEintrittsjahr, 'Die Regel für den Urlaub im Eintrittsjahr konnte nicht geladen werden.'),
        zeitkorrekturen: useEinstellung('zeitkorrekturen', zeiterfassungApi.ladeZeitkorrekturen, 'Die Regel für nachträgliche Zeiten konnte nicht geladen werden.'),
        steuerberater: useEinstellung('steuerberater', zeiterfassungApi.ladeSteuerberaterStundenart, 'Die Stunden für den Steuerberater konnten nicht geladen werden.'),
        datev: useEinstellung('datev', ladeDatev, 'Die DATEV-Einstellungen konnten nicht geladen werden.'),
        zugang: useEinstellung('zugang', zeiterfassungApi.ladeZugang, 'Die Einstellung konnte nicht geladen werden.'),
        wareneingang: useEinstellung('wareneingang', zeiterfassungApi.ladeWareneingang, 'Die Einstellung für den Wareneingang konnte nicht geladen werden.'),
    };
}
