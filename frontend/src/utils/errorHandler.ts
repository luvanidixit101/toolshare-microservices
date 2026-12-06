import { toast } from '@/components/common/Toast';

export interface ParsedApiError {
  status?: number;
  errorCode?: string;
  message: string;
  fieldErrors: Record<string, string>;
}

const TECHNICAL_PATTERNS = [
  /request failed with status code/i,
  /network error/i,
  /econnrefused/i,
  /timeout of \d+ms/i,
  /sql/i,
  /hibernate/i,
  /postgresql/i,
  /exception/i,
  /stacktrace/i,
];

export function sanitizeMessage(msg: string | undefined, fallback: string): string {
  if (!msg || !msg.trim()) return fallback;
  if (TECHNICAL_PATTERNS.some((re) => re.test(msg))) return fallback;
  return msg.trim();
}

export function parseApiError(
  err: unknown,
  fallback = 'Something went wrong. Please try again.'
): ParsedApiError {
  if (!err || typeof err !== 'object') {
    return { message: fallback, fieldErrors: {} };
  }
  const obj = err as {
    status?: number;
    errorCode?: string;
    message?: string;
    fieldErrors?: Record<string, string>;
  };
  const fieldErrors =
    obj.fieldErrors && typeof obj.fieldErrors === 'object' ? obj.fieldErrors : {};
  const message = sanitizeMessage(obj.message, fallback);
  return {
    status: obj.status,
    errorCode: obj.errorCode,
    message,
    fieldErrors,
  };
}

export function applyFieldErrors(
  err: unknown,
  setErrors: (updater: (prev: Record<string, string>) => Record<string, string>) => void
): ParsedApiError {
  const parsed = parseApiError(err);
  if (Object.keys(parsed.fieldErrors).length > 0) {
    setErrors((prev) => ({ ...prev, ...parsed.fieldErrors }));
  }
  return parsed;
}

export function notifyError(err: unknown, fallback?: string): ParsedApiError {
  const parsed = parseApiError(err, fallback);
  toast('error', parsed.message);
  return parsed;
}
