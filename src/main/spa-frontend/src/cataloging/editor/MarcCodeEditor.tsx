import { defaultKeymap, history, historyKeymap } from '@codemirror/commands'
import { linter, lintGutter, lintKeymap } from '@codemirror/lint'
import { RangeSetBuilder } from '@codemirror/state'
import {
  Decoration,
  drawSelection,
  EditorView,
  highlightActiveLine,
  highlightActiveLineGutter,
  keymap,
  lineNumbers,
  ViewPlugin,
} from '@codemirror/view'
import { useEuiTheme } from '@elastic/eui'
import { useEffect, useRef } from 'react'

import { detectSplitter, tokenizeMarcLine } from './marcSyntax'

import type { Diagnostic } from '@codemirror/lint'
import type { Extension } from '@codemirror/state'
import type { DecorationSet, ViewUpdate } from '@codemirror/view'
import type { FC } from 'react'

import type { MarcDiagnostic } from '../../api-helpers/cataloging/types'

import type { MarcTokenType } from './marcSyntax'

type Props = {
  /** Given to the editable area, so a form row label can point at it. */
  id?: string
  'aria-label'?: string
  'aria-describedby'?: string
  isInvalid?: boolean
  value: string
  onChange: (value: string) => void
  /**
   * Checks the record on the server; called a moment after typing stops.
   * Rejects when the check could not run.
   */
  validate: (marc: string) => Promise<MarcDiagnostic[]>
  /** Turns a server diagnostic into the message shown on its line. */
  formatDiagnostic: (diagnostic: MarcDiagnostic) => string
  /** Called with each check's result, or `null` when it could not run. */
  onValidated?: (diagnostics: MarcDiagnostic[] | null) => void
}

/** Wait after the last keystroke before asking the server again. */
const LINT_DELAY_MS = 400

const TOKEN_CLASS: Record<MarcTokenType, string> = {
  tag: 'cm-marc-tag',
  leader: 'cm-marc-leader',
  control: 'cm-marc-control',
  indicator: 'cm-marc-indicator',
  delimiter: 'cm-marc-delimiter',
  data: 'cm-marc-data',
  invalid: 'cm-marc-invalid',
}

const tokenMarks = Object.fromEntries(
  Object.entries(TOKEN_CLASS).map(([type, className]) => [
    type,
    Decoration.mark({ class: className }),
  ]),
) as Record<MarcTokenType, Decoration>

function highlightMarc(view: EditorView): DecorationSet {
  const { doc } = view.state
  const builder = new RangeSetBuilder<Decoration>()
  const splitter = detectSplitter(doc.iterLines())

  for (const { from, to } of view.visibleRanges) {
    for (let pos = from; pos <= to;) {
      const line = doc.lineAt(pos)

      for (const token of tokenizeMarcLine(line.text, splitter)) {
        builder.add(
          line.from + token.from,
          line.from + token.to,
          tokenMarks[token.type],
        )
      }

      pos = line.to + 1
    }
  }

  return builder.finish()
}

const marcHighlighting = ViewPlugin.fromClass(
  class {
    decorations: DecorationSet

    constructor(view: EditorView) {
      this.decorations = highlightMarc(view)
    }

    update(update: ViewUpdate) {
      if (update.docChanged || update.viewportChanged) {
        this.decorations = highlightMarc(update.view)
      }
    }
  },
  { decorations: (plugin) => plugin.decorations },
)

/** Places server diagnostics (line and columns) in the document. */
function toEditorDiagnostics(
  view: EditorView,
  diagnostics: MarcDiagnostic[],
  formatDiagnostic: (diagnostic: MarcDiagnostic) => string,
): Diagnostic[] {
  const { doc } = view.state

  return diagnostics
    .filter((diagnostic) => diagnostic.line <= doc.lines)
    .map((diagnostic) => {
      const line = doc.line(diagnostic.line)
      const from = line.from + Math.min(diagnostic.from, line.length)
      const to = line.from + Math.min(diagnostic.to, line.length)

      return {
        from,
        to: Math.max(to, from),
        severity: diagnostic.severity,
        message: formatDiagnostic(diagnostic),
      }
    })
}

/**
 * CodeMirror editor for human-readable MARC: colours tags, indicators and
 * subfields, and underlines what the server would reject while typing.
 */
