import { useEffect, useState, useCallback } from 'react';
import { CheckCircle, XCircle, Info, AlertTriangle, X } from 'lucide-react';
import { classNames } from '@/utils';

export type ToastType = 'success' | 'error' | 'warning' | 'info';
export interface ToastItem {
  id: string;
  type: ToastType;
  message: string;
}

let pushFn: ((type: ToastType, message: string) => void) | null = null;

// eslint-disable-next-line react-refresh/only-export-components
export function toast(type: ToastType, message: string) {
  if (!message || !message.trim()) return;
  pushFn?.(type, message.trim());
}

export default function ToastContainer() {
  const [toasts, setToasts] = useState<ToastItem[]>([]);

  const push = useCallback((type: ToastType, message: string) => {
    const id = Math.random().toString(36).slice(2);
    setToasts((prev) => {
      // Deduplicate identical active toast messages
      if (prev.some((t) => t.type === type && t.message === message)) {
        return prev;
      }
      return [...prev, { id, type, message }];
    });
    setTimeout(() => setToasts((prev) => prev.filter((t) => t.id !== id)), 4500);
  }, []);

  useEffect(() => {
    pushFn = push;
    return () => { pushFn = null; };
  }, [push]);

  const icons = {
    success: <CheckCircle className="text-green-500 shrink-0" size={20} />,
    error: <XCircle className="text-red-500 shrink-0" size={20} />,
    warning: <AlertTriangle className="text-amber-500 shrink-0" size={20} />,
    info: <Info className="text-blue-500 shrink-0" size={20} />,
  };

  return (
    <div className="fixed top-4 right-4 z-[60] flex flex-col gap-2 max-w-sm">
      {toasts.map((t) => (
        <div
          key={t.id}
          className={classNames(
            'flex items-start gap-3 bg-white rounded-lg shadow-lg border px-4 py-3 animate-slide-in',
            t.type === 'success' && 'border-green-200',
            t.type === 'error' && 'border-red-200',
            t.type === 'warning' && 'border-amber-200',
            t.type === 'info' && 'border-blue-200'
          )}
        >
          {icons[t.type]}
          <p className="text-sm text-gray-700 flex-1">{t.message}</p>
          <button
            onClick={() => setToasts((prev) => prev.filter((x) => x.id !== t.id))}
            className="text-gray-400 hover:text-gray-600"
            aria-label="Close notification"
          >
            <X size={16} />
          </button>
        </div>
      ))}
    </div>
  );
}
