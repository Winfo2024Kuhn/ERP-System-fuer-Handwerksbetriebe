import { zielGroesse } from '../../lib/fotoUpload'

/** Reicht für die Karte in der Liste und den kleinen Platz neben der Meldung. */
const LANGE_KANTE = 480

/**
 * Kleines JPEG der ersten Seite für die Liste, damit das große Bild sofort losgelassen werden
 * kann. Klappt das Verkleinern nicht, gibt es kein Bild. Der Scan selbst ist davon unberührt.
 */
export async function kleinesBild(bild: Blob | null): Promise<Blob | null> {
    if (!bild || typeof createImageBitmap !== 'function') return null
    let bitmap: ImageBitmap | null = null
    try {
        bitmap = await createImageBitmap(bild)
        const { breite, hoehe } = zielGroesse(bitmap.width, bitmap.height, LANGE_KANTE)
        const canvas = document.createElement('canvas')
        canvas.width = breite
        canvas.height = hoehe
        canvas.getContext('2d')?.drawImage(bitmap, 0, 0, breite, hoehe)
        const klein = await new Promise<Blob | null>(fertig => canvas.toBlob(fertig, 'image/jpeg', 0.75))
        // iOS gibt den Bildspeicher eines Canvas erst frei, wenn er leer ist.
        canvas.width = 0
        canvas.height = 0
        return klein
    } catch {
        return null
    } finally {
        bitmap?.close()
    }
}
