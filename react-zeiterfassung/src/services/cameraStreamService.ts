/**
 * Modul-globaler MediaStream-Cache fuer die Scanner-Kamera.
 *
 * Hintergrund: Auf iOS PWA (Home-Bildschirm-Modus) wird die Kamera-Permission
 * NICHT pro Origin gespeichert — jeder neue `getUserMedia`-Aufruf kann erneut
 * einen Permission-Prompt ausloesen, selbst wenn der User vor wenigen Sekunden
 * zugestimmt hat. `react-webcam` ruft bei jedem Mount neu getUserMedia auf, was
 * im Beleg-Scanner-Workflow zu einem Prompt pro Modal-Oeffnung gefuehrt hat.
 *
 * Diese Schicht haelt den Stream, solange der Scanner offen ist (Zuschneiden,
 * Seitenuebersicht, weitere Seiten): nur EIN getUserMedia-Aufruf je Scan. Beim
 * Schliessen stoppt `useScanKamera` ihn ueber `releaseCameraStream`. Ein im
 * Hintergrund weiterlaufender 4K-Stream treibt das iPhone in den
 * Speichermangel, iOS laedt die App dann neu.
 */

let cachedStream: MediaStream | null = null
let pendingAcquire: Promise<MediaStream> | null = null

function streamIsLive(stream: MediaStream | null): stream is MediaStream {
    if (!stream) return false
    return stream.getVideoTracks().some(t => t.readyState === 'live')
}

function stoppe(stream: MediaStream): void {
    stream.getTracks().forEach(t => {
        try { t.stop() } catch { /* ignore */ }
    })
}

export async function acquireCameraStream(
    constraints: MediaStreamConstraints,
): Promise<MediaStream> {
    if (streamIsLive(cachedStream)) {
        return cachedStream
    }
    if (cachedStream && !streamIsLive(cachedStream)) {
        cachedStream = null
    }
    if (pendingAcquire) {
        return pendingAcquire
    }
    const anfrage: Promise<MediaStream> = navigator.mediaDevices
        .getUserMedia(constraints)
        .then(stream => {
            // Inzwischen geschlossen: Der Stream gehört niemandem mehr und liefe sonst ewig weiter.
            if (pendingAcquire !== anfrage) {
                stoppe(stream)
                throw new DOMException('Kamera wurde schon wieder geschlossen', 'AbortError')
            }
            cachedStream = stream
            return stream
        })
        .finally(() => {
            if (pendingAcquire === anfrage) pendingAcquire = null
        })
    pendingAcquire = anfrage
    return anfrage
}

export function getActiveCameraStream(): MediaStream | null {
    return streamIsLive(cachedStream) ? cachedStream : null
}

export function releaseCameraStream(): void {
    if (cachedStream) {
        stoppe(cachedStream)
        cachedStream = null
    }
    pendingAcquire = null
}
