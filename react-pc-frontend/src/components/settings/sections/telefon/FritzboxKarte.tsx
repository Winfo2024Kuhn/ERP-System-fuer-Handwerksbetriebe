import { useMemo, useState } from 'react';
import { AlertTriangle, Loader2, Phone, PlugZap } from 'lucide-react';
import { speichereEinstellungen, testeVerbindung } from '../../../../features/telefon/api';
import type { TelefonEinstellungen } from '../../../../features/telefon/types';
import { fehlerText } from '../../../../lib/apiFehler';
import { Button } from '../../../ui/button';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { useToast } from '../../../ui/toast';
import { KartenFuss } from '../../../themen/KartenFuss';
import { EinstellungsKarte } from '../../EinstellungsKarte';
import type { TestResult } from '../../settingsApi';
import { PasswordField, TestResultBanner } from '../../settingsUi';
import type { Einstellung } from '../../useEinstellung';
import { useEntwurf } from '../../useEntwurf';
import { AndererRouterHinweis, FritzboxAnleitung } from './FritzboxAnleitung';
import { FritzboxAuswahl } from './FritzboxAuswahl';
import { entwurfAus, fuerServer, gleicherEntwurf, mitGemeldeten, pruefeEntwurf, type FritzboxEntwurf } from './fritzboxEntwurf';
import { FritzboxStand } from './FritzboxStand';

const STAND_KOMMT_VOM_SERVER = () => {};

interface FritzboxKarteProps {
    einstellung: Einstellung<TelefonEinstellungen>;
    onSaved?: () => void;
}

/**
 * Anbindung der FRITZ!Box: Adresse, Benutzer und Passwort eintragen,
 * „Verbindung testen“, dann aus den gemeldeten Nummern und Anrufbeantwortern
 * wählen. Das Passwort kommt nie vom Server zurück; leer heißt „unverändert“.
 */
