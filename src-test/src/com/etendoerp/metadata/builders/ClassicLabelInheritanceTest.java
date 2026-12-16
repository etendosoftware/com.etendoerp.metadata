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
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.service.OBQuery;
import org.openbravo.model.ad.ui.Message;
import org.openbravo.model.ad.ui.MessageTrl;

/**
 * The texts of the new UI inherit the translations of the Classic messages with the same base text.
 */
class ClassicLabelInheritanceTest {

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
    JSONObject labels = new JSONObject().put("ETMETA_save", "Save").put("ETMETA_own", "Only here");

    ClassicLabelInheritance.apply(labels, Map.of("save", "Guardar"));

    assertEquals("Guardar", labels.getString("ETMETA_save"));
    assertEquals("Only here", labels.getString("ETMETA_own"));
  }

  /** The comparison ignores case and surrounding spaces. */
  @Test
  void theComparisonIgnoresCaseAndSpaces() throws Exception {
    JSONObject labels = new JSONObject().put("ETMETA_save", " SAVE ");

    ClassicLabelInheritance.apply(labels, Map.of("save", "保存"));

    assertEquals("保存", labels.getString("ETMETA_save"));
  }

  /** Labels that are not texts of the new UI are never changed. */
  @Test
  void classicLabelsAreNotChanged() throws Exception {
    JSONObject labels = new JSONObject().put("OBUIAPP_Save", "Save");

    ClassicLabelInheritance.apply(labels, Map.of("save", "Guardar"));

    assertEquals("Save", labels.getString("OBUIAPP_Save"));
  }

  /** A text that already has its own translation does not match a Classic base text. */
  @Test
  void aTextWithItsOwnTranslationIsKept() throws Exception {
    JSONObject labels = new JSONObject().put("ETMETA_save", "Salvar");

    ClassicLabelInheritance.apply(labels, Map.of("save", "Guardar"));

    assertEquals("Salvar", labels.getString("ETMETA_save"));
  }

  /** English, or no language, reads nothing. */
  @Test
  void englishAndNoLanguageDoNotReadAnything() throws Exception {
    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      JSONObject labels = new JSONObject().put("ETMETA_save", "Save");

      ClassicLabelInheritance.inherit(labels, "en_US");
      ClassicLabelInheritance.inherit(labels, null);

      dal.verify(OBDal::getInstance, never());
      assertEquals("Save", labels.getString("ETMETA_save"));
    }
  }

  /** The first Classic message by search key wins when two share a base text; empty translations are skipped. */
  @Test
  @SuppressWarnings("unchecked")
  void readsTheTranslationsOfClassicByBaseText() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("Save", "Guardar"), translation("Save", "Salvar"),
        translation("Cancel", " "), translation("Close", "Cerrar"));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.classicTranslations("es_ES");

      assertEquals(Map.of("save", "Guardar", "close", "Cerrar"), translations);
      verify(query).setNamedParameter("language", "es_ES");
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
        invocation -> ((String) invocation.getArgument(1)).contains("translation = false") ? untranslated : classic);
    stubWidgets(dalInstance, List.of());
    Map<String, String> labels = new java.util.TreeMap<>(
        Map.of("ETMETA_login_title", "Sign in", "ETMETA_login_hint", "Only here"));

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      ClassicLabelInheritance.inherit(labels, "es_ES");
    }

    assertEquals("Iniciar sesión", labels.get("ETMETA_login_title"));
    assertEquals("Only here", labels.get("ETMETA_login_hint"));
  }

  /** A translation row that is only an old copy of the base text is replaced by the current base text. */
  @Test
  @SuppressWarnings("unchecked")
  void aCopyOfAnOldBaseTextGivesWayToTheBaseText() throws Exception {
    Message message = mock(Message.class);
    when(message.getSearchKey()).thenReturn("ETMETA_login_title");
    when(message.getMessageText()).thenReturn("Login");
    MessageTrl copy = mock(MessageTrl.class);
    when(copy.getMessage()).thenReturn(message);
    OBQuery<MessageTrl> untranslated = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(copy);
    when(untranslated.list()).thenReturn(rows);
    OBQuery<MessageTrl> classic = mock(OBQuery.class);
    when(classic.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains("translation = false") ? untranslated : classic);
    stubWidgets(dalInstance, List.of());
    JSONObject labels = new JSONObject().put("ETMETA_login_title", "Log In").put("ETMETA_other", "Other");

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      ClassicLabelInheritance.inherit(labels, "es_ES");
    }

    assertEquals("Login", labels.getString("ETMETA_login_title"));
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
    when(row.getTitle()).thenReturn("Presupuestos");
    when(row.getDescription()).thenReturn("Quotation status");
    OBQuery<MessageTrl> messages = mock(OBQuery.class);
    when(messages.list()).thenReturn(List.of());
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(messages);
    stubWidgets(dalInstance, List.of(row));

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.classicTranslations("es_ES");

      assertEquals(Map.of("quotations", "Presupuestos"), translations);
      assertEquals("Presupuestos", ClassicLabelInheritance.translate("Quotations", translations));
      assertEquals(null, ClassicLabelInheritance.translate(null, translations));
    }
  }

  /** A text without a Classic equivalent takes the translation of another message of the new UI with the same text. */
  @Test
  @SuppressWarnings("unchecked")
  void aTextTakesTheTranslationOfAnotherMessageOfTheUi() {
    OBQuery<MessageTrl> classic = mock(OBQuery.class);
    List<MessageTrl> classicRows = List.of(translation("Cancel", "Cancelar"));
    when(classic.list()).thenReturn(classicRows);
    OBQuery<MessageTrl> ui = mock(OBQuery.class);
    List<MessageTrl> uiRows = List.of(translation("Notifications", "Notificaciones"),
        translation("Cancel", "Anular"));
    when(ui.list()).thenReturn(uiRows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenAnswer(
        invocation -> ((String) invocation.getArgument(1)).contains("not like") ? classic : ui);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> translations = ClassicLabelInheritance.forLanguage("es_ES");

      assertEquals("Notificaciones", ClassicLabelInheritance.translate("Notifications", translations));
      assertEquals("Cancelar", ClassicLabelInheritance.translate("Cancel", translations));
      assertEquals("Notifications", ClassicLabelInheritance.translate("Notifications",
          ClassicLabelInheritance.forLanguage("en_US")));
    }
  }

  /** When Classic messages share a base text with different translations, the most frequent one wins. */
  @Test
  @SuppressWarnings("unchecked")
  void theMostFrequentTranslationWinsWhenClassicMessagesDisagree() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("New", "Nueva"), translation("New", "Nuevo"),
        translation("New", "Nuevo"));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      assertEquals("Nuevo", ClassicLabelInheritance.classicTranslations("es_ES").get("new"));
    }
  }

  /** The name "Etendo" is not inherited: Classic translates it as "Mi Openbravo". */
  @Test
  @SuppressWarnings("unchecked")
  void theNameOfTheProductIsNotInherited() {
    OBQuery<MessageTrl> query = mock(OBQuery.class);
    List<MessageTrl> rows = List.of(translation("Etendo", "Mi Openbravo"), translation("Cancel", "Cancelar"));
    when(query.list()).thenReturn(rows);
    OBDal dalInstance = mock(OBDal.class);
    when(dalInstance.createQuery(eq(MessageTrl.class), anyString())).thenReturn(query);
    stubWidgets(dalInstance, List.of());

    try (MockedStatic<OBDal> dal = mockStatic(OBDal.class)) {
      dal.when(OBDal::getInstance).thenReturn(dalInstance);

      Map<String, String> inherited = ClassicLabelInheritance.classicTranslations("es_ES");

      assertEquals(null, inherited.get("etendo"));
      assertEquals("Cancelar", inherited.get("cancel"));
    }
  }
}
