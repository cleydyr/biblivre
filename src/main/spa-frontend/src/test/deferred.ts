/** A promise the test settles itself, to control when a response arrives. */
export const deferred = <T>() => {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((onResolve) => {
    resolve = onResolve
  })

  return { promise, resolve }
}
