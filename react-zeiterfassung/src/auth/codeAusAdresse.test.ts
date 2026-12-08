import { describe, expect, it } from 'vitest'
import { codeAusAdresse, codeAusScan } from './codeAusAdresse'

const CODE = '00000000-0000-4000-8000-000000000001'

describe('codeAusAdresse', () => {
  it('liest den Code aus dem Fragment und nimmt ihn aus der Adresse', () => {
    expect(codeAusAdresse(`https://erp.example/zeiterfassung/#token=${CODE}`))
      .toEqual({ code: CODE, bereinigt: '/zeiterfassung/' })
  })

  it('liest alte QR-Codes mit ?token= als Rückfall und lässt andere Parameter stehen', () => {
    expect(codeAusAdresse(`https://erp.example/zeiterfassung/?token=${CODE}&x=1`))
      .toEqual({ code: CODE, bereinigt: '/zeiterfassung/?x=1' })
  })

  it('bevorzugt das Fragment und entfernt beide Stellen', () => {
    expect(codeAusAdresse(`https://erp.example/zeiterfassung/?token=alt#token=${CODE}`))
      .toEqual({ code: CODE, bereinigt: '/zeiterfassung/' })
  })

  it('behält übrige Teile des Fragments', () => {
    expect(codeAusAdresse(`https://erp.example/zeiterfassung/#token=${CODE}&ansicht=1`))
      .toEqual({ code: CODE, bereinigt: '/zeiterfassung/#ansicht=1' })
  })

  it('kodiert den Code nur einmal aus', () => {
    expect(codeAusAdresse('https://erp.example/zeiterfassung/#token=a%2Bb').code).toBe('a+b')
  })

  it('liefert ohne Code nichts zu bereinigen, auch bei leerem Code', () => {
    expect(codeAusAdresse('https://erp.example/zeiterfassung/projekte?id=3#oben')).toEqual({ code: null, bereinigt: null })
    expect(codeAusAdresse('https://erp.example/zeiterfassung/#token=')).toEqual({ code: null, bereinigt: '/zeiterfassung/' })
  })

  it('verkraftet kaputte Adressen', () => {
    expect(codeAusAdresse('kein link')).toEqual({ code: null, bereinigt: null })
  })
})

describe('codeAusScan', () => {
  it('nimmt den Code aus einem gescannten Link (Fragment oder alter ?token=)', () => {
    expect(codeAusScan(`https://erp.example/zeiterfassung/#token=${CODE}`)).toBe(CODE)
    expect(codeAusScan(`https://erp.example/zeiterfassung/?token=${CODE}`)).toBe(CODE)
  })

  it('nimmt den gescannten Text selbst, wenn er kein Link mit Code ist', () => {
    expect(codeAusScan(`  ${CODE}  `)).toBe(CODE)
    expect(codeAusScan('https://erp.example/zeiterfassung/')).toBe('https://erp.example/zeiterfassung/')
  })
})
