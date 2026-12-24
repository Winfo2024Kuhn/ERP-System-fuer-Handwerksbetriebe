import { useId } from 'react';
import { ColorInput } from '../../../components/ui/color-input';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import type { useFirmenLogo } from '../useFirmenLogo';
import { FirmaKarte } from './FirmaKarte';
import { FirmenLogo } from './FirmenLogo';
import type { FirmaEntwurfSteuerung } from './firmaEntwurfSteuerung';

interface Props {
    entwurf: FirmaEntwurfSteuerung;
    /** Liegt auf Seitenebene, damit das Bild nach einem Themenwechsel aktuell bleibt. */
    logo: ReturnType<typeof useFirmenLogo>;
}

/** Thema „Logo und Firmenfarbe“: Das Logo wirkt sofort, die Farbe erst mit „Speichern“. */
export function LogoThema({ entwurf, logo }: Props) {
    const { firma, aendern } = entwurf;
    const id = useId();
    return (
        <FirmaKarte titel="Logo und Firmenfarbe" entwurf={entwurf}>
            <div className="grid items-start gap-8 lg:grid-cols-2">
                <FirmenLogo
                    logoSrc={logo.logoSrc}
                    hatLogo={!!firma.logoDateiname}
                    laedtHoch={logo.laedtHoch}
                    onHochladen={file => void logo.hochladen(file)}
                    onLoeschen={() => void logo.loeschen()}
                />
                <section aria-labelledby={`${id}-farbe`}>
                    <div className="mb-3 flex items-center gap-1">
                        <h4 id={`${id}-farbe`} className="text-sm font-semibold text-slate-900">Firmenfarbe</h4>
                        <HintergrundInfo
                            titel="Firmenfarbe"
                            hintergrund="Akzentfarbe auf Rechnungen (Fortschrittsbalken im Abrechnungsstand und kleine Nettobeträge) und in den PDF-Berichten: Überschriften, Tabellenköpfe und hervorgehobene Werte im Report Centre, bei Belegen, im Kassenbuch, bei Bestellungen, in Projekt-Auswertung, Projektliste und Stückliste."
                            wirkung="Ist das Feld leer, bleibt es beim bisherigen Rot."
                        />
                    </div>
                    <div className="flex items-center gap-2">
                        <ColorInput
                            aria-label="Firmenfarbe wählen"
                            value={/^#[0-9a-fA-F]{6}$/.test(firma.firmenfarbe || '') ? firma.firmenfarbe : '#500010'}
                            onChange={firmenfarbe => aendern({ firmenfarbe })}
                            className="shrink-0"
                        />
                        <Input
                            aria-label="Firmenfarbe als Hex-Wert"
                            aria-describedby={`${id}-farbe-hinweis`}
                            value={firma.firmenfarbe || ''}
                            onChange={e => aendern({ firmenfarbe: e.target.value })}
                            placeholder="#500010"
                            className="max-w-40 font-mono"
                        />
                    </div>
                    <p id={`${id}-farbe-hinweis`} className="mt-1 text-xs text-slate-600">Leer lassen für das bisherige Rot.</p>
                </section>
            </div>
        </FirmaKarte>
    );
}
