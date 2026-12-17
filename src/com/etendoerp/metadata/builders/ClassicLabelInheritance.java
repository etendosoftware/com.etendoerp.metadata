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

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.client.myob.WidgetClassTrl;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.service.OBQuery;
import org.openbravo.model.ad.ui.MessageTrl;

/**
 * Lets the texts of the new UI inherit the translations Classic already has.
 *
 * <p>A text of the new UI ({@code ETMETA_*}) that has no translation in the language of the user keeps its base text.
 * When a Classic message has that same base text and a translation in the language of the user, the translation of the
 * Classic message is used: if Classic says "Guardar" or its Japanese equivalent for "Save", the new UI says the same.
 * Texts without a Classic equivalent take the translation of another text of the new UI with the same base text (for
 * example a widget title, which has no translations of its own, takes the one of the message with the same text);
 * otherwise they are not changed.</p>
 */
public final class ClassicLabelInheritance {
  static final String UI_KEY_PREFIX = "ETMETA_";
  static final String DEFAULT_LANGUAGE = "en_US";
  private static final String PREFIX_PARAMETER = "prefix";
  private static final String LANGUAGE_PARAMETER = "language";
  /**
   * Base texts that are never inherited, because they are names that must not be translated: Classic translates its
   * start page title "Etendo" as "Mi Openbravo", and that must not become the name of the new UI.
   */
  private static final Set<String> NEVER_INHERITED = Set.of("etendo");

  private ClassicLabelInheritance() {
  }

  /**
   * Replaces, in the labels of the new UI, the texts that Classic has translated into the language.
   *
   * @param labels
   *     the labels by search key; changed in place
   * @param language
   *     the language of the user, for example {@code es_ES}
   * @throws JSONException
   *     if a label cannot be written
   */
  static void inherit(JSONObject labels, String language) throws JSONException {
    if (isEnglishOrBlank(language)) {
      return;
    }
    restoreBaseTexts(labels, untranslatedBaseTexts(language));
    apply(labels, forLanguage(language));
  }

  /**
   * Puts back the base text of the texts whose translation row is only a copy of an old base text.
   *
   * @param labels
   *     the labels by search key; changed in place
   * @param baseTexts
   *     the base text by search key, as {@link #untranslatedBaseTexts(String)} gives it
   * @throws JSONException
   *     if a label cannot be written
   */
  static void restoreBaseTexts(JSONObject labels, Map<String, String> baseTexts) throws JSONException {
    for (Map.Entry<String, String> base : baseTexts.entrySet()) {
      if (labels.has(base.getKey())) {
        labels.put(base.getKey(), base.getValue());
      }
    }
  }

  /**
   * The base text of the messages of the new UI whose row for the language is not a translation (it is marked as not
   * translated). Etendo creates that row with a copy of the base text when the message is created and never updates it,
   * so after the base text changes the copy is an old text, not a translation.
   *
   * @param language
   *     the language of the user
   * @return the base text by search key
   */
  public static Map<String, String> untranslatedBaseTexts(String language) {
    if (isEnglishOrBlank(language)) {
      return Map.of();
    }
    OBQuery<MessageTrl> query = OBDal.getInstance()
        .createQuery(MessageTrl.class,
            "message.searchKey like :prefix and message.active = true and active = true"
                + " and language.language = :language and translation = false");
    query.setNamedParameter(PREFIX_PARAMETER, UI_KEY_PREFIX + "%");
    query.setNamedParameter(LANGUAGE_PARAMETER, language);

    Map<String, String> baseTexts = new HashMap<>();
    for (MessageTrl row : query.list()) {
      baseTexts.put(row.getMessage().getSearchKey(), row.getMessage().getMessageText());
    }
    return baseTexts;
  }

  /**
   * The language of the user of the current request.
   *
   * @return the language code, or {@code null} when there is no context
   */
  public static String currentLanguage() {
    OBContext context = OBContext.getOBContext();
    return context == null || context.getLanguage() == null ? null : context.getLanguage().getLanguage();
  }

  private static boolean isEnglishOrBlank(String language) {
    return StringUtils.isBlank(language) || DEFAULT_LANGUAGE.equals(language);
  }

  /**
   * Replaces, in a map of texts of the new UI by search key (the login page), the ones Classic has translated.
   *
   * @param labels
   *     the texts by search key; changed in place
   * @param language
   *     the language of the user
   */
  public static void inherit(Map<String, String> labels, String language) {
    untranslatedBaseTexts(language).forEach((key, base) -> {
      if (labels.containsKey(key)) {
        labels.put(key, base);
      }
    });
    Map<String, String> translations = forLanguage(language);
    if (translations.isEmpty()) {
      return;
    }
    labels.replaceAll((key, text) -> translate(text, translations));
  }

  /**
   * The translations of the texts of the new UI ({@code ETMETA_*}) into the language, by normalized base text, for the
   * texts that have no Classic equivalent. The lowest search key wins when two messages share a base text.
   *
   * @param language
   *     the language code
   * @return the translation by normalized base text
   */
  static Map<String, String> uiTranslations(String language) {
    OBQuery<MessageTrl> query = OBDal.getInstance()
        .createQuery(MessageTrl.class,
            "message.searchKey like :prefix and message.active = true and active = true and translation = true"
                + " and language.language = :language and messageText <> message.messageText"
                + " order by message.searchKey");
    query.setNamedParameter(PREFIX_PARAMETER, UI_KEY_PREFIX + "%");
    query.setNamedParameter(LANGUAGE_PARAMETER, language);

    Map<String, String> translations = new HashMap<>();
    for (MessageTrl translation : query.list()) {
      String base = normalize(translation.getMessage().getMessageText());
      if (!base.isEmpty() && StringUtils.isNotBlank(translation.getMessageText())) {
        translations.putIfAbsent(base, translation.getMessageText());
      }
    }
    return translations;
  }

