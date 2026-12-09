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
 * All portions are Copyright © 2021–2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */
package com.etendoerp.metadata.service;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.commons.lang3.StringUtils;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.service.OBQuery;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Message;
import org.openbravo.model.ad.ui.MessageTrl;

import com.etendoerp.metadata.exceptions.InternalServerException;
import com.etendoerp.metadata.utils.Utils;

/**
 * Serves POST /meta/login-labels, before the user logs in: the texts of the login screen in the requested
 * language. {@code meta/labels} cannot be used there, because it reads the language of the session of the user.
 * <p>
 * Only the messages whose search key starts with {@link #LOGIN_KEY_PREFIX} are answered, so the rest of the
 * messages are not readable without a session. The body is {@code {"language": "es_ES"}}; a missing, unknown or
 * inactive language gives the texts in {@link #DEFAULT_LANGUAGE}. The text of a key comes from, in this order: its
 * base message, its translation to the language (Classic translation modules) and the message of the language,
 * whose search key has the language code after the prefix ({@code ETMETA_ES_login_title} for
 * {@code ETMETA_login_title} in {@code es_ES}). A message without a text for the language is answered in its base
 * text, as {@code meta/labels} does. The answer always uses the base search keys.
 */
public class LoginLabelsService extends MetadataService {
    /** Search key prefix of the messages of the login screen (the interface texts {@code login.*}). */
    static final String LOGIN_KEY_PREFIX = "ETMETA_login_";
    /** Search key prefix of the interface messages; the language code goes after it for a language other than English. */
    static final String MESSAGE_PREFIX = "ETMETA_";
    /** Language code whose texts are the base messages. */
    static final String BASE_LANGUAGE_CODE = "EN";
    static final String LANGUAGE = "language";
    static final String DEFAULT_LANGUAGE = "en_US";

    /**
     * Creates a new LoginLabelsService for the given request/response pair.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     */
    public LoginLabelsService(HttpServletRequest request, HttpServletResponse response) {
        super(request, response);
    }

    @Override
    public void process() throws IOException {
        try {
            OBContext.setAdminMode(true);
            String requested = Utils.getRequestData(getRequest()).optString(LANGUAGE, null);
            write(toJSON(readLabels(resolveLanguage(requested))));
        } catch (JSONException e) {
            throw new InternalServerException(e.getMessage(), e);
        } finally {
            OBContext.restorePreviousMode();
        }
    }

    /**
     * Gives the language to answer in: the requested one when it is an active system language, the default
     * otherwise.
     *
     * @param requested the language code asked for, such as {@code es_ES}; may be blank
     * @return the code of the language to answer in
     */
    static String resolveLanguage(String requested) {
        if (StringUtils.isBlank(requested)) {
            return DEFAULT_LANGUAGE;
        }
        OBQuery<Language> query = OBDal.getInstance()
                .createQuery(Language.class, "language = :code and systemLanguage = true and active = true");
        query.setNamedParameter("code", requested);
        query.setMaxResult(1);
        return query.uniqueResult() != null ? requested : DEFAULT_LANGUAGE;
    }

    /**
     * Reads the texts of the login screen: the base text of each message, replaced by its translation to the
     * language when it has one.
     *
     * @param language the code of the language
     * @return the texts by search key
     */
    static Map<String, String> readLabels(String language) {
        Map<String, String> labels = new TreeMap<>();

        OBQuery<Message> messages = OBDal.getInstance().createQuery(Message.class, "searchKey like :prefix");
        messages.setNamedParameter("prefix", LOGIN_KEY_PREFIX + "%");
        for (Message message : messages.list()) {
            addLoginLabel(labels, message.getSearchKey(), message.getMessageText());
        }

        OBQuery<MessageTrl> translations = OBDal.getInstance()
                .createQuery(MessageTrl.class,
                        "message.searchKey like :prefix and message.active = true and active = true and language.language = :language");
        translations.setNamedParameter("prefix", LOGIN_KEY_PREFIX + "%");
        translations.setNamedParameter("language", language);
        for (MessageTrl translation : translations.list()) {
            addLoginLabel(labels, translation.getMessage().getSearchKey(), translation.getMessageText());
        }

        String languagePrefix = languagePrefix(language);
        if (languagePrefix != null) {
            OBQuery<Message> ownMessages = OBDal.getInstance().createQuery(Message.class, "searchKey like :prefix");
            ownMessages.setNamedParameter("prefix", languagePrefix + "login_%");
            for (Message message : ownMessages.list()) {
                String key = message.getSearchKey();
                if (key != null && key.startsWith(languagePrefix + "login_")) {
                    addLoginLabel(labels, MESSAGE_PREFIX + key.substring(languagePrefix.length()),
                            message.getMessageText());
                }
            }
        }
        return labels;
    }

    /**
     * Gives the prefix of the search keys of the messages of a language: {@code ETMETA_ES_} for {@code es_ES}.
     *
     * @param language the code of the language
     * @return the prefix, or null for English, whose texts are the base messages
     */
    static String languagePrefix(String language) {
        String code = StringUtils.substringBefore(StringUtils.defaultString(language), "_").toUpperCase();
        if (StringUtils.isBlank(code) || BASE_LANGUAGE_CODE.equals(code)) {
            return null;
        }
        return MESSAGE_PREFIX + code + "_";
    }

    /**
     * Adds a text when its key is one of the login screen. The query pattern lets any character stand for the
     * underscore of the prefix, so the key is checked again here.
     */
    private static void addLoginLabel(Map<String, String> labels, String key, String text) {
        if (key != null && key.startsWith(LOGIN_KEY_PREFIX) && text != null) {
            labels.put(key, text);
        }
    }

    static JSONObject toJSON(Map<String, String> labels) throws JSONException {
        JSONObject result = new JSONObject();
        for (Map.Entry<String, String> label : labels.entrySet()) {
            result.put(label.getKey(), label.getValue());
        }
        return result;
    }
}
