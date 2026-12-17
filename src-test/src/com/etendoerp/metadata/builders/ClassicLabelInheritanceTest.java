/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright © 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */
package com.etendoerp.metadata.builders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.openbravo.client.myob.WidgetClassTrl;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.service.OBQuery;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Message;
import org.openbravo.model.ad.ui.MessageTrl;

/**
 * The texts of the new UI inherit the translations of the Classic messages with the same base text.
 */
class ClassicLabelInheritanceTest {
  private static final String SPANISH = "es_ES";
  private static final String KEY_SAVE = "ETMETA_save";
  private static final String KEY_LOGIN_TITLE = "ETMETA_login_title";
  private static final String ONLY_HERE = "Only here";
  private static final String SAVE = "Save";
  private static final String GUARDAR = "Guardar";
  private static final String SALVAR = "Salvar";
  private static final String CANCEL = "Cancel";
  private static final String CANCELAR = "Cancelar";
  private static final String NUEVO = "Nuevo";
  private static final String PRESUPUESTOS = "Presupuestos";
  private static final String NOTIFICATIONS = "Notifications";
  private static final String LOGIN_TEXT = "Login";
  private static final String UNTRANSLATED_FILTER = "translation = false";

  @SuppressWarnings("unchecked")
  private static void stubWidgets(OBDal dalInstance, List<WidgetClassTrl> rows) {
    OBQuery<WidgetClassTrl> widgets = mock(OBQuery.class);
    when(widgets.list()).thenReturn(rows);
    when(dalInstance.createQuery(eq(WidgetClassTrl.class), anyString())).thenReturn(widgets);
  }

  private static MessageTrl translation(String baseText, String translatedText) {
    Message message = mock(Message.class);
    when(message.getMessageText()).thenReturn(baseText);
    MessageTrl translation = mock(MessageTrl.class);
    when(translation.getMessage()).thenReturn(message);
    when(translation.getMessageText()).thenReturn(translatedText);
    return translation;
  }

  /** A text of the new UI equal to a translated Classic text is answered with that translation. */
  @Test
  void aTextOfTheNewUiTakesTheTranslationOfClassic() throws Exception {
    JSONObject labels = new JSONObject().put(KEY_SAVE, SAVE).put("ETMETA_own", ONLY_HERE);

    ClassicLabelInheritance.apply(labels, Map.of("save", GUARDAR));

    assertEquals(GUARDAR, labels.getString(KEY_SAVE));
    assertEquals(ONLY_HERE, labels.getString("ETMETA_own"));
  }

  /** The comparison ignores case and surrounding spaces. */
  @Test
  void theComparisonIgnoresCaseAndSpaces() throws Exception {
    JSONObject labels = new JSONObject().put(KEY_SAVE, " SAVE ");

    ClassicLabelInheritance.apply(labels, Map.of("save", "保存"));

    assertEquals("保存", labels.getString(KEY_SAVE));
  }

  /** Labels that are not texts of the new UI are never changed. */
  @Test
  void classicLabelsAreNotChanged() throws Exception {
    JSONObject labels = new JSONObject().put("OBUIAPP_Save", SAVE);

    ClassicLabelInheritance.apply(labels, Map.of("save", GUARDAR));

    assertEquals(SAVE, labels.getString("OBUIAPP_Save"));
  }

  /** A text that already has its own translation does not match a Classic base text. */
  @Test
  void aTextWithItsOwnTranslationIsKept() throws Exception {
    JSONObject labels = new JSONObject().put(KEY_SAVE, SALVAR);

    ClassicLabelInheritance.apply(labels, Map.of("save", GUARDAR));

    assertEquals(SALVAR, labels.getString(KEY_SAVE));
  }

