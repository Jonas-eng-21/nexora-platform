import { describe, expect, it } from 'vitest'
import { emptyJobForm, formToJobRequest, jobToForm, validateJobForm, MAX_JOB_SKILLS } from '../jobForm'
import type { Job } from '../types'

const skill = (id: string, name = id) => ({ id, name })
const valid = () => ({
  ...emptyJobForm(), title: 'Estágio Backend', description: 'Atuar com APIs.', area: 'BACKEND', location: 'Garanhuns - PE',
  workModel: 'HYBRID', level: 'INTERNSHIP', required: [skill('s1', 'Java')], desired: [skill('s2', 'Docker')],
})

describe('validateJobForm', () => {
  it('accepts a complete job', () => {
    expect(validateJobForm(valid())).toEqual({})
  })
  it('requires title, description, area, work model, level and at least one required skill', () => {
    const errors = validateJobForm(emptyJobForm())
    for (const key of ['title', 'description', 'area', 'workModel', 'level', 'required']) expect(errors[key]).toBeTruthy()
  })
  it('limits lengths like the backend (150 / 5000 / 150)', () => {
    const errors = validateJobForm({ ...valid(), title: 'x'.repeat(151), description: 'x'.repeat(5001), location: 'x'.repeat(151) })
    expect(errors.title).toMatch(/150/)
    expect(errors.description).toMatch(/5\.?000/)
    expect(errors.location).toMatch(/150/)
  })
  it('does not allow the same skill as required and desired', () => {
    const errors = validateJobForm({ ...valid(), desired: [skill('s1', 'Java')] })
    expect(errors.desired).toMatch(/Java/)
  })
  it('caps each skill list at 30', () => {
    const many = Array.from({ length: MAX_JOB_SKILLS + 1 }, (_, i) => skill(`s${i}`))
    expect(validateJobForm({ ...valid(), required: many }).required).toMatch(/30/)
    expect(validateJobForm({ ...valid(), desired: many.map((s) => skill(`d${s.id}`)) }).desired).toMatch(/30/)
  })
})

describe('request mapping', () => {
  it('sends ids only, trimmed text, and omits the status so edits keep it', () => {
    const request = formToJobRequest({ ...valid(), title: '  Estágio Backend  ', location: '  ' })
    expect(request).toEqual({
      title: 'Estágio Backend', description: 'Atuar com APIs.', area: 'BACKEND', workModel: 'HYBRID', level: 'INTERNSHIP',
      requiredSkillIds: ['s1'], desiredSkillIds: ['s2'],
    })
    expect('status' in request).toBe(false)
  })
  it('loads an existing job into the form', () => {
    const job = {
      id: 'j1', companyId: 'c', companyName: 'ACME', title: 'T', description: 'D', area: 'DATA', location: 'Recife', workModel: 'REMOTE', level: 'JUNIOR',
      status: 'CLOSED', requiredSkills: [skill('a', 'SQL')], desiredSkills: [], createdAt: '', updatedAt: '', shift: 'EVENING', salaryMin: 1000.5, salaryMax: null, durationMonths: 6,
    } as Job
    expect(jobToForm(job)).toMatchObject({ title: 'T', area: 'DATA', workModel: 'REMOTE', level: 'JUNIOR', location: 'Recife', shift: 'EVENING', salaryMin: '1000,5', salaryMax: '', durationMonths: '6', required: [skill('a', 'SQL')], desired: [] })
  })

  it('sends shift and stipend only when valid and filled', () => {
    const request = formToJobRequest({ ...valid(), shift: 'MORNING', salaryMin: '1000,50', salaryMax: '' })
    expect(request).toMatchObject({ shift: 'MORNING', salaryMin: 1000.5 })
    expect('salaryMax' in request).toBe(false)
    const blank = formToJobRequest(valid())
    expect('shift' in blank || 'salaryMin' in blank || 'salaryMax' in blank).toBe(false)
  })

  it('validates the stipend values and the range', () => {
    expect(validateJobForm({ ...valid(), salaryMin: 'abc' }).salaryMin).toContain('valor válido')
    expect(validateJobForm({ ...valid(), salaryMax: '10,123' }).salaryMax).toContain('valor válido')
    expect(validateJobForm({ ...valid(), salaryMin: '2000', salaryMax: '1000' }).salaryMax).toContain('não pode ser maior')
    expect(validateJobForm({ ...valid(), salaryMin: '1000', salaryMax: '1000' })).toEqual({})
  })

  it('sends the duration as a number only when valid and filled, and validates it', () => {
    expect(formToJobRequest({ ...valid(), durationMonths: '6' })).toMatchObject({ durationMonths: 6 })
    expect('durationMonths' in formToJobRequest(valid())).toBe(false)
    expect(validateJobForm({ ...valid(), durationMonths: '0' }).durationMonths).toContain('1 a 60')
    expect(validateJobForm({ ...valid(), durationMonths: '6,5' }).durationMonths).toContain('1 a 60')
    expect(validateJobForm({ ...valid(), durationMonths: '12' })).toEqual({})
  })
})
