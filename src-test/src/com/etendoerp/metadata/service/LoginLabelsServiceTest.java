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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.dal.service.OBQuery;
import org.openbravo.model.ad.system.Language;
import org.openbravo.model.ad.ui.Message;
import org.openbravo.model.ad.ui.MessageTrl;

import com.etendoerp.metadata.utils.Utils;

/**
 * Tests {@link LoginLabelsService}: the texts of the login screen, answered before the user logs in.
 */
class LoginLabelsServiceTest {
    private static final String SPANISH = "es_ES";
    private static final String SIGN_IN = "Sign in";

    private static final String TITLE_KEY = "ETMETA_login_title";
    private static final String SUBTITLE_KEY = "ETMETA_login_subtitle";

    private MockedStatic<OBDal> obDal;
    private OBDal dal;

    /**
     * Mocks the data access layer.
     */
    @BeforeEach
    void setUp() {
        obDal = mockStatic(OBDal.class);
        dal = mock(OBDal.class);
        obDal.when(OBDal::getInstance).thenReturn(dal);
    }

    /**
     * Closes the static mock.
     */
    @AfterEach
    void tearDown() {
        obDal.close();
    }

    @SuppressWarnings("unchecked")
    private <T extends org.openbravo.base.structure.BaseOBObject> OBQuery<T> stubQuery(Class<T> type, List<T> rows) {
        OBQuery<T> query = mock(OBQuery.class);
        when(dal.createQuery(eq(type), anyString())).thenReturn(query);
        when(query.list()).thenReturn(rows);
        return query;
    }

    private static Message message(String key, String text) {
        Message message = mock(Message.class);
        when(message.getSearchKey()).thenReturn(key);
        when(message.getMessageText()).thenReturn(text);
        return message;
    }

    private static MessageTrl translation(String key, String text) {
        Message base = message(key, null);
        MessageTrl translation = mock(MessageTrl.class);
        when(translation.getMessage()).thenReturn(base);
        when(translation.getMessageText()).thenReturn(text);
        return translation;
    }

    /**
     * Without a requested language the texts are in the default one, with no lookup.
     */
    @Test
    void resolveLanguageUsesTheDefaultWhenNoneIsRequested() {
        assertEquals(LoginLabelsService.DEFAULT_LANGUAGE, LoginLabelsService.resolveLanguage(null));
        assertEquals(LoginLabelsService.DEFAULT_LANGUAGE, LoginLabelsService.resolveLanguage("  "));
        verify(dal, never()).createQuery(eq(Language.class), anyString());
    }

    /**
     * A language that is an active system language is answered as it was asked.
     */
    @Test
    void resolveLanguageKeepsAnActiveSystemLanguage() {
        OBQuery<Language> query = stubQuery(Language.class, List.of());
        when(query.uniqueResult()).thenReturn(mock(Language.class));

        assertEquals(SPANISH, LoginLabelsService.resolveLanguage(SPANISH));
    }

    /**
     * A language that does not exist, or is not an active system one, falls back to the default.
     */
    @Test
    void resolveLanguageFallsBackWhenTheLanguageIsUnknown() {
        OBQuery<Language> query = stubQuery(Language.class, List.of());
        when(query.uniqueResult()).thenReturn(null);

        assertEquals(LoginLabelsService.DEFAULT_LANGUAGE, LoginLabelsService.resolveLanguage("xx_XX"));
    }

    /**
     * The translation replaces the base text, and a message without translation keeps its base text.
     */
    @Test
    void readLabelsAnswersTheTranslationOverTheBaseText() {
        stubQuery(Message.class, List.of(message(TITLE_KEY, SIGN_IN), message(SUBTITLE_KEY, "Welcome")));
        stubQuery(MessageTrl.class, List.of(translation(TITLE_KEY, "Iniciar sesión")));

        Map<String, String> labels = LoginLabelsService.readLabels(SPANISH);

        assertEquals("Iniciar sesión", labels.get(TITLE_KEY));
        assertEquals("Welcome", labels.get(SUBTITLE_KEY));
    }

    /**
     * The messages of the language are never read by their own search key: the text of a language is its
     * translation (AD_MESSAGE_TRL), as in Classic.
     */
    @Test
    void readLabelsReadsOnlyTheBaseMessagesAndTheirTranslations() {
        OBQuery<Message> baseQuery = stubQuery(Message.class, List.of(message(TITLE_KEY, SIGN_IN)));
        stubQuery(MessageTrl.class, List.of());

        LoginLabelsService.readLabels("en_US");

        verify(baseQuery).setNamedParameter("prefix", LoginLabelsService.LOGIN_KEY_PREFIX + "%");
        verify(dal, org.mockito.Mockito.times(1)).createQuery(eq(Message.class), anyString());
    }

    /**
     * The query pattern lets any character stand for the underscore, so the keys that only look like the prefix
     * are discarded.
     */
    @Test
    void readLabelsDiscardsTheKeysOutsideTheLoginPrefix() {
        stubQuery(Message.class, List.of(message(TITLE_KEY, SIGN_IN), message("ETMETAXloginXother", "Hidden"),
                message("ETMETA_forms_secret", "Hidden")));
        stubQuery(MessageTrl.class, List.of());

        Map<String, String> labels = LoginLabelsService.readLabels("en_US");

        assertEquals(Map.of(TITLE_KEY, SIGN_IN), labels);
    }

    /**
     * The labels are answered as a flat JSON object.
     *
     * @throws Exception if the JSON cannot be read
     */
    @Test
    void toJSONAnswersAFlatObject() throws Exception {
        JSONObject json = LoginLabelsService.toJSON(Map.of(TITLE_KEY, SIGN_IN));

        assertEquals(SIGN_IN, json.getString(TITLE_KEY));
        assertFalse(json.has(SUBTITLE_KEY));
    }

    /**
     * The service answers the texts of the login screen as JSON, in the language that was asked for, and leaves the
     * administrator mode as it found it.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void processAnswersTheLoginTextsOfTheRequestedLanguage() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        StringWriter body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body));
        Language english = mock(Language.class);
        OBQuery<Language> languages = stubQuery(Language.class, List.of(english));
        when(languages.uniqueResult()).thenReturn(english);
        stubQuery(Message.class, List.of(message(TITLE_KEY, SIGN_IN)));
        stubQuery(MessageTrl.class, List.of());

        try (MockedStatic<Utils> utils = mockStatic(Utils.class);
            MockedStatic<OBContext> context = mockStatic(OBContext.class)) {
            utils.when(() -> Utils.getRequestData(request))
                .thenReturn(new JSONObject().put("language", LoginLabelsService.DEFAULT_LANGUAGE));

            new LoginLabelsService(request, response).process();

            context.verify(OBContext::restorePreviousMode);
        } finally {
            MetadataService.clear();
        }

        assertEquals(SIGN_IN, new JSONObject(body.toString()).getString(TITLE_KEY));
    }
}
