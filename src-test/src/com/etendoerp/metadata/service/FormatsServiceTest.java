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

package com.etendoerp.metadata.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import java.util.Properties;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.openbravo.base.ConfigParameters;
import org.openbravo.base.secureApp.LoginUtils;
import org.openbravo.base.secureApp.VariablesSecureApp;
import org.openbravo.base.session.OBPropertiesProvider;

/**
 * Tests {@link FormatsService}: the number masks of the installation, as the session of the user holds them.
 */
class FormatsServiceTest {
    private static final String AMOUNT_MASK = "#,##0.00";
    private static final String QUANTITY_KEY = "#FORMATOUTPUT|QTYRELATION";
    private static final String QUANTITY = "quantity";
    private static final String DATE_PATTERN = "dd-MM-yyyy";
    private static final String DATE_PROPERTY = "dateFormat.java";
    private static final String EMPTY_KEY = "empty";
    private static final String AMOUNT_KEY = "#FORMATOUTPUT|EURORELATION";

    private HttpServletRequest request;
    private HttpServletResponse response;
    private StringWriter body;

    /**
     * Builds a request and a response that keeps what the service writes.
     *
     * @throws Exception if the writer cannot be set up
     */
    @BeforeEach
    void setUp() throws Exception {
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body));
    }

    /** Releases the request and response bound to the thread. */
    @AfterEach
    void tearDown() {
        MetadataService.clear();
    }

    private JSONObject formatsFor(Map<String, String> session) throws Exception {
        try (MockedConstruction<VariablesSecureApp> ignored = mockConstruction(VariablesSecureApp.class,
            (vars, context) -> when(vars.getSessionValue(org.mockito.ArgumentMatchers.anyString())).thenAnswer(
                invocation -> session.get(invocation.<String>getArgument(0))))) {
            new FormatsService(request, response) {
                @Override
                void loadNumberFormats(VariablesSecureApp vars) {
                    // The session of the test already holds what it needs
                }

                @Override
                String dateFormat(VariablesSecureApp vars, String sessionKey, String propertyKey) {
                    String pattern = vars.getSessionValue(sessionKey);
                    return pattern == null || pattern.isBlank() ? null : pattern;
                }
            }.process();
        }
        return new JSONObject(body.toString());
    }

    private JSONObject masksFor(Map<String, String> session) throws Exception {
        return formatsFor(session).getJSONObject("masks");
    }

    /**
     * Every mask the session holds is sent under the name of its kind of number.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void sendsTheMaskOfEachKindOfNumber() throws Exception {
        JSONObject masks = masksFor(Map.of(
            AMOUNT_KEY, AMOUNT_MASK,
            "#FORMATOUTPUT|PRICERELATION", AMOUNT_MASK,
            "#FORMATOUTPUT|INTEGERRELATION", "#,##0",
            QUANTITY_KEY, "#,##0.###",
            "#FORMATOUTPUT|GENERALQTYRELATION", "#,##0.######"));

        assertEquals(AMOUNT_MASK, masks.getString("amount"));
        assertEquals(AMOUNT_MASK, masks.getString("price"));
        assertEquals("#,##0", masks.getString("integer"));
        assertEquals("#,##0.###", masks.getString(QUANTITY));
        assertEquals("#,##0.######", masks.getString("generalQuantity"));
    }

    /**
     * A mask the installation changed is sent as it is, so the interface follows it.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void sendsAMaskTheInstallationChanged() throws Exception {
        JSONObject masks = masksFor(Map.of(QUANTITY_KEY, "#,##0.#####"));

        assertEquals("#,##0.#####", masks.getString(QUANTITY));
    }

    /**
     * A mask the session does not hold, or holds blank, is left out: the interface keeps the default of Classic.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void leavesOutTheMasksTheSessionDoesNotHold() throws Exception {
        Map<String, String> session = new java.util.HashMap<>();
        session.put(AMOUNT_KEY, AMOUNT_MASK);
        session.put(QUANTITY_KEY, "  ");
        JSONObject masks = masksFor(session);

        assertTrue(masks.has("amount"));
        assertFalse(masks.has(QUANTITY));
        assertFalse(masks.has("price"));
        assertEquals(1, masks.length());
    }

    /**
     * The date patterns of the installation are sent as the session holds them, and left out when it holds none.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void sendsTheDatePatternsOfTheInstallation() throws Exception {
        JSONObject formats = formatsFor(Map.of("#AD_JavaDateFormat", DATE_PATTERN,
            "#AD_JavaDateTimeFormat", "dd-MM-yyyy HH:mm:ss"));

        assertEquals(DATE_PATTERN, formats.getString("dateFormat"));
        assertEquals("dd-MM-yyyy HH:mm:ss", formats.getString("dateTimeFormat"));
    }

    /**
     * A session without date patterns sends none, so the UI keeps the format of the browser.
     *
     * @throws Exception if the response cannot be read
     */
    @Test
    void leavesOutTheDatePatternsTheSessionDoesNotHold() throws Exception {
        JSONObject formats = formatsFor(Map.of());

        assertFalse(formats.has("dateFormat"));
        assertFalse(formats.has("dateTimeFormat"));
    }

    /**
     * A session that never went through the Classic servlets does not hold the number formats: they are read once
     * from {@code Format.xml}, and not again when the session already has them.
     */
    @Test
    void theNumberFormatsAreReadOnlyWhenTheSessionHasNone() {
        ServletContext servletContext = mock(ServletContext.class);
        when(request.getServletContext()).thenReturn(servletContext);
        ConfigParameters parameters = mock(ConfigParameters.class);
        when(parameters.getFormatPath()).thenReturn("/formats");
        VariablesSecureApp vars = mock(VariablesSecureApp.class);
        when(vars.getSessionValue(AMOUNT_KEY)).thenReturn("", AMOUNT_MASK);

        try (MockedStatic<ConfigParameters> config = mockStatic(ConfigParameters.class);
            MockedStatic<LoginUtils> login = mockStatic(LoginUtils.class)) {
            config.when(() -> ConfigParameters.retrieveFrom(servletContext)).thenReturn(parameters);
            FormatsService service = new FormatsService(request, response);

            service.loadNumberFormats(vars);
            service.loadNumberFormats(vars);

            login.verify(() -> LoginUtils.readNumberFormat(vars, "/formats"), times(1));
        }
    }

    /**
     * A date pattern the session holds is used; when it holds none, the one of {@code Openbravo.properties} is.
     */
    @Test
    void theDatePatternComesFromTheSessionOrFromTheProperties() {
        VariablesSecureApp vars = mock(VariablesSecureApp.class);
        when(vars.getSessionValue("session")).thenReturn(DATE_PATTERN);
        when(vars.getSessionValue(EMPTY_KEY)).thenReturn(" ");
        Properties properties = new Properties();
        properties.setProperty(DATE_PROPERTY, "dd/MM/yyyy");
        OBPropertiesProvider provider = mock(OBPropertiesProvider.class);
        when(provider.getOpenbravoProperties()).thenReturn(properties);
        FormatsService service = new FormatsService(request, response);

        try (MockedStatic<OBPropertiesProvider> obProperties = mockStatic(OBPropertiesProvider.class)) {
            obProperties.when(OBPropertiesProvider::getInstance).thenReturn(provider);

            assertEquals(DATE_PATTERN, service.dateFormat(vars, "session", DATE_PROPERTY));
            assertEquals("dd/MM/yyyy", service.dateFormat(vars, EMPTY_KEY, DATE_PROPERTY));
            assertEquals(null, service.dateFormat(vars, EMPTY_KEY, "unknown"));
        }
    }
}
