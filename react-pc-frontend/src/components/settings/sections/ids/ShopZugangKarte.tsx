import { useEffect, useRef, useState } from 'react';
import { Store, Truck } from 'lucide-react';
import { fehlerText } from '../../../../lib/apiFehler';
import { IDS_PROTOKOLLE, speichereIdsZugang, type IdsProtokoll, type IdsZugang } from '../../../ids/api';
import { LieferantSearchModal } from '../../../LieferantSearchModal';
import { KartenFuss } from '../../../themen/KartenFuss';
import { ThemenKarte } from '../../../themen/ThemenKarte';
import { Button } from '../../../ui/button';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { Schalter } from '../../../ui/schalter';
import { SegmentAuswahl } from '../../../ui/segment-auswahl';
import { useToast } from '../../../ui/toast';
import { PasswordField } from '../../settingsUi';
import { formularAus, fuerServer, gleichesFormular, LEERES_FORMULAR, pruefeFormular, type IdsFormular } from './idsFormular';
import { ShopAdresseInfo, ShopPasswortInfo, VerfahrenInfo } from './idsInfos';

interface ShopZugangKarteProps {
    /** Vorhandener Zugang oder `null` für einen neuen. */
    zugang: IdsZugang | null;
    /** Alle Zugänge: Hat der gewählte Lieferant schon einen, wird dieser geändert statt doppelt angelegt. */
    zugaenge: IdsZugang[];
    verschluesselung: boolean;
    onAbbrechen: () => void;
    onGespeichert: () => void;
}

