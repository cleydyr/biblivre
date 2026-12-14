import type { SVGProps } from 'react'

type BarcodeIconProps = SVGProps<SVGSVGElement> & {
  title?: string
  titleId?: string
}

const BarcodeIcon = ({ title, titleId, ...props }: BarcodeIconProps) => (
  <svg
    aria-labelledby={titleId}
    height={16}
    viewBox='0 0 16 16'
    width={16}
    xmlns='http://www.w3.org/2000/svg'
    {...props}
  >
    {title ? <title id={titleId}>{title}</title> : null}
    <path d='M1 3h1v10H1V3zm2 0h1v10H3V3zm2 0h2v10H5V3zm3 0h1v10H8V3zm2 0h2v10h-2V3zm3 0h1v10h-1V3zm2 0h1v10h-1V3z' />
  </svg>
)

export default BarcodeIcon
