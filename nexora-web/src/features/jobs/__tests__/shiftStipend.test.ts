import { describe, expect, it } from 'vitest'
import { JOB_SHIFT_OPTIONS, formatDuration, formatStipend, parseMoney, parseMonths, shiftLabel } from '../shiftStipend'

describe('formatStipend', () => {
  it('shows a range, a floor, a ceiling and "A combinar" when nothing is stated', () => {
    expect(formatStipend(1000.5, 1500)).toBe('R$ 1.000,50 a R$ 1.500,00')
    expect(formatStipend(1000, 1000)).toBe('R$ 1.000,00')
    expect(formatStipend(800, null)).toBe('a partir de R$ 800,00')
    expect(formatStipend(null, 2000)).toBe('até R$ 2.000,00')
    expect(formatStipend(null, null)).toBe('A combinar')
    expect(formatStipend(undefined, undefined)).toBe('A combinar')
  })
})

describe('shiftLabel and options', () => {
  it('labels every shift and says "Não informado" when absent', () => {
    expect(shiftLabel('MORNING')).toBe('Manhã')
    expect(shiftLabel(null)).toBe('Não informado')
    expect(JOB_SHIFT_OPTIONS.map((o) => o.value)).toEqual(['MORNING', 'AFTERNOON', 'EVENING', 'FULL_TIME', 'FLEXIBLE'])
  })
})

describe('parseMoney', () => {
  it('accepts a comma or dot decimal with up to 2 places and returns a number', () => {
    expect(parseMoney('1500')).toBe(1500)
    expect(parseMoney(' 1500,5 ')).toBe(1500.5)
    expect(parseMoney('1500.50')).toBe(1500.5)
    expect(parseMoney('0')).toBe(0)
  })

  it('returns null for blank and NaN for invalid values', () => {
    expect(parseMoney('')).toBeNull()
    expect(parseMoney('   ')).toBeNull()
    for (const bad of ['abc', '-5', '10,123', '1.500,00', '123456789', '1,2,3']) expect(Number.isNaN(parseMoney(bad))).toBe(true)
  })
})

describe('formatDuration', () => {
  it('says months in the singular and plural, and "Não informada" when absent', () => {
    expect(formatDuration(1)).toBe('1 mês')
    expect(formatDuration(6)).toBe('6 meses')
    expect(formatDuration(null)).toBe('Não informada')
    expect(formatDuration(undefined)).toBe('Não informada')
  })
})

describe('parseMonths', () => {
  it('accepts whole months from 1 to 60, null for blank and NaN for anything else', () => {
    expect(parseMonths('6')).toBe(6)
    expect(parseMonths(' 60 ')).toBe(60)
    expect(parseMonths('')).toBeNull()
    for (const bad of ['0', '61', '-1', '6,5', 'seis', '1e2']) expect(Number.isNaN(parseMonths(bad))).toBe(true)
  })
})
