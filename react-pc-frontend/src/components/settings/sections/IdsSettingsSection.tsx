import { useState } from 'react';
import { AlertTriangle, Plus, ShoppingCart } from 'lucide-react';
import { fehlerText } from '../../../lib/apiFehler';
import { entferneIdsZugang, ladeIdsEinstellungen, speichereIdsGrundschalter, type IdsZugang } from '../../ids/api';
import { Button } from '../../ui/button';
import { useConfirm } from '../../ui/confirm-dialog';
import { Schalter } from '../../ui/schalter';
import { useToast } from '../../ui/toast';
import type { BereichProps } from '../BereichThemen';
import { EinstellungsKarte } from '../EinstellungsKarte';
import { useEinstellung } from '../useEinstellung';
import { IdsInfo } from './ids/idsInfos';
import { ShopZugaengeListe } from './ids/ShopZugaengeListe';
import { ShopZugangKarte } from './ids/ShopZugangKarte';

/**
 * Einrichtung der Lieferanten-Shops (IDS), nur für Administratoren: ein
 * Grundschalter für alle und je Lieferant ein Shop-Zugang. Das Passwort kommt
 * nie vom Server zurück, angezeigt wird nur „gesetzt“.
 */
export function IdsSettingsSection({ onSaved }: BereichProps) {
    const toast = useToast();
    const confirm = useConfirm();
    const einstellung = useEinstellung('ids', ladeIdsEinstellungen, 'Die Einstellungen der Lieferanten-Shops konnten nicht geladen werden.');
    const [schalterSpeichert, setSchalterSpeichert] = useState(false);
    /** Offenes Formular; `zugang: null` = neuer Zugang. */
    const [formular, setFormular] = useState<{ zugang: IdsZugang | null } | null>(null);
    const [loeschtId, setLoeschtId] = useState<number | null>(null);
    const stand = einstellung.wert;

    const grundschalter = async (aktiv: boolean) => {
        setSchalterSpeichert(true);
        try {
            einstellung.setWert(await speichereIdsGrundschalter(aktiv));
            toast.success(aktiv ? 'Lieferanten-Shops eingeschaltet.' : 'Lieferanten-Shops ausgeschaltet.');
            onSaved?.();
        } catch (e) {
            toast.error(fehlerText(e, 'Der Schalter konnte nicht gespeichert werden.'));
        } finally {
            setSchalterSpeichert(false);
        }
    };

    const geaendert = () => {
        einstellung.neuLaden();
        onSaved?.();
    };

    const loeschen = async (zugang: IdsZugang) => {
        const ok = await confirm({
            title: 'Shop-Zugang löschen?',
            message: `Der Zugang zum Shop von ${zugang.lieferantName} wird gelöscht, samt gespeichertem Passwort. Der Lieferant selbst und seine Artikel bleiben erhalten.`,
            confirmLabel: 'Löschen',
            cancelLabel: 'Behalten',
            variant: 'danger',
        });
        if (!ok) return;
        setLoeschtId(zugang.lieferantId);
        try {
            await entferneIdsZugang(zugang.lieferantId);
            toast.success(`Shop-Zugang für ${zugang.lieferantName} gelöscht.`);
            geaendert();
        } catch (e) {
            toast.error(fehlerText(e, 'Der Shop-Zugang konnte nicht gelöscht werden.'));
        } finally {
            setLoeschtId(null);
        }
    };

    if (stand && formular) {
        return (
            <div className="space-y-4">
                {!stand.verschluesselungEingerichtet && <SchluesselFehlt />}
                <ShopZugangKarte
                    zugang={formular.zugang}
                    zugaenge={stand.zugaenge}
                    verschluesselung={stand.verschluesselungEingerichtet}
                    onAbbrechen={() => setFormular(null)}
                    onGespeichert={() => { setFormular(null); geaendert(); }}
                />
            </div>
        );
    }

    return (
        <EinstellungsKarte
            icon={<ShoppingCart aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            titel="Lieferanten-Shops (IDS)"
            info={<IdsInfo />}
            satz="Material direkt im Online-Shop des Lieferanten abrufen und in Angebote und Rechnungen übernehmen, mit deinen Einkaufspreisen."
            // Beim Neuladen nach dem Speichern bleibt die Liste stehen.
            stand={{ ...einstellung, laedt: einstellung.laedt && !stand }}
            aktion={stand && (
                <Button variant="outline" onClick={() => setFormular({ zugang: null })}>
                    <Plus aria-hidden="true" className="h-4 w-4" />
                    Shop-Zugang hinzufügen
                </Button>
            )}
        >
            {stand && (
                <>
                    {!stand.verschluesselungEingerichtet && <SchluesselFehlt />}
                    <div>
                        <Schalter
                            an={stand.aktiv}
                            onChange={(an) => void grundschalter(an)}
                            disabled={schalterSpeichert}
                            beschriftung="Lieferanten-Shops im Dokumenteditor anbieten"
                            beschreibungId="ids-schalter-hinweis"
                        />
                        <p id="ids-schalter-hinweis" className="mt-1 text-xs text-slate-500">
                            Wird sofort gespeichert. Aus: Der Knopf „Aus Lieferanten-Shop“ ist für alle ausgeblendet, die Zugänge bleiben erhalten.
                        </p>
                    </div>
                    <div>
                        <h4 className="mb-2 text-sm font-semibold text-slate-900">Shop-Zugänge</h4>
                        <ShopZugaengeListe zugaenge={stand.zugaenge} loeschtId={loeschtId}
                            onBearbeiten={(zugang) => setFormular({ zugang })} onLoeschen={(zugang) => void loeschen(zugang)} />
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
                <span className="font-semibold">Passwörter können noch nicht gespeichert werden.</span>{' '}
                Dafür fehlt der Verschlüsselungsschlüssel in der Server-Konfiguration, derselbe wie für die E-Mail-Postfächer
                (<code className="rounded bg-amber-100 px-1 font-mono text-xs">mail.credentials.encryption-key</code>). Bitte zuerst eintragen lassen.
            </p>
        </div>
    );
}
