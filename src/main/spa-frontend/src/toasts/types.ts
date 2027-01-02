import type { EuiGlobalToastListProps } from '@elastic/eui'

type Toast = Exclude<EuiGlobalToastListProps['toasts'], undefined>[number]

export type ToastContextValue = {
  showToast: (toast: Toast) => void
  showToasts: (toasts: Toast[]) => void
  /** Adds to the toasts on screen; showToast replaces them. */
  addToast: (toast: Toast) => void
  removeToast: (toast: Toast) => void
}
