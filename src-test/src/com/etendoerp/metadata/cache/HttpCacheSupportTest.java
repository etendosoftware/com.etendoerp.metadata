/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance
 * with the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright (C) 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */

package com.etendoerp.metadata.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;

import javax.servlet.http.HttpServletRequest;

import org.hibernate.query.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.User;
import org.openbravo.model.ad.system.Language;

import com.etendoerp.metadata.service.AbstractMockedContextTest;
import com.etendoerp.metadata.utils.Constants;

/** Unit tests for {@link HttpCacheSupport}. */
@ExtendWith(MockitoExtension.class)
class HttpCacheSupportTest extends AbstractMockedContextTest {

    private static final String ROLE_ID = "role-1";
    private static final String LANGUAGE_ID = "lang-1";
    private static final String QUOTED_ETAG = "\"abc123\"";

    @Mock Role role;
    @Mock User user;
    @Mock Language language;
    @Mock Query<Date> query;
    @Mock Query<Object[]> messagesQuery;
    @Mock Query<Object[]> translationsQuery;

    @Test
    void isCacheableTrueForAllowlistedGetEndpoints() {
        assertTrue(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), Constants.SESSION_PATH));
        assertTrue(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), Constants.LABELS_PATH));
        assertTrue(HttpCacheSupport.isCacheable(mockRequest(Constants.HEAD), Constants.SESSION_PATH));
    }

    @Test
    void isCacheableFalseForNonGetMethods() {
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.POST), Constants.LABELS_PATH));
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.PUT), Constants.SESSION_PATH));
    }

    @Test
    void isCacheableFalseForMenuWhichUsesABodyETag() {
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), Constants.MENU_PATH));
        assertNull(HttpCacheSupport.computeETag(Constants.MENU_PATH));
    }

    @Test
    void isCacheableFalseForMutableEndpoints() {
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), Constants.TAB_PATH + "123"));
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), Constants.PROCESS_EXECUTION_PATH));
        assertFalse(HttpCacheSupport.isCacheable(mockRequest(Constants.GET), "/unknown"));
    }

    @Test
    void computeETagForSessionUsesUserAndRole() throws Exception {
        when(user.getId()).thenReturn("user-1");
        when(role.getId()).thenReturn(ROLE_ID);
        when(obContext.getUser()).thenReturn(user);
        when(obContext.getRole()).thenReturn(role);
        when(session.createQuery(argThat(s -> s != null && s.contains("ADRole")), eq(Date.class)))
                .thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.uniqueResult()).thenReturn(new Date(5000L));

        String[] etag = new String[1];
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.SESSION_PATH));

        assertNotNull(etag[0]);
    }

    @Test
    void computeETagForSessionNullWhenUserMissing() throws Exception {
        when(obContext.getUser()).thenReturn(null);

        String[] etag = new String[1];
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.SESSION_PATH));

        assertNull(etag[0]);
    }

    /**
     * Computes the labels ETag with the given state of the messages and of their translations.
     *
     * @param messages     the {@code max(updated), count(id)} row of AD_Message
     * @param translations the {@code max(updated), count(id)} row of AD_Message_Trl for the language
     * @return the ETag
     * @throws Exception if the mocked context fails
     */
    private String labelsETag(Object[] messages, Object[] translations) throws Exception {
        when(language.getId()).thenReturn(LANGUAGE_ID);
        when(obContext.getLanguage()).thenReturn(language);
        when(session.createQuery(anyString(), eq(Date.class))).thenReturn(query);
        when(query.uniqueResult()).thenReturn(new Date(9000L));
        when(session.createQuery(argThat(s -> s != null && s.contains("from ADMessage m")), eq(Object[].class)))
                .thenReturn(messagesQuery);
        when(session.createQuery(argThat(s -> s != null && s.contains("from ADMessageTrl")), eq(Object[].class)))
                .thenReturn(translationsQuery);
        when(messagesQuery.uniqueResult()).thenReturn(messages);
        when(translationsQuery.uniqueResult()).thenReturn(translations);

        String[] etag = new String[1];
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.LABELS_PATH));
        return etag[0];
    }

    private static Object[] state(long updated, long count) {
        return new Object[] { new Date(updated), count };
    }

    /**
     * The labels ETag is computed from the language, the modules and the messages, and reads the translations
     * of the session language.
     *
     * @throws Exception if the mocked context fails
     */
    @Test
    void computeETagForLabelsUsesLanguageAndModuleVersions() throws Exception {
        assertNotNull(labelsETag(state(1000L, 10L), state(2000L, 5L)));
        verify(translationsQuery).setParameter("languageId", LANGUAGE_ID);
    }

    /**
     * A message edited without a module update changes the labels ETag.
     *
     * @throws Exception if the mocked context fails
     */
    @Test
    void computeETagForLabelsChangesWhenAMessageChanges() throws Exception {
        String before = labelsETag(state(1000L, 10L), state(2000L, 5L));

        assertNotEquals(before, labelsETag(state(1500L, 10L), state(2000L, 5L)));
    }

    /**
     * A deleted message changes the labels ETag even when the last change stays the same.
     *
     * @throws Exception if the mocked context fails
     */
    @Test
    void computeETagForLabelsChangesWhenAMessageIsDeleted() throws Exception {
        String before = labelsETag(state(1000L, 10L), state(2000L, 5L));

        assertNotEquals(before, labelsETag(state(1000L, 9L), state(2000L, 5L)));
    }

    /**
     * A translation added or edited changes the labels ETag.
     *
     * @throws Exception if the mocked context fails
     */
    @Test
    void computeETagForLabelsChangesWhenATranslationChanges() throws Exception {
        String before = labelsETag(state(1000L, 10L), state(2000L, 5L));

        assertNotEquals(before, labelsETag(state(1000L, 10L), state(2500L, 6L)));
    }

    /**
     * Tables without rows still give an ETag.
     *
     * @throws Exception if the mocked context fails
     */
    @Test
    void computeETagForLabelsWithoutMessages() throws Exception {
        assertNotNull(labelsETag(null, new Object[] { null, 0L }));
    }

    @Test
    void computeETagForLabelsNullWhenLanguageMissing() throws Exception {
        when(obContext.getLanguage()).thenReturn(null);

        String[] etag = new String[1];
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.LABELS_PATH));

        assertNull(etag[0]);
    }

    @Test
    void isConditionalMethodTrueOnlyForGetAndHead() {
        assertTrue(HttpCacheSupport.isConditionalMethod(mockRequest(Constants.GET)));
        assertTrue(HttpCacheSupport.isConditionalMethod(mockRequest(Constants.HEAD)));
        assertFalse(HttpCacheSupport.isConditionalMethod(mockRequest(Constants.POST)));
        assertFalse(HttpCacheSupport.isConditionalMethod(mockRequest(null)));
    }

    @Test
    void computeBodyETagIsQuotedStableAndChangesWithTheBody() {
        String etag = HttpCacheSupport.computeBodyETag("{\"a\":1}");

        assertNotNull(etag);
        assertTrue(etag.startsWith("\"") && etag.endsWith("\""));
        assertEquals(etag, HttpCacheSupport.computeBodyETag("{\"a\":1}"));
        assertNotEquals(etag, HttpCacheSupport.computeBodyETag("{\"a\":2}"));
    }

    @Test
    void computeBodyETagIgnoresSerializationTimestamps() {
        String first = "{\"id\":\"1\",\"recordTime\":1791483634710,\"tabs\":[{\"recordTime\":1791483634715}]}";
        String second = "{\"id\":\"1\",\"recordTime\":1791483634954,\"tabs\":[{\"recordTime\":1791483634955}]}";
        String changed = "{\"id\":\"2\",\"recordTime\":1791483634954,\"tabs\":[{\"recordTime\":1791483634955}]}";

        assertEquals(HttpCacheSupport.computeBodyETag(first), HttpCacheSupport.computeBodyETag(second));
        assertNotEquals(HttpCacheSupport.computeBodyETag(first), HttpCacheSupport.computeBodyETag(changed));
    }

    @Test
    void computeBodyETagNullForNullBody() {
        assertNull(HttpCacheSupport.computeBodyETag(null));
    }

    @Test
    void matchesReturnsTrueForWildcard() {
        assertTrue(HttpCacheSupport.matches("*", QUOTED_ETAG));
    }

    @Test
    void matchesReturnsTrueForExactSingleValue() {
        assertTrue(HttpCacheSupport.matches(QUOTED_ETAG, QUOTED_ETAG));
    }

    @Test
    void matchesReturnsTrueForCommaSeparatedMultiValue() {
        assertTrue(HttpCacheSupport.matches("\"zzz\", " + QUOTED_ETAG + ", \"yyy\"", QUOTED_ETAG));
    }

    @Test
    void matchesReturnsFalseForMismatch() {
        assertFalse(HttpCacheSupport.matches("\"other\"", QUOTED_ETAG));
    }

    @Test
    void matchesReturnsFalseForNullOrBlankHeader() {
        assertFalse(HttpCacheSupport.matches(null, QUOTED_ETAG));
        assertFalse(HttpCacheSupport.matches("", QUOTED_ETAG));
    }

    @Test
    void matchesAcceptsWeakValidators() {
        assertTrue(HttpCacheSupport.matches("W/" + QUOTED_ETAG, QUOTED_ETAG));
        assertTrue(HttpCacheSupport.matches("\"zzz\", W/" + QUOTED_ETAG, QUOTED_ETAG));
    }

    @Test
    void matchesReturnsFalseWithoutAnETag() {
        assertFalse(HttpCacheSupport.matches(QUOTED_ETAG, null));
    }

    @Test
    void computeETagNullForPathsWithoutAFingerprint() throws Exception {
        String[] etag = { "unset" };
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.MENU_PATH));

        assertNull(etag[0]);
    }

    @Test
    void computeETagNullWhenTheFingerprintFails() throws Exception {
        when(obContext.getUser()).thenThrow(new IllegalStateException("no context"));

        String[] etag = { "unset" };
        runWithMockedContext(() -> etag[0] = HttpCacheSupport.computeETag(Constants.SESSION_PATH));

        assertNull(etag[0]);
    }

    private HttpServletRequest mockRequest(String method) {
        HttpServletRequest req = org.mockito.Mockito.mock(HttpServletRequest.class);
        when(req.getMethod()).thenReturn(method);
        return req;
    }
}
