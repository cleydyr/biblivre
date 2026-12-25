// @vitest-environment node
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'

import { beforeAll, describe, expect, it } from 'vitest'

import enUS from '../src/i18n/catalogues/en-US.json'
import es from '../src/i18n/catalogues/es.json'
import esEui from '../src/i18n/catalogues/eui.es.json'
import ptBREui from '../src/i18n/catalogues/eui.pt-BR.json'
import { LIBRARY_LABEL_KEYS } from '../src/i18n/libraryLabels.ts'

type ExtractedMessages = Record<string, { defaultMessage: string }>

function extractMessages(): ExtractedMessages {
  const directory = mkdtempSync(path.join(tmpdir(), 'biblivre-messages-'))
  const outFile = path.join(directory, 'lang.json')

  try {
    execFileSync(process.execPath, [
      'scripts/formatjs-cli.mjs',
      'extract',
      'src/**/*.{ts,tsx}',
      '--ignore',
      'src/**/*.d.ts',
      '--out-file',
      outFile,
    ])

    return JSON.parse(readFileSync(outFile, 'utf-8')) as ExtractedMessages
  } finally {
    rmSync(directory, { recursive: true })
  }
}

/** Names of the values a message takes, e.g. "count" in "{count, plural, …}". */
function getArguments(message: string): string[] {
  return [
    ...new Set(
      [...message.matchAll(/\{(\w+)(?=[,}])/g)].map(([, name]) => name),
    ),
  ].sort()
}

describe('message catalogues', () => {
  let messages: ExtractedMessages

  beforeAll(() => {
    messages = extractMessages()
  }, 60_000)

  it.each([
    ['en-US', enUS],
    ['es', es],
  ])(
    '%s translates every message of the app and nothing else',
    (_, catalogue) => {
      expect(Object.keys(catalogue).sort()).toEqual(
        Object.keys(messages).sort(),
      )
    },
  )

  it.each([
    ['en-US', enUS],
    ['es', es],
  ])('%s uses the same values as the Portuguese text', (_, catalogue) => {
    const translated: Record<string, string> = catalogue

    for (const [id, { defaultMessage }] of Object.entries(messages)) {
      expect({ id, values: getArguments(translated[id]) }).toEqual({
        id,
        values: getArguments(defaultMessage),
      })
    }
  })

  it('maps library labels to messages that exist', () => {
    expect(Object.keys(messages)).toEqual(
      expect.arrayContaining(Object.keys(LIBRARY_LABEL_KEYS)),
    )
  })

  it('translates the same built-in EUI labels into every language', () => {
    expect(Object.keys(esEui).sort()).toEqual(Object.keys(ptBREui).sort())
  })
})