export function FritzboxKarte({ einstellung, onSaved }: FritzboxKarteProps) {
    const toast = useToast();
    const stand = einstellung.wert;
    const basis = useMemo(() => stand && entwurfAus(stand), [stand]);
    const { wert, geaendert, speichert, aendern, speichern } = useEntwurf<FritzboxEntwurf>(
        { wert: basis, setWert: STAND_KOMMT_VOM_SERVER }, { onSaved, gleich: gleicherEntwurf });
    const [testet, setTestet] = useState(false);
    const [testergebnis, setTestergebnis] = useState<TestResult | null>(null);

    const setze = (teil: Partial<FritzboxEntwurf>) => { if (wert) aendern({ ...wert, ...teil }); };

    const verbindungTesten = async () => {
        if (!wert) return;
        setTestet(true);
        setTestergebnis(null);
        try {
            const ergebnis = await testeVerbindung({
                host: wert.host.trim() || undefined,
                benutzer: wert.benutzer.trim() || undefined,
                passwort: wert.passwort || undefined,
            });
            setTestergebnis({ success: ergebnis.erfolgreich, message: ergebnis.meldung });
            if (ergebnis.erfolgreich) aendern(mitGemeldeten(wert, ergebnis));
            else toast.error(ergebnis.meldung || 'Die FRITZ!Box hat nicht geantwortet.');
        } catch (e) {
            const meldung = fehlerText(e, 'Die Verbindung zur FRITZ!Box konnte nicht geprüft werden.');
            setTestergebnis({ success: false, message: meldung });
            toast.error(meldung);
        } finally {
            setTestet(false);
        }
    };

    const speichereAlles = () => void speichern(async (entwurf) => {
        const neu = await speichereEinstellungen(fuerServer(entwurf));
        einstellung.setWert(neu);
        return entwurfAus(neu);
    }, { erfolg: 'Telefon-Einstellungen gespeichert.', fehler: 'Die Telefon-Einstellungen konnten nicht gespeichert werden.' });

    return (
        <EinstellungsKarte
            icon={<Phone aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Telefon (FRITZ!Box)"
            satz="Holt Anrufliste und Nachrichten vom Anrufbeantworter aus der FRITZ!Box und zeigt bei Anrufen das Anruf-Fenster."
            stand={einstellung}
            // Während des Tests gesperrt, damit die gemeldeten Nummern keine neuere Eingabe überschreiben.
            speichert={speichert || testet}
            fuss={wert && <KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={speichereAlles} gesperrt={pruefeEntwurf(wert)} was="den Telefon-Einstellungen" />}
        >
            {wert && stand && (
                <>
                    {!stand.verschluesselungEingerichtet && <SchluesselFehlt />}
                    <div className="grid items-center gap-x-6 gap-y-3 xl:grid-cols-2">
                        <label className="flex cursor-pointer select-none items-start gap-3">
                            <input type="checkbox" checked={wert.aktiv} onChange={(e) => setze({ aktiv: e.target.checked })}
                                className="mt-1 h-4 w-4 accent-rose-600 focus:ring-2 focus:ring-rose-500" />
                            <span>
                                <span className="block text-sm font-medium text-slate-900">Telefon-Anbindung aktiv</span>
                                <span className="block text-xs text-slate-500">Aus: Es wird nichts mehr von der FRITZ!Box abgerufen, vorhandene Anrufe bleiben erhalten.</span>
                            </span>
                        </label>
                        <FritzboxStand stand={stand} />
                    </div>
                    <div className="flex flex-wrap gap-x-6 gap-y-1">
                        <FritzboxAnleitung startOffen={!stand.passwortGesetzt} />
                        <AndererRouterHinweis />
                    </div>
                    <div className="space-y-3">
                        <div className="grid items-end gap-4 md:grid-cols-3 xl:grid-cols-[1fr_1fr_1fr_auto]">
                            <div>
                                <Label htmlFor="telefon-host">Adresse der FRITZ!Box</Label>
                                <Input id="telefon-host" value={wert.host} onChange={(e) => setze({ host: e.target.value })} placeholder="fritz.box" autoComplete="off" />
                            </div>
                            <div>
                                <Label htmlFor="telefon-benutzer">Benutzer</Label>
                                <Input id="telefon-benutzer" value={wert.benutzer} onChange={(e) => setze({ benutzer: e.target.value })} placeholder="z. B. erp" autoComplete="off" />
                            </div>
                            <PasswordField id="telefon-passwort" label="Passwort" value={wert.passwort} onChange={(passwort) => setze({ passwort })}
                                isSet={stand.passwortGesetzt} placeholder="Passwort des FRITZ!Box-Benutzers" />
                            <Button variant="outline" className="justify-self-start" onClick={() => void verbindungTesten()} disabled={testet || !wert.host.trim()}
                                title={!wert.host.trim() ? 'Trag zuerst die Adresse ein' : undefined}>
                                {testet ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <PlugZap aria-hidden="true" className="h-4 w-4" />}
                                {testet ? 'Teste …' : 'Verbindung testen'}
                            </Button>
                        </div>
                        {wert.nummern.length === 0 && wert.anrufbeantworter.length === 0
                            && <p className="text-xs text-slate-500">Nach dem Test erscheinen hier die Nummern und Anrufbeantworter der FRITZ!Box.</p>}
                        <TestResultBanner result={testergebnis} />
                    </div>
                    <div className="grid items-start gap-x-6 gap-y-4 md:grid-cols-2 xl:grid-cols-3">
                        <FritzboxAuswahl entwurf={wert} onChange={setze} />
                        <Aufbewahrung entwurf={wert} onChange={setze} />
                    </div>
                </>
            )}
        </EinstellungsKarte>
    );
}

function SchluesselFehlt() {
    return (
        <div role="alert" className="flex items-start gap-3 rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            <AlertTriangle aria-hidden="true" className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
            <p>
                <span className="font-semibold">Passwort kann nicht geschützt gespeichert werden.</span>{' '}
                Der Schlüssel <code className="rounded bg-amber-100 px-1 font-mono text-xs">mail.credentials.encryption-key</code> fehlt
                in der Server-Konfiguration. Bitte zuerst eintragen lassen.
            </p>
        </div>
    );
}

function Aufbewahrung({ entwurf, onChange }: { entwurf: FritzboxEntwurf; onChange: (teil: Partial<FritzboxEntwurf>) => void }) {
    return (
        <fieldset className="min-w-0">
            <legend className="text-sm font-semibold text-slate-900">Aufbewahrung</legend>
            <p className="mb-2 text-xs text-slate-500">1 bis 120 Monate. Ältere Einträge werden automatisch gelöscht.</p>
            <div className="grid grid-cols-2 gap-3">
                <div>
                    <Label htmlFor="telefon-monate-anrufe">Anrufe (Monate)</Label>
                    <Input id="telefon-monate-anrufe" inputMode="numeric" value={entwurf.monateAnrufe} placeholder="12"
                        onChange={(e) => onChange({ monateAnrufe: e.target.value.replace(/\D/g, '') })} />
                </div>
                <div>
                    <Label htmlFor="telefon-monate-nachrichten">Nachrichten (Monate)</Label>
                    <Input id="telefon-monate-nachrichten" inputMode="numeric" value={entwurf.monateNachrichten} placeholder="12"
                        onChange={(e) => onChange({ monateNachrichten: e.target.value.replace(/\D/g, '') })} />
                </div>
            </div>
        </fieldset>
    );
}
