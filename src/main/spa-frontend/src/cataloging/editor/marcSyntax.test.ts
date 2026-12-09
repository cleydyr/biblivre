import { describe, expect, it } from 'vitest'

import { detectSplitter, tokenizeMarcLine } from './marcSyntax'

import type { MarcToken } from './marcSyntax'

/** Renders tokens as `type:text` for readable expectations. */
function describeTokens(line: string, marcTokens: MarcToken[]) {
  return marcTokens.map(
    ({ from, to, type }) => `${type}:${line.slice(from, to)}`,
  )
}

function tokens(line: string, splitter = '|') {
  return describeTokens(line, tokenizeMarcLine(line, splitter))
}

describe('detectSplitter', () => {
  it('reads the delimiter from the first datafield, like the server', () => {
    expect(detectSplitter(['001 123', '245 10$aTitle'])).toBe('$')
    expect(detectSplitter(['245 10|aTitle', '650 _4$aSubject'])).toBe('|')
  })

  it('defaults to a pipe', () => {
    expect(detectSplitter([])).toBe('|')
    expect(detectSplitter(['001 123'])).toBe('|')
  })
})

describe('tokenizeMarcLine', () => {
  it('splits a datafield into tag, indicators, delimiters and data', () => {
    expect(tokens('245 10|aDom Casmurro /|cMachado de Assis.')).toEqual([
      'tag:245',
      'indicator:10',
      'delimiter:|a',
      'data:Dom Casmurro /',
      'delimiter:|c',
      'data:Machado de Assis.',
    ])
  })

  it('keeps the other delimiter as data', () => {
    expect(tokens('020 __|aPrice $20')).toEqual([
      'tag:020',
      'indicator:__',
      'delimiter:|a',
      'data:Price $20',
    ])
  })

  it('reads control fields and the leader as single values', () => {
    expect(tokens('001 0000001')).toEqual(['tag:001', 'control:0000001'])
    expect(tokens('000 00000cam a2200000 a 4500')).toEqual([
      'tag:000',
      'leader:00000cam a2200000 a 4500',
    ])
    expect(tokens('LEADER 00000cam a2200000 a 4500')).toEqual([
      'tag:LEADER',
      'leader:00000cam a2200000 a 4500',
    ])
  })

  it('reports columns in the line as typed', () => {
    expect(tokenizeMarcLine('  001 1', '|')).toEqual([
      { from: 2, to: 5, type: 'tag' },
      { from: 6, to: 7, type: 'control' },
    ])
  })

  it('marks lines the server drops', () => {
    expect(tokens('24')).toEqual(['invalid:24'])
    expect(tokens('ABC 10|aTitle')).toEqual(['invalid:ABC 10|aTitle'])
  })
})
