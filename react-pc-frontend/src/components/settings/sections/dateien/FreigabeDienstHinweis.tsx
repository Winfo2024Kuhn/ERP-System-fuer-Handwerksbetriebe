import { HintergrundInfo } from '../../../ui/info-button';
import { FreigabeKasten } from './FreigabeKasten';

interface FreigabeDienstHinweisProps {
    /** Im Feld „Netzwerk-Adresse“ steht schon etwas: Der Ordner ist wohl anders freigegeben. */
    adresseEingetragen: boolean;
}

/**
 * Hinweis, wenn der Server nicht unter Windows läuft und der Dienst „Ordner-Freigabe“ nicht an ist.
 * Bewusst ohne Knopf: Einschalten lässt sich der Dienst nur auf dem Server.
 */
export function FreigabeDienstHinweis({ adresseEingetragen }: FreigabeDienstHinweisProps) {
    return (
        <FreigabeKasten
            titel="Ordner-Freigabe für Kollegen (optional)"
            info={(
                <HintergrundInfo
                    titel="Ordner-Freigabe für Kollegen"
                    hintergrund="Der Dienst gibt den Ordner mit Zeichnungen und Tabellen im eigenen Tailscale-Netz frei. Er meldet dem Programm seine Adresse von selbst."
                    wirkung="Mit der Freigabe öffnen alle dieselbe Datei direkt im Ordner. Ohne sie funktioniert alles andere wie gewohnt, auch Hochladen und Herunterladen."
                />
            )}
        >
            {adresseEingetragen ? (
                <p className="mt-1 max-w-[85ch] text-slate-600">
                    Oben steht schon eine Adresse. Passt sie, brauchst du hier nichts zu tun. Sonst bringt das ERP den
                    Dienst „Ordner-Freigabe“ mit. Einschalten kann ihn, wer euren Server betreut.
                </p>
            ) : (
                <>
                    <p className="mt-1 max-w-[85ch] text-slate-600">
                        Du brauchst sie nur, wenn ihr Zeichnungen und Tabellen direkt am PC öffnen wollt. Dafür bringt
                        das ERP den Dienst „Ordner-Freigabe“ mit. Einschalten kann den Dienst, wer euren Server betreut.
                        Sobald er läuft, steht hier die Adresse zum Eintragen.
                    </p>
                    <p className="mt-2 max-w-[85ch] text-slate-600">
                        Ist der Ordner bei euch schon anders freigegeben, trag oben diese Adresse ein.
                    </p>
                </>
            )}
        </FreigabeKasten>
    );
}
