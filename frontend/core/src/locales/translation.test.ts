import { describe, expect, it } from 'vitest'
import en from './en/translation.json'
import fr from './fr/translation.json'

type Tree = { [key: string]: unknown }

function flatten(node: unknown, prefix = '', out: Record<string, unknown> = {}) {
  if (node !== null && typeof node === 'object' && !Array.isArray(node)) {
    for (const [k, v] of Object.entries(node as Tree)) {
      flatten(v, prefix ? `${prefix}.${k}` : k, out)
    }
  } else {
    out[prefix] = node
  }
  return out
}

function variables(value: unknown): string[] {
  if (typeof value !== 'string') return []
  const found = [...value.matchAll(/\{\{\s*([^}\s]+?)\s*\}\}/g)].map((m) => m[1])
  return [...new Set(found)].sort()
}

const flatEn = flatten(en)
const flatFr = flatten(fr)
const keysEn = Object.keys(flatEn)
const keysFr = Object.keys(flatFr)

describe('translation files (EN/FR)', () => {
  it('have the same set of keys', () => {
    const missingInFr = keysEn.filter((k) => !(k in flatFr))
    const missingInEn = keysFr.filter((k) => !(k in flatEn))
    expect(
      { missingInFr, missingInEn },
      `Keys missing in FR: [${missingInFr.join(', ')}] / missing in EN: [${missingInEn.join(', ')}]`,
    ).toEqual({ missingInFr: [], missingInEn: [] })
  })

  it('have no empty values', () => {
    const empty = (flat: Record<string, unknown>, lang: string) =>
      Object.entries(flat)
        .filter(([, v]) => v === '')
        .map(([k]) => `${lang}:${k}`)
    const offenders = [...empty(flatEn, 'en'), ...empty(flatFr, 'fr')]
    expect(offenders, `Empty values: [${offenders.join(', ')}]`).toEqual([])
  })

  it('use the same interpolation variables in EN and FR', () => {
    const mismatches = keysEn
      .filter((k) => k in flatFr)
      .filter((k) => variables(flatEn[k]).join('|') !== variables(flatFr[k]).join('|'))
      .map((k) => `${k} (en: {${variables(flatEn[k])}}, fr: {${variables(flatFr[k])}})`)
    expect(mismatches, `Interpolation mismatches: [${mismatches.join('; ')}]`).toEqual([])
  })
})