const MarcCodeEditor: FC<Props> = ({
  id,
  'aria-label': ariaLabel,
  'aria-describedby': ariaDescribedBy,
  isInvalid = false,
  value,
  onChange,
  validate,
  formatDiagnostic,
  onValidated,
}) => {
  const { euiTheme } = useEuiTheme()
  const containerRef = useRef<HTMLDivElement>(null)
  const viewRef = useRef<EditorView | null>(null)

  // The editor is built once; callbacks are read through a ref so it always
  // calls the latest ones.
  const callbacks = useRef({
    onChange,
    validate,
    formatDiagnostic,
    onValidated,
  })

  const attributes = {
    ...(id && { id }),
    ...(ariaLabel && { 'aria-label': ariaLabel }),
    ...(ariaDescribedBy && { 'aria-describedby': ariaDescribedBy }),
    'aria-invalid': String(isInvalid),
    'aria-multiline': 'true',
    role: 'textbox',
    spellcheck: 'false',
  }
  const attributesRef = useRef(attributes)

  // Refresh the refs after each render. This runs before the effects below,
  // so the attribute nudge already sees the new values.
  useEffect(() => {
    callbacks.current = { onChange, validate, formatDiagnostic, onValidated }
    attributesRef.current = attributes
  })

  useEffect(() => {
    const extensions: Extension[] = [
      lineNumbers(),
      highlightActiveLineGutter(),
      highlightActiveLine(),
      drawSelection(),
      history(),
      EditorView.lineWrapping,
      keymap.of([...defaultKeymap, ...historyKeymap, ...lintKeymap]),
      marcHighlighting,
      lintGutter(),
      linter(
        async (view) => {
          const marc = view.state.doc.toString()

          try {
            const diagnostics = await callbacks.current.validate(marc)

            callbacks.current.onValidated?.(diagnostics)

            return toEditorDiagnostics(
              view,
              diagnostics,
              callbacks.current.formatDiagnostic,
            )
          } catch {
            // Saving reports the problem anyway; the editor keeps working.
            callbacks.current.onValidated?.(null)

            return []
          }
        },
        { delay: LINT_DELAY_MS },
      ),
      EditorView.contentAttributes.of(() => attributesRef.current),
      EditorView.updateListener.of((update) => {
        if (update.docChanged) {
          callbacks.current.onChange(update.state.doc.toString())
        }
      }),
    ]

    const view = new EditorView({
      doc: value,
      extensions,
      parent: containerRef.current ?? undefined,
    })

    viewRef.current = view

    return () => {
      view.destroy()
      viewRef.current = null
    }
    // The initial value only; later changes are synced below.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Values set from outside (such as a conversion) replace the document;
  // typing already matches it, so it is left alone.
  useEffect(() => {
    const view = viewRef.current

    if (view && view.state.doc.toString() !== value) {
      view.dispatch({
        changes: { from: 0, to: view.state.doc.length, insert: value },
      })
    }
  }, [value])

  // Attributes are a facet computed once per update; nudge the view so
  // changes like aria-invalid reach the DOM.
  useEffect(() => {
    viewRef.current?.dispatch({})
  }, [id, ariaLabel, ariaDescribedBy, isInvalid])

  const { colors, border, font, size } = euiTheme

  return (
    <div
      ref={containerRef}
      css={{
        '.cm-editor': {
          border: border.thin,
          borderColor: isInvalid ? colors.danger : colors.borderBasePlain,
          borderRadius: border.radius.medium,
          backgroundColor: colors.backgroundBasePlain,
          color: colors.textParagraph,
          fontSize: font.scale.s * 14,
        },
        '.cm-editor.cm-focused': {
          outline: `${border.width.thick} solid ${
            isInvalid ? colors.danger : colors.primary
          }`,
          outlineOffset: -1,
        },
        '.cm-scroller': {
          fontFamily: font.familyCode,
          lineHeight: 1.6,
        },
        '.cm-content': { padding: `${size.s} 0`, caretColor: colors.fullShade },
        // The whole box is the editing area, so a click anywhere in it types.
        '.cm-content, .cm-gutter': { minHeight: '60vh' },
        // The editor's own outline marks focus; the global focus ring on the
        // inner editable element would draw a second box around the text.
        '.cm-content:focus, .cm-content:focus-visible': { outline: 'none' },
        '.cm-gutters': {
          backgroundColor: colors.backgroundBaseSubdued,
          color: colors.textSubdued,
          borderRight: border.thin,
          borderTopLeftRadius: border.radius.medium,
          borderBottomLeftRadius: border.radius.medium,
        },
        '.cm-activeLine': { backgroundColor: colors.highlight },
        '.cm-activeLineGutter': {
          backgroundColor: colors.highlight,
          color: colors.textParagraph,
        },
        '.cm-selectionBackground, &.cm-focused .cm-selectionBackground': {
          backgroundColor: `${colors.backgroundLightPrimary} !important`,
        },
        '.cm-cursor': { borderLeftColor: colors.fullShade },
        '.cm-marc-tag': {
          color: colors.primaryText,
          fontWeight: font.weight.bold,
        },
        '.cm-marc-leader, .cm-marc-control': { color: colors.accentText },
        '.cm-marc-indicator': { color: colors.warningText },
        '.cm-marc-delimiter': {
          color: colors.successText,
          fontWeight: font.weight.bold,
        },
        '.cm-marc-data': { color: colors.textParagraph },
        '.cm-marc-invalid': { color: colors.textSubdued },
        '.cm-tooltip-lint': { fontFamily: font.family },
      }}
    />
  )
}

export default MarcCodeEditor
