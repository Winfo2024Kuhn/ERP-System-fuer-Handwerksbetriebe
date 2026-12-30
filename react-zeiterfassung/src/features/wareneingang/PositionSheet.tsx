import { useId, useRef, useState } from 'react'
import { ChevronDown, Trash2 } from 'lucide-react'
import { Auswahl } from '../../components/Auswahl'
import { DecimalInput } from '../../components/ui/decimal-input'
import { Drawer, DrawerContent, DrawerDescription, DrawerFooter, DrawerHeader, DrawerTitle } from '../../components/ui/drawer'
import { GEFAHRKNOPF, HAUPTKNOPF, ZWEITKNOPF } from '../../components/ui/knoepfe'
import VoiceInputButton from '../../components/VoiceInputButton'
import { FotoAuswahl } from './FotoAuswahl'
import type { EntwurfsFoto } from './fotoWarteschlange'
import { MANGEL_TEXT, MAX_BEMERKUNG, mengeText, mitAngekommen, mitLautLieferschein, mitMangel, pruefe, type PositionsEingabe } from './kontrolle'
import type { Mangel, Position } from './wareneingang'

const FELD = 'min-h-12 w-full rounded-lg border border-slate-200 bg-white px-3 text-base text-slate-900 outline-none focus:ring-2 focus:ring-rose-500'
type Wahl = Mangel | 'KEINER'

interface Props {
    position: Position | null
    /** Bisherige Eingabe oder die Vorbelegung. */
    anfang: PositionsEingabe
    /** Eine ergänzte Position, die schon in der Liste steht, lässt sich wieder entfernen. */
    entfernbar: boolean
    fotos: EntwurfsFoto[]
    freieFotos: number
    onFotos: (dateien: File[]) => Promise<string[]>
    onFotosEntfernen: (ids: string[]) => void
    onUebernehmen: (eingabe: PositionsEingabe) => void
    onEntfernen: () => void
    onSchliessen: () => void
}

