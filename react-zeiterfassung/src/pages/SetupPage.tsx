import { useState, useEffect, useRef } from 'react'
import { Camera, ChevronDown, Keyboard, X } from 'lucide-react'
import { Html5Qrcode } from 'html5-qrcode'
import { codeAusScan } from '../auth/codeAusAdresse'
import { AnmeldeHinweise } from '../features/anmeldung/AnmeldeHinweise'
import { KNOPF_GEFUELLT, KNOPF_NEUTRAL, KNOPF_UMRISS } from '../features/anmeldung/anmeldeKnopf'
import { AppAblegen } from '../features/anmeldung/AppAblegen'
import { CodeEingabe } from '../features/anmeldung/CodeEingabe'
import { QrCodeSchritte } from '../features/anmeldung/QrCodeSchritte'
import { cn } from '../lib/utils'

interface SetupPageProps {
    error?: string | null
    retryAt?: number
    /** Der Server hat den gespeicherten Code abgelehnt (im Büro ersetzt oder Mitarbeiter deaktiviert). */
    abgemeldet?: boolean
    onTokenScanned?: (token: string) => void
}

export default function SetupPage({ error, retryAt = 0, abgemeldet = false, onTokenScanned }: SetupPageProps) {
    const [now, setNow] = useState(Date.now)
    const secondsRemaining = Math.max(0, Math.ceil((retryAt - now) / 1000))
    useEffect(() => {
        if (!retryAt) return
        const timer = window.setInterval(() => setNow(Date.now()), 200)
        return () => window.clearInterval(timer)
    }, [retryAt])
    const [processing, setProcessing] = useState(false)
    // Schlägt die Anmeldung fehl (ungültiger Token, Server nicht erreichbar), meldet
    // App.tsx das über `error`. Der Spinner "Anmeldung wird verarbeitet..." darf dann
    // nicht stehen bleiben – beim nächsten Versuch setzt App.tsx `error` wieder auf null.
    const zeigeSpinner = processing && !error && secondsRemaining === 0
    const [showManualInput, setShowManualInput] = useState(false)
    const [manualToken, setManualToken] = useState('')
    const [tokenSichtbar, setTokenSichtbar] = useState(false)
    const [scanning, setScanning] = useState(false)
    const [scanError, setScanError] = useState<string | null>(null)
    const scannerRef = useRef<Html5Qrcode | null>(null)

    const stopScanner = async () => {
        if (scannerRef.current) {
            try {
                const state = scannerRef.current.getState()
                // State 2 = SCANNING, state 3 = PAUSED
                if (state === 2 || state === 3) {
                    await scannerRef.current.stop()
                }
                scannerRef.current.clear()
            } catch { /* ignore cleanup errors */ }
            scannerRef.current = null
        }
    }

    useEffect(() => {
        return () => {
            stopScanner()
        }
    }, [])

    const startScanner = async () => {
        if (Date.now() < retryAt) return
        setScanError(null)
        setScanning(true)
        setShowManualInput(false)

        // Wait for DOM element to be rendered
        await new Promise(resolve => setTimeout(resolve, 150))

        try {
            const scanner = new Html5Qrcode('qr-reader')
            scannerRef.current = scanner

            await scanner.start(
                { facingMode: 'environment' },
                { fps: 10, qrbox: { width: 250, height: 250 } },
                (decodedText) => {
                    // Code aus dem Link (#token=…, alte QR-Codes ?token=…) oder der Text selbst.
                    const token = codeAusScan(decodedText)

                    stopScanner().then(() => {
                        setScanning(false)
                        setProcessing(true)
                        if (onTokenScanned) onTokenScanned(token)
                    })
                },
                () => { /* ignore per-frame decode errors */ }
            )
        } catch (err) {
            console.error('Camera error:', err)
            setScanning(false)
            setScanError('Kamera konnte nicht geöffnet werden. Bitte Kamera-Berechtigung erteilen oder den Code von Hand eingeben.')
        }
    }

    const handleStopScanner = async () => {
        await stopScanner()
        setScanning(false)
    }

    const handleManualSubmit = () => {
        if (Date.now() >= retryAt && manualToken.trim() && onTokenScanned) {
            setProcessing(true)
            onTokenScanned(manualToken.trim())
        }
    }

    if (zeigeSpinner) {
        return (
            <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-6">
                <div className="w-12 h-12 border-4 border-rose-600 border-t-transparent rounded-full motion-safe:animate-spin mb-4"></div>
                <p className="text-slate-700 text-lg">Anmeldung wird verarbeitet...</p>
            </div>
        )
    }

    if (scanning) {
        return (
            <div className="min-h-screen bg-black flex flex-col items-center justify-center">
                <div className="w-full max-w-sm">
                    <div className="flex items-center justify-between px-4 py-3">
                        <p className="text-white font-medium">QR-Code scannen</p>
                        <button
                            type="button"
                            onClick={handleStopScanner}
                            title="Scanner schließen"
                            aria-label="Scanner schließen"
                            className="w-11 h-11 bg-white/20 hover:bg-white/30 rounded-full flex items-center justify-center transition-colors"
                        >
                            <X className="w-5 h-5 text-white" />
                        </button>
                    </div>
                    <div id="qr-reader" className="w-full" />
                    <p className="text-white/60 text-sm text-center mt-4 px-4">
                        Halte die Kamera auf den QR-Code deines Profils
                    </p>
                </div>
            </div>
        )
    }

    return (
        // #root scrollt nicht selbst. Der innere Block ist mindestens bildschirmhoch: Kurzer
        // Inhalt steht mittig, langer wächst nach unten und wird oben nicht abgeschnitten.
        <div className="h-full overflow-y-auto bg-slate-50">
            <div className="safe-area-top flex min-h-full flex-col items-center justify-center px-4 pb-8">
                <div className="w-full max-w-md space-y-4">
                    <header className="text-center">
                        {/* Das Bild hat rundum 20 % weißen Rand: auf das eigentliche Symbol (77 px) beschnitten. */}
                        <img
                            src={`${import.meta.env.BASE_URL}pwa-192x192.png`}
                            alt=""
                            className="mx-auto -mt-6 -mb-3 h-32 w-32 [clip-path:inset(20.5%_round_16px)]"
                        />
                        <h1 className="text-2xl font-bold text-slate-900">Handwerkerprogramm</h1>
                        <p className="mt-1 text-balance text-slate-600">Melde dich mit deinem persönlichen QR-Code an.</p>
                    </header>

                    <AnmeldeHinweise abgemeldet={abgemeldet} anmeldeFehler={error} kameraFehler={scanError} />

                    <div className="space-y-3 rounded-lg border border-rose-100 bg-white p-4 shadow-lg sm:p-6">
                        {secondsRemaining > 0 && (
                            <p role="status" aria-live="polite" className="text-center text-sm tabular-nums text-slate-700">
                                Erneuter Versuch in {secondsRemaining} {secondsRemaining === 1 ? 'Sekunde' : 'Sekunden'}.
                            </p>
                        )}

                        <button
                            type="button"
                            onClick={startScanner}
                            disabled={secondsRemaining > 0}
                            title={secondsRemaining > 0 ? `Bitte noch ${secondsRemaining} Sekunden warten` : undefined}
                            className={showManualInput ? KNOPF_UMRISS : KNOPF_GEFUELLT}
                        >
                            <Camera className="h-5 w-5 shrink-0" aria-hidden="true" />
                            {/* Auf schmalen Handys kleiner, damit der Text in einer Zeile neben dem Symbol bleibt. */}
                            <span className="max-[389px]:text-sm">Kamera öffnen &amp; QR-Code scannen</span>
                        </button>

                        <button
                            type="button"
                            onClick={() => setShowManualInput(!showManualInput)}
                            aria-expanded={showManualInput}
                            className={KNOPF_NEUTRAL}
                        >
                            <Keyboard className="h-4 w-4 shrink-0" aria-hidden="true" />
                            Code von Hand eingeben
                            <ChevronDown className={cn('h-4 w-4 shrink-0', showManualInput && 'rotate-180')} aria-hidden="true" />
                        </button>

                        {showManualInput && (
                            <CodeEingabe
                                code={manualToken}
                                onCodeChange={setManualToken}
                                sichtbar={tokenSichtbar}
                                onSichtbarChange={setTokenSichtbar}
                                wartezeit={secondsRemaining}
                                onAnmelden={handleManualSubmit}
                            />
                        )}

                        <p className="text-center text-sm text-slate-600">Danach bist du dauerhaft angemeldet.</p>
                    </div>

                    <AppAblegen />

                    {!showManualInput && <QrCodeSchritte />}
                </div>
            </div>
        </div>
    )
}
