import { Component } from '@angular/core';
import { chooseLanguage, language, messages } from '../language';

/** Choix de langue du bandeau WorkspaceView. Le contrôle natif annonce les noms complets
 * et délègue la préférence à chooseLanguage ; le drapeau et le code sont des repères visuels. */
@Component({
  selector: 'nao-language-selector',
  templateUrl: './language-selector.html',
  styleUrl: './language-selector.css',
})
export class LanguageSelector {
  readonly current = language;
  readonly choose = chooseLanguage;
  readonly t = messages;
}
