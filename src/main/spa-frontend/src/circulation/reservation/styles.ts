import { css } from '@emotion/react'

/** A real list, for screen readers to count, that looks like stacked cards. */
export const listStyles = css`
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
`

/** Columns stack when the page cannot fit two of them. */
export const columnStyles = css`
  min-inline-size: min(360px, 100%);
`