/** Eine Position genauer ansehen: Mangel, Menge, Fotos, Bemerkung und falsch Gelesenes berichtigen. */
export function PositionSheet({ position, anfang, entfernbar, fotos, freieFotos, onFotos, onFotosEntfernen, onUebernehmen, onEntfernen, onSchliessen }: Props) {
    const [eingabe, setEingabe] = useState(anfang)
    const [geprueft, setGeprueft] = useState(false)
    const [berichtigen, setBerichtigen] = useState(false)
    /** Erst in diesem Sheet gemachte Fotos. „Abbrechen“ nimmt sie wieder mit. */
    const [neueFotos, setNeueFotos] = useState<string[]>([])
    const inhalt = useRef<HTMLDivElement>(null)
    const feldId = useId()
    const fehler = geprueft ? pruefe(eingabe, position) : {}
    const geaendert = eingabe !== anfang || neueFotos.length > 0
    const setze = (teil: Partial<PositionsEingabe>) => setEingabe(alt => ({ ...alt, ...teil }))

    const brichAb = () => {
        if (neueFotos.length > 0) onFotosEntfernen(neueFotos)
        onSchliessen()
    }
    const uebernimm = () => {
        const maengel = pruefe(eingabe, position)
        if (Object.keys(maengel).length > 0) {
            setGeprueft(true)
            if (maengel.lautLieferschein || maengel.bezeichnung) setBerichtigen(true)
            // Das erste Feld mit Fehler ins Bild holen, sobald der Satz dazu dasteht.
            requestAnimationFrame(() => inhalt.current?.querySelector('[role="alert"]')?.scrollIntoView({ block: 'center' }))
            return
        }
        onUebernehmen(eingabe)
        onSchliessen()
    }

    const bezeichnung = (
        <div>
            <label htmlFor={`${feldId}-name`} className="mb-1 block text-sm font-medium text-slate-700">Bezeichnung</label>
            <input
                id={`${feldId}-name`} value={eingabe.bezeichnung} maxLength={500} onChange={e => setze({ bezeichnung: e.target.value })}
                placeholder={eingabe.ergaenzt ? 'z. B. Rundrohr 42,4 x 2,6' : undefined}
                aria-invalid={fehler.bezeichnung ? true : undefined} aria-describedby={fehler.bezeichnung ? `${feldId}-name-fehler` : undefined} className={FELD}
            />
            {fehler.bezeichnung && <p id={`${feldId}-name-fehler`} role="alert" className="mt-1 text-sm text-rose-700">{fehler.bezeichnung}</p>}
        </div>
    )
    const lautLieferschein = (
        <DecimalInput
            label={`Menge laut Lieferschein${eingabe.einheit && !eingabe.ergaenzt ? ` (${eingabe.einheit})` : ''}`}
            value={eingabe.lautLieferschein} error={fehler.lautLieferschein} onChange={text => setEingabe(alt => mitLautLieferschein(alt, text))}
        />
    )

    return (
        <Drawer open onOpenChange={offen => { if (!offen) brichAb() }} dismissible={!geaendert}>
            <DrawerContent
                aria-describedby={undefined}
                onPointerDownOutside={e => { if ((e.target as Element).closest?.('[data-ueber-sheet], [data-mobile-toasts]')) e.preventDefault() }}
            >
                <DrawerHeader className="border-b border-slate-200">
                    <DrawerTitle className="hyphens-auto break-words">{eingabe.ergaenzt ? 'Position hinzufügen' : anfang.bezeichnung}</DrawerTitle>
                    <DrawerDescription className="text-slate-600">
                        {position
                            ? [position.bestellt !== null && `Bestellt: ${mengeText(position.bestellt, position.bestelltEinheit ?? position.einheit)}`, `Laut Lieferschein: ${mengeText(position.lautLieferschein, position.einheit)}`].filter(Boolean).join(' · ')
                            : 'Für Ware, die das Programm nicht gelesen hat.'}
                    </DrawerDescription>
                </DrawerHeader>

                <div ref={inhalt} className="min-h-0 flex-1 space-y-5 overflow-y-auto px-5 py-4">
                    {eingabe.ergaenzt && bezeichnung}
                    <Auswahl<Wahl>
                        name="Ist die Ware in Ordnung?"
                        optionen={[{ wert: 'KEINER', text: 'In Ordnung' }, ...Object.entries(MANGEL_TEXT).map(([wert, text]) => ({ wert: wert as Wahl, text }))]}
                        wert={eingabe.mangel ?? 'KEINER'}
                        onWahl={wahl => setEingabe(alt => mitMangel(alt, wahl === 'KEINER' ? null : wahl))}
                    />
                    <div className={eingabe.ergaenzt ? 'grid grid-cols-[1fr_6rem] gap-3' : ''}>
                        <DecimalInput
                            label={`Angekommen${eingabe.einheit && !eingabe.ergaenzt ? ` (${eingabe.einheit})` : ''}`}
                            value={eingabe.angekommen} error={fehler.angekommen} onChange={text => setEingabe(alt => mitAngekommen(alt, position, text))}
                        />
                        {eingabe.ergaenzt && (
                            <div>
                                <label htmlFor={`${feldId}-einheit`} className="mb-1 block text-sm font-medium text-slate-700">Einheit</label>
                                <input id={`${feldId}-einheit`} value={eingabe.einheit} maxLength={20} onChange={e => setze({ einheit: e.target.value })} className={FELD} />
                            </div>
                        )}
                    </div>
                    {eingabe.ergaenzt && eingabe.mangel === 'MENGE_FALSCH' && lautLieferschein}

                    <section aria-label="Fotos" className="space-y-2">
                        <h3 className="text-sm font-medium text-slate-700">Fotos</h3>
                        <FotoAuswahl
                            fotos={fotos} frei={freieFotos}
                            onNeu={dateien => onFotos(dateien).then(ids => { setNeueFotos(alt => [...alt, ...ids]) })}
                            onEntfernen={id => { setNeueFotos(alt => alt.filter(f => f !== id)); onFotosEntfernen([id]) }}
                        />
                    </section>

                    <div>
                        <label htmlFor={`${feldId}-bemerkung`} className="mb-1 block text-sm font-medium text-slate-700">Bemerkung</label>
                        <textarea
                            id={`${feldId}-bemerkung`} rows={2} maxLength={MAX_BEMERKUNG} value={eingabe.bemerkung} onChange={e => setze({ bemerkung: e.target.value })}
                            placeholder="z. B. 1 Rohr verbogen" className={`${FELD} resize-none py-2.5`}
                        />
                        {fehler.bemerkung && <p role="alert" className="mt-1 text-sm text-rose-700">{fehler.bemerkung}</p>}
                        <VoiceInputButton className="mt-2" feldName="Bemerkung" wert={eingabe.bemerkung} onErgebnis={text => setze({ bemerkung: text })} />
                    </div>

                    {!eingabe.ergaenzt && (
                        <div className="space-y-3 border-t border-slate-200 pt-3">
                            <button
                                type="button" aria-expanded={berichtigen} onClick={() => setBerichtigen(!berichtigen)}
                                className="flex min-h-12 w-full items-center justify-between rounded-lg text-left font-semibold text-slate-700 active:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                            >
                                Falsch gelesen? Berichtigen
                                <ChevronDown aria-hidden="true" className={`h-5 w-5 shrink-0 text-slate-500 ${berichtigen ? 'rotate-180' : ''}`} />
                            </button>
                            {berichtigen && <>{bezeichnung}{lautLieferschein}</>}
                        </div>
                    )}
                    {entfernbar && (
                        <button type="button" onClick={() => { onEntfernen(); onSchliessen() }} className={GEFAHRKNOPF}>
                            <Trash2 aria-hidden="true" className="h-5 w-5" />
                            Position entfernen
                        </button>
                    )}
                </div>

                <DrawerFooter className="flex-row border-t border-slate-200">
                    <button type="button" onClick={brichAb} className={`${ZWEITKNOPF} !min-h-14 !w-auto`}>Abbrechen</button>
                    <button type="button" onClick={uebernimm} className={`${HAUPTKNOPF} !w-auto flex-1`}>Übernehmen</button>
                </DrawerFooter>
            </DrawerContent>
        </Drawer>
    )
}
