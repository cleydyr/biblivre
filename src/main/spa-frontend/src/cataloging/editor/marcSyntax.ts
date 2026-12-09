/**
 * Reads human-readable MARC (`245 10|aTitle`) the way the server does
 * (`biblivre.marc.MarcUtils#marcToRecord`), for syntax highlighting.
 */

export type MarcTokenType =
  'tag' | 'leader' | 'control' | 'indicator' | 'delimiter' | 'data' | 'invalid'

export type MarcToken = {
  /** 0-based column where the token starts in its line. */
  from: number
  /** 0-based column just past where it ends. */
  to: number
  type: MarcTokenType
}

const DEFAULT_SPLITTER = '|'
const LEADER_KEYWORD = 'LEADER'
const TAG_LENGTH = 3

/**
 * The subfield delimiter of a record: the 7th character of the first line
 * long enough to have one, when it is `|` or `$`.
 */
export function detectSplitter(lines: Iterable<string>): string {
  for (const raw of lines) {
    const line = raw.trim()

    if (line.length > 7 && (line[6] === '|' || line[6] === '$')) {
      return line[6]
    }
  }

  return DEFAULT_SPLITTER
}

export function tokenizeMarcLine(raw: string, splitter: string): MarcToken[] {
  const offset = raw.length - raw.trimStart().length
  const line = raw.trim()
  const tokens: MarcToken[] = []
  const push = (from: number, to: number, type: MarcTokenType) => {
    if (to > from) {
      tokens.push({ from: offset + from, to: offset + to, type })
    }
  }

  if (line.length <= TAG_LENGTH) {
    push(0, line.length, 'invalid')

    return tokens
  }

  if (line.toUpperCase().startsWith(LEADER_KEYWORD)) {
    push(0, LEADER_KEYWORD.length, 'tag')
    push(LEADER_KEYWORD.length + 1, line.length, 'leader')

    return tokens
  }

  const tag = line.slice(0, TAG_LENGTH)
  const valueStart = TAG_LENGTH + 1

  if (tag.toUpperCase() === 'LDR' || tag === '000') {
    push(0, TAG_LENGTH, 'tag')
    push(valueStart, line.length, 'leader')

    return tokens
  }

  if (!/^\d{3}$/.test(tag)) {
    push(0, line.length, 'invalid')

    return tokens
  }

  push(0, TAG_LENGTH, 'tag')

  if (Number(tag) < 10) {
    push(valueStart, line.length, 'control')

    return tokens
  }

  push(valueStart, Math.min(valueStart + 2, line.length), 'indicator')

  const contentStart = valueStart + 2
  let pos = line.indexOf(splitter, contentStart)

  // Text before the first delimiter is misread by the server; the linter
  // explains why, here it is only shown as plain data.
  push(contentStart, pos < 0 ? line.length : pos, 'data')

  while (pos >= 0) {
    const next = line.indexOf(splitter, pos + 1)
    const end = next < 0 ? line.length : next

    push(pos, Math.min(pos + 2, end), 'delimiter')
    push(pos + 2, end, 'data')
    pos = next
  }

  return tokens
}