  /**
   * The Classic translations of the language, or none for English or when there is no language.
   *
   * @param language
   *     the language code, for example {@code es_ES}
   * @return the translation by normalized base text; empty for English or a blank language
   */
  public static Map<String, String> forLanguage(String language) {
    if (isEnglishOrBlank(language)) {
      return Map.of();
    }
    Map<String, String> translations = classicTranslations(language);
    uiTranslations(language).forEach(translations::putIfAbsent);
    translations.keySet().removeAll(NEVER_INHERITED);
    return translations;
  }

  /**
   * The Classic translation of a text, or the text itself when Classic has none for it.
   *
   * @param text
   *     the base text; may be {@code null}
   * @param translations
   *     the translations by normalized base text, as {@link #forLanguage(String)} gives them
   * @return the translated text, the same text when there is no translation, or {@code null} for a {@code null} text
   */
  public static String translate(String text, Map<String, String> translations) {
    if (text == null) {
      return null;
    }
    String inherited = translations.get(normalize(text));
    return inherited != null ? inherited : text;
  }

  /**
   * Applies a map of Classic translations, by normalized base text, to the labels of the new UI.
   *
   * @param labels
   *     the labels by search key; changed in place
   * @param translations
   *     the translations by normalized base text
   * @throws JSONException
   *     if a label cannot be written
   */
  static void apply(JSONObject labels, Map<String, String> translations) throws JSONException {
    if (translations.isEmpty()) {
      return;
    }
    java.util.Iterator<?> keys = labels.keys();
    while (keys.hasNext()) {
      String key = (String) keys.next();
      if (!key.startsWith(UI_KEY_PREFIX)) {
        continue;
      }
      String text = labels.optString(key);
      String inherited = translate(text, translations);
      if (!inherited.equals(text)) {
        labels.put(key, inherited);
      }
    }
  }

  /**
   * Reads the translations of the Classic messages (not the ones of the new UI) into the language, by the normalized
   * base text. Only translations that differ from the base text count. When two Classic messages share a base text,
   * the most frequent translation wins, and the one of the lowest search key on a tie, so the answer does not change
   * between calls.
   *
   * @param language
   *     the language code
   * @return the translation by normalized base text
   */
  static Map<String, String> classicTranslations(String language) {
    OBQuery<MessageTrl> query = OBDal.getInstance()
        .createQuery(MessageTrl.class,
            "message.searchKey not like :prefix and message.active = true and active = true"
                + " and language.language = :language and messageText <> message.messageText"
                + " order by message.searchKey");
    query.setNamedParameter(PREFIX_PARAMETER, UI_KEY_PREFIX + "%");
    query.setNamedParameter(LANGUAGE_PARAMETER, language);

    // Several Classic messages can share a base text with different translations ("New" is "Nueva" for an alert
    // status and "Nuevo" for the rest): the most frequent translation wins, and the one of the lowest search key on a tie.
    Map<String, Map<String, Integer>> votes = new LinkedHashMap<>();
    for (MessageTrl translation : query.list()) {
      String base = normalize(translation.getMessage().getMessageText());
      if (!base.isEmpty() && StringUtils.isNotBlank(translation.getMessageText())) {
        votes.computeIfAbsent(base, key -> new LinkedHashMap<>()).merge(translation.getMessageText(), 1, Integer::sum);
      }
    }
    Map<String, String> translations = new HashMap<>();
    votes.forEach((base, candidates) -> translations.put(base,
        candidates.entrySet().stream().max(Map.Entry.comparingByValue()).get().getKey()));
    addWidgetTexts(translations, language);
    translations.keySet().removeAll(NEVER_INHERITED);
    return translations;
  }

  /**
   * Adds the titles and descriptions of the Classic widgets that have a translation into the language, by their
   * normalized base text, so the widgets of the new UI that share them are translated too.
   */
  private static void addWidgetTexts(Map<String, String> translations, String language) {
    OBQuery<WidgetClassTrl> query = OBDal.getInstance()
        .createQuery(WidgetClassTrl.class, "active = true and language.language = :language");
    query.setNamedParameter(LANGUAGE_PARAMETER, language);
    for (WidgetClassTrl row : query.list()) {
      addIfTranslated(translations, row.getWidgetClass().getWidgetTitle(), row.getTitle());
      addIfTranslated(translations, row.getWidgetClass().getDescription(), row.getDescription());
    }
  }

  private static void addIfTranslated(Map<String, String> translations, String base, String translated) {
    String key = normalize(base);
    if (!key.isEmpty() && StringUtils.isNotBlank(translated) && !key.equals(normalize(translated))) {
      translations.putIfAbsent(key, translated);
    }
  }

  private static String normalize(String text) {
    return StringUtils.trimToEmpty(text).toLowerCase(Locale.ROOT);
  }
}