/** Formular für einen Shop-Zugang. Steht an der Stelle der Liste. */
export function ShopZugangKarte({ zugang, zugaenge, verschluesselung, onAbbrechen, onGespeichert }: ShopZugangKarteProps) {
    const toast = useToast();
    const [start, setStart] = useState<IdsFormular>(() => (zugang ? formularAus(zugang) : LEERES_FORMULAR));
    const [formular, setFormular] = useState<IdsFormular>(start);
    const [speichert, setSpeichert] = useState(false);
    const [sucheOffen, setSucheOffen] = useState(false);
    const rahmen = useRef<HTMLDivElement>(null);
    // Der geklickte Knopf ist mit der Liste verschwunden: Tastatur und Screenreader machen im Formular weiter.
    useEffect(() => { rahmen.current?.focus(); }, []);

    const aendern = (teil: Partial<IdsFormular>) => setFormular((alt) => ({ ...alt, ...teil }));

    const lieferantGewaehlt = (id: number, name: string) => {
        const vorhanden = zugaenge.find((z) => z.lieferantId === id);
        if (vorhanden) setStart(formularAus(vorhanden));
        setFormular(vorhanden ? formularAus(vorhanden) : { ...formular, lieferantId: id, lieferantName: name });
    };

    const speichern = async () => {
        if (formular.lieferantId == null) return;
        setSpeichert(true);
        try {
            await speichereIdsZugang(formular.lieferantId, fuerServer(formular));
            toast.success(`Shop-Zugang für ${formular.lieferantName} gespeichert.`);
            onGespeichert();
        } catch (e) {
            toast.error(fehlerText(e, 'Der Shop-Zugang konnte nicht gespeichert werden.'));
            setSpeichert(false);
        }
    };

    const titel = formular.bestehend ? `Shop-Zugang für ${formular.lieferantName} bearbeiten` : 'Neuer Shop-Zugang';
    return (
        <div ref={rahmen} role="group" aria-label={titel} tabIndex={-1} className="focus:outline-none">
            <ThemenKarte
                icon={<Store aria-hidden="true" className="h-5 w-5 text-rose-600" />}
                titel={titel}
                satz="Die Daten bekommst du vom Lieferanten. Die Feldnamen in Klammern stehen so auf dem Zugangsblatt."
                fuss={(
                    <KartenFuss geaendert={!gleichesFormular(formular, start)} speichert={speichert} onSpeichern={() => void speichern()}
                        gesperrt={pruefeFormular(formular, verschluesselung)} was="dem Shop-Zugang"
                        weitere={<Button variant="outline" onClick={onAbbrechen} disabled={speichert}>Abbrechen</Button>} />
                )}
            >
                <fieldset disabled={speichert} className="min-w-0 space-y-5">
                    {!formular.bestehend && (
                        <LieferantZeile name={formular.lieferantId ? formular.lieferantName : null} onWaehlen={() => setSucheOffen(true)} />
                    )}
                    <div>
                        <div className="mb-1.5 flex items-center gap-1">
                            <p className="text-sm text-slate-800">Verfahren</p>
                            <VerfahrenInfo />
                        </div>
                        <SegmentAuswahl
                            beschriftung="Verfahren"
                            wert={formular.protokoll}
                            onChange={(wert) => aendern({ protokoll: wert as IdsProtokoll })}
                            optionen={IDS_PROTOKOLLE.map((p) => ({ wert: p.wert, text: p.text }))}
                        />
                    </div>
                    <div>
                        <div className="mb-1.5 flex items-center gap-1">
                            <Label htmlFor="ids-shop-url" className="mb-0">Shop-Adresse (URL)</Label>
                            <ShopAdresseInfo />
                        </div>
                        <Input id="ids-shop-url" value={formular.shopUrl} onChange={(e) => aendern({ shopUrl: e.target.value })}
                            placeholder="https://…" autoComplete="off" inputMode="url" />
                    </div>
                    <div className="grid items-end gap-4 md:grid-cols-3">
                        <div>
                            <Label htmlFor="ids-kundennummer">Kundennummer (kndnr)</Label>
                            <Input id="ids-kundennummer" value={formular.kundennummer} onChange={(e) => aendern({ kundennummer: e.target.value })}
                                placeholder="beim Lieferanten" autoComplete="off" />
                        </div>
                        <div>
                            <Label htmlFor="ids-benutzer">Benutzername (name_kunde)</Label>
                            <Input id="ids-benutzer" value={formular.benutzername} onChange={(e) => aendern({ benutzername: e.target.value })}
                                placeholder="Shop-Anmeldung" autoComplete="off" />
                        </div>
                        <PasswordField
                            id="ids-passwort"
                            label="Passwort (pw_kunde)"
                            value={formular.passwort}
                            onChange={(passwort) => aendern({ passwort })}
                            isSet={formular.passwortGesetzt}
                            placeholder="Shop-Passwort"
                            disabled={!verschluesselung}
                            beschreibungId={!verschluesselung ? 'ids-passwort-gesperrt' : undefined}
                            info={<ShopPasswortInfo />}
                        />
                    </div>
                    {!verschluesselung && (
                        <p id="ids-passwort-gesperrt" className="text-xs text-amber-800">
                            Passwort gesperrt, bis der Verschlüsselungsschlüssel eingerichtet ist (siehe Hinweis oben).
                        </p>
                    )}
                    <div>
                        <Schalter an={formular.aktiv} onChange={(aktiv) => aendern({ aktiv })} beschriftung="Zugang aktiv" beschreibungId="ids-zugang-aktiv-hinweis" />
                        <p id="ids-zugang-aktiv-hinweis" className="mt-1 text-xs text-slate-500">
                            Aus: Dieser Shop erscheint nicht im Dokumenteditor, die Daten bleiben gespeichert.
                        </p>
                    </div>
                    <p className="text-xs text-slate-500">Die Rücksprung-Adresse (hookurl) setzt das Programm bei jedem Shop-Besuch selbst.</p>
                </fieldset>
            </ThemenKarte>
            <LieferantSearchModal
                isOpen={sucheOffen}
                onClose={() => setSucheOffen(false)}
                onSelect={(l) => lieferantGewaehlt(l.id, l.lieferantenname)}
                currentLieferantId={formular.lieferantId ?? undefined}
            />
        </div>
    );
}

function LieferantZeile({ name, onWaehlen }: { name: string | null; onWaehlen: () => void }) {
    return (
        <div>
            <p className="mb-1.5 text-sm text-slate-800">Lieferant</p>
            <div className="flex flex-wrap items-center gap-3">
                <span className={name ? 'font-medium text-slate-900' : 'text-sm text-slate-500'}>{name ?? 'Noch kein Lieferant gewählt'}</span>
                <Button variant="outline" size="sm" onClick={onWaehlen}>
                    <Truck aria-hidden="true" className="h-4 w-4" />
                    {name ? 'Lieferant wechseln' : 'Lieferant wählen'}
                </Button>
            </div>
        </div>
    );
}
