import { ErrorHandler, Injectable, inject, signal } from '@angular/core';
import { HttpContext, HttpContextToken, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { Message, MessageKey, messageState } from './language';

const LOCAL_ERROR = new HttpContextToken<boolean>(() => false);

/** Le choix de prise en charge s'applique à une seule requête, y compris lorsque plusieurs écrans travaillent simultanément. */
export function localErrorContext(): HttpContext {
  return new HttpContext().set(LOCAL_ERROR, true);
}

/** Correspondance entre les codes publics de ErrorDto et les clés du catalogue actif. */
const errors = new Map<string, MessageKey>([
  ['catalogue.code.used', 'catalogueDuplicate'],
  ['catalogue.code.invalid', 'catalogueInvalidCode'],
  ['catalogue.head.invalid', 'catalogueInvalidHead'],
  ['catalogue.details.invalid', 'catalogueInvalid'],
  ['catalogue.stale', 'catalogueStale'],
  ['audit.action.forbidden', 'forbidden'],
  ['audit.action.invalid', 'invalid'],
  ['audit.document.unavailable', 'conflict'],
  ['audit.file.empty', 'fileRequired'],
  ['audit.file.detected', 'unsafeFile'],
  ['audit.file.scanner-unavailable', 'scannerUnavailable'],
  ['audit.file.name', 'invalidFile'],
  ['audit.file.read-failed', 'failure'],
  ['audit.file.too-large', 'tooLarge'],
  ['audit.file.type', 'invalidFile'],
  ['audit.filter.invalid', 'invalid'],
  ['audit.input.invalid', 'invalid'],
  ['audit.not-found', 'missing'],
  ['audit.receipt.changed', 'conflict'],
  ['audit.receipt.key', 'invalid'],
  ['audit.receipt.fields.invalid', 'receiptFieldsInvalid'],
  ['audit.receipt.schema.changed', 'receiptFieldsChanged'],
  ['audit.request.unavailable', 'conflict'],
  ['audit.team.invalid', 'invalidPeople'],
  ['identity.required', 'sessionExpired'],
  ['identity.forbidden', 'forbidden'],
  ['identity.admin.protected', 'forbidden'],
  ['identity.admin.required', 'forbidden'],
  ['identity.enabled.required', 'accessStatusRequired'],
  ['identity.pagination.invalid', 'invalidPage'],
  ['identity.permission.invalid', 'permissionInvalid'],
  ['identity.username.required', 'forbidden'],
  ['error.invalid-request', 'invalid'],
  ['error.technical', 'failure'],
  ['error.unexpected', 'failure'],
]);
const statusMessages = new Map<number, MessageKey>([
  [0, 'offline'], [400, 'invalid'], [401, 'sessionExpired'], [403, 'forbidden'],
  [404, 'missing'], [409, 'conflict'], [413, 'tooLarge'], [415, 'invalid'], [422, 'invalid'],
]);

/** Un échec ordinaire est notifié une seule fois, même s'il remonte ensuite à la frontière Angular. */
@Injectable({ providedIn: 'root' })
export class Feedback implements ErrorHandler {
  readonly message = messageState();
  readonly isError = signal(false);
  readonly expired = signal(false);
  private readonly seen = new WeakSet<object>();

  notice(text: Message, error = false): void {
    this.isError.set(error);
    this.message.set(text);
  }

  /** Le dialogue peut utiliser le même texte localement sans effacer une autre notification en cours. */
  describeError(error: unknown): Message {
    if (!(error instanceof HttpErrorResponse)) return 'failure';
    if (error.status === 401) this.expired.set(true);
    const key = errors.get(error.error?.code) ?? statusMessages.get(error.status) ?? 'failure';
    const values: Record<string, string | number | boolean | null> = {};
    if (Array.isArray(error.error?.arguments)) {
      for (const [index, value] of error.error.arguments.entries()) {
        if (value === null || ['boolean', 'string', 'number'].includes(typeof value)) values[index] = value;
      }
    }
    return { key, values };
  }

  handleError(error: unknown): void {
    if (typeof error === 'object' && error !== null) {
      if (this.seen.has(error)) return;
      this.seen.add(error);
    }
    this.notice(this.describeError(error), true);
  }
}

export const feedbackInterceptor: HttpInterceptorFn = (request, next) => {
  const feedback = inject(Feedback);
  return next(request).pipe(
    catchError((error: unknown) => {
      if (!request.context.get(LOCAL_ERROR)) feedback.handleError(error);
      return throwError(() => error);
    }),
  );
};
