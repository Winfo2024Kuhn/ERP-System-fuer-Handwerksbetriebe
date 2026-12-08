const FEHLER = 'Datei konnte nicht geöffnet werden.'

/**
 * Öffnet eine Datei, die nur mit Anmelde-Code abrufbar ist (z. B. ein Lieferschein-PDF).
 *
 * Ein einfaches `window.open(url)` schickt keinen Header mit, und der Code gehört nicht in
 * die Adresse. Deshalb lädt `fetch` die Datei (der Code kommt über `createMobileFetch` als
 * `X-Auth-Token`-Header) und das Fenster zeigt sie als `blob:`-Adresse an. Das Fenster wird
 * vor dem Laden geöffnet, solange der Tipp noch zählt; sonst blockt iOS es als Pop-up.
 */
export async function oeffneGeschuetzteDatei(
    url: string,
    senden: typeof fetch = fetch,
    imSelbenFenster: (adresse: string) => void = adresse => window.location.assign(adresse),
): Promise<void> {
    const fenster = window.open('', '_blank')
    try {
        const antwort = await senden(url)
        if (!antwort.ok) throw new Error(FEHLER)
        const adresse = URL.createObjectURL(await antwort.blob())
        if (fenster) fenster.location.href = adresse
        else imSelbenFenster(adresse)
        // Das Fenster braucht die Adresse nur zum Laden; danach Speicher freigeben.
        setTimeout(() => URL.revokeObjectURL(adresse), 60_000)
    } catch (fehler) {
        fenster?.close()
        throw fehler instanceof Error && fehler.message === FEHLER ? fehler : new Error(FEHLER)
    }
}
