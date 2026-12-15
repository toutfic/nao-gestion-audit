import { ErrorHandler } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { WorkspaceView } from './app/workspace-view/workspace-view';
import { Feedback, feedbackInterceptor, initialiseLanguage, messages } from './app/shared';

initialiseLanguage();

/** Les appels de même origine utilisent le mécanisme XSRF Angular associé à la session Spring. */
bootstrapApplication(WorkspaceView, {
  providers: [
    provideHttpClient(withInterceptors([feedbackInterceptor])),
    { provide: ErrorHandler, useExisting: Feedback },
  ],
}).catch(() => {
  document.body.textContent = messages().startupError;
});
