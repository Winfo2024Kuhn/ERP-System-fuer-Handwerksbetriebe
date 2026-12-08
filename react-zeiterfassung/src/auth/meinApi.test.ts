import { describe, expect, it } from 'vitest'
import { meinAdresse } from './meinApi'

describe('meinAdresse', () => {
  it('baut die Adressen der eigenen Daten ohne Code', () => {
    expect(meinAdresse('profil')).toBe('/api/zeiterfassung/mein/profil')
    expect(meinAdresse('arbeitsgaenge')).toBe('/api/zeiterfassung/mein/arbeitsgaenge')
    expect(meinAdresse('aktiv')).toBe('/api/zeiterfassung/mein/aktiv')
    expect(meinAdresse('heute')).toBe('/api/zeiterfassung/mein/heute')
    expect(meinAdresse('urlaubsverfall')).toBe('/api/zeiterfassung/mein/urlaubsverfall')
    expect(meinAdresse('buchungszeitfenster')).toBe('/api/zeiterfassung/mein/buchungszeitfenster')
    expect(meinAdresse('langzeitkrankmeldung')).toBe('/api/zeiterfassung/mein/langzeitkrankmeldung')
  })

  it('hängt Abfrageparameter kodiert an und lässt leere weg', () => {
    expect(meinAdresse('saldo', { jahr: 2026, monat: 3, gesamtBisHeute: undefined })).toBe('/api/zeiterfassung/mein/saldo?jahr=2026&monat=3')
    expect(meinAdresse('saldo', { gesamtBisHeute: true })).toBe('/api/zeiterfassung/mein/saldo?gesamtBisHeute=true')
    expect(meinAdresse('buchungen', { datum: '2026-12-08&x=1' })).toBe('/api/zeiterfassung/mein/buchungen?datum=2026-12-08%26x%3D1')
    expect(meinAdresse('heute', { leer: null })).toBe('/api/zeiterfassung/mein/heute')
  })
})
