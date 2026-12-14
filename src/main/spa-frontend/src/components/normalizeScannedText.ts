// Biblivre prints user ids and accession numbers zero-padded to 10 digits,
// but stores them unpadded. A padded query would not match the stored value
// (and a numeric holding search could match an unrelated holding id), so
// leading zeros are stripped from all-digit scans.
export const normalizeScannedText = (raw: string) => {
  const text = raw.trim()
  return /^\d+$/.test(text) ? text.replace(/^0+(?=\d)/, '') : text
}