  /** English, or no language, reads nothing. */
  @Test
  void englishAndNoLanguageDoNotReadAnything() throws Exception {
    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      JSONObject labels = new JSONObject().put(KEY_SAVE, SAVE);

      ClassicLabelInheritance.inherit(labels, "en_US");
      ClassicLabelInheritance.inherit(labels, null);

      dal.verify(OBDal::getInstance, never());
      assertEquals(SAVE, labels.getString(KEY_SAVE));
    }
  }

  /** The first Classic message by search key wins when two share a base text; empty translations are skipped. */
  @Test
  @SuppressWarnings("unchecked")
  void readsTheTranslationsOfClassicByBaseText() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation(SAVE, GUARDAR), translation(SAVE, SALVAR),
        translation(CANCEL, " "), translation("Close", "Cerrar"));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.classicTranslations(SPANISH);

      assertEquals(Map.of("save", GUARDAR, "close", "Cerrar"), translations);
      verify(query).setNamedParameter("language", SPANISH);
      verify(query).setNamedParameter("prefix", "ETMETA_%");
    }
  }

  /** A single text, as the toolbar buttons use it, is translated when Classic has it and kept when it does not. */
  @Test
  void aSingleTextIsTranslatedOrKept() {
    Map<String, String> classic = Map.of("new record", "Nuevo registro");

    assertEquals("Nuevo registro", ClassicLabelInheritance.translate("New Record", classic));
    assertEquals("Refresh", ClassicLabelInheritance.translate("Refresh", classic));
  }

  /** The texts of the login page, a map by search key, inherit too. */
  @Test
  @SuppressWarnings("unchecked")
  void theLoginTextsInheritToo() {
    OBQuery<MessageTrl> classic = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("Sign in", "Iniciar sesión"));
    when(classic.list()).thenReturn(rows);
    OBQuery<MessageTrl> untranslated = mock(OBQuery.class);
    when(untranslated.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains(UNTRANSLATED_FILTER) ? untranslated : classic);
    stubWidgets(dalInstance, List.of());
    Map<String, String> labels = new java.util.TreeMap<>(
        Map.of(KEY_LOGIN_TITLE, "Sign in", "ETMETA_login_hint", ONLY_HERE));

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      ClassicLabelInheritance.inherit(labels, SPANISH);
    }

    assertEquals("Iniciar sesión", labels.get(KEY_LOGIN_TITLE));
    assertEquals(ONLY_HERE, labels.get("ETMETA_login_hint"));
  }

  /** A translation row that is only an old copy of the base text is replaced by the current base text. */
  @Test
  @SuppressWarnings("unchecked")
  void aCopyOfAnOldBaseTextGivesWayToTheBaseText() throws Exception {
    Message message = mock(Message.class);
    when(message.getSearchKey()).thenReturn(KEY_LOGIN_TITLE);
    when(message.getMessageText()).thenReturn(LOGIN_TEXT);
    MessageTrl copy = mock(MessageTrl.class);
    when(copy.getMessage()).thenReturn(message);
    OBQuery<MessageTrl> untranslated = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(copy);
    when(untranslated.list()).thenReturn(rows);
    OBQuery<MessageTrl> classic = mock(OBQuery.class);
    when(classic.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains(UNTRANSLATED_FILTER) ? untranslated : classic);
    stubWidgets(dalInstance, List.of());
    JSONObject labels = new JSONObject().put(KEY_LOGIN_TITLE, "Log In").put("ETMETA_other", "Other");

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      ClassicLabelInheritance.inherit(labels, SPANISH);
    }

    assertEquals(LOGIN_TEXT, labels.getString(KEY_LOGIN_TITLE));
    assertEquals("Other", labels.getString("ETMETA_other"));
  }

  /** The titles and descriptions of the Classic widgets with a translation are inherited too. */
  @Test
  @SuppressWarnings("unchecked")
  void theClassicWidgetTitlesAreInheritedToo() {
    org.openbravo.client.myob.WidgetClass widgetClass = mock(org.openbravo.client.myob.WidgetClass.class);
    when(widgetClass.getWidgetTitle()).thenReturn("Quotations");
    when(widgetClass.getDescription()).thenReturn("Quotation status");
    WidgetClassTrl row = mock(WidgetClassTrl.class);
    when(row.getWidgetClass()).thenReturn(widgetClass);
    when(row.getTitle()).thenReturn(PRESUPUESTOS);
    when(row.getDescription()).thenReturn("Quotation status");
    OBQuery<MessageTrl> messages = mock(OBQuery.class);
    when(messages.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(messages);
    stubWidgets(dalInstance, List.of(row));

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.classicTranslations(SPANISH);

      assertEquals(Map.of("quotations", PRESUPUESTOS), translations);
      assertEquals(PRESUPUESTOS, ClassicLabelInheritance.translate("Quotations", translations));
      assertEquals(null, ClassicLabelInheritance.translate(null, translations));
    }
  }

  /** A text without a Classic equivalent takes the translation of another message of the new UI with the same text. */
  @Test
  @SuppressWarnings("unchecked")
  void aTextTakesTheTranslationOfAnotherMessageOfTheUi() {
    OBQuery<MessageTrl> classic = mock(OBQuery.class);
    List<MessageTrl> classicRows = List.of(translation(CANCEL, CANCELAR));
    when(classic.list()).thenReturn(classicRows);
    OBQuery<MessageTrl> ui = mock(OBQuery.class);
    List<MessageTrl> uiRows = List.of(translation(NOTIFICATIONS, "Notificaciones"),
        translation(CANCEL, "Anular"));
    when(ui.list()).thenReturn(uiRows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains("not like") ? classic : ui);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.forLanguage(SPANISH);

      assertEquals("Notificaciones", ClassicLabelInheritance.translate(NOTIFICATIONS, translations));
      assertEquals(CANCELAR, ClassicLabelInheritance.translate(CANCEL, translations));
      assertEquals(NOTIFICATIONS, ClassicLabelInheritance.translate(NOTIFICATIONS,
          ClassicLabelInheritance.forLanguage("en_US")));
    }
  }

  /** When Classic messages share a base text with different translations, the most frequent one wins. */
  @Test
  @SuppressWarnings("unchecked")
  void theMostFrequentTranslationWinsWhenClassicMessagesDisagree() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("New", "Nueva"), translation("New", NUEVO),
        translation("New", NUEVO));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      assertEquals(NUEVO, ClassicLabelInheritance.classicTranslations(SPANISH).get("new"));
    }
  }

  /** The name "Etendo" is not inherited: Classic translates it as "Mi Openbravo". */
  @Test
  @SuppressWarnings("unchecked")
  void theNameOfTheProductIsNotInherited() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("Etendo", "Mi Openbravo"), translation(CANCEL, CANCELAR));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> inherited = ClassicLabelInheritance.classicTranslations(SPANISH);

      assertEquals(null, inherited.get("etendo"));
      assertEquals(CANCELAR, inherited.get("cancel"));
    }
  }

  /** The language of the request comes from the context of the user, and there is none without a context or language. */
  @Test
  void theCurrentLanguageComesFromTheContextOfTheUser() {
    OBContext context = mock(OBContext.class);
    Language language = mock(Language.class);
    when(language.getLanguage()).thenReturn(SPANISH);

    try (MockedStatic<OBContext> obContext = mockStatic(OBContext.class)) {
      obContext.when(OBContext::getOBContext).thenReturn(null);
      assertEquals(null, ClassicLabelInheritance.currentLanguage());

      obContext.when(OBContext::getOBContext).thenReturn(context);
      when(context.getLanguage()).thenReturn(null);
      assertEquals(null, ClassicLabelInheritance.currentLanguage());

      when(context.getLanguage()).thenReturn(language);
      assertEquals(SPANISH, ClassicLabelInheritance.currentLanguage());
    }
  }

  /** The login texts that are only an old copy of the base text go back to the base text, even without translations. */
  @Test
  @SuppressWarnings("unchecked")
  void theLoginTextsGoBackToTheBaseTextWhenThereIsNoTranslation() {
    Message message = mock(Message.class);
    when(message.getSearchKey()).thenReturn(KEY_LOGIN_TITLE);
    when(message.getMessageText()).thenReturn(LOGIN_TEXT);
    MessageTrl copy = mock(MessageTrl.class);
    when(copy.getMessage()).thenReturn(message);
    OBQuery<MessageTrl> untranslated = mock(OBQuery.class);
    List<MessageTrl> copies = List.of(copy);
    when(untranslated.list()).thenReturn(copies);
    OBQuery<MessageTrl> none = mock(OBQuery.class);
    when(none.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains(UNTRANSLATED_FILTER) ? untranslated : none);
    stubWidgets(dalInstance, List.of());
    Map<String, String> labels = new java.util.TreeMap<>(Map.of(KEY_LOGIN_TITLE, "Log In", "ETMETA_login_x", SAVE));

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      ClassicLabelInheritance.inherit(labels, SPANISH);
    }

    assertEquals(LOGIN_TEXT, labels.get(KEY_LOGIN_TITLE));
    assertEquals(SAVE, labels.get("ETMETA_login_x"));
  }
}
