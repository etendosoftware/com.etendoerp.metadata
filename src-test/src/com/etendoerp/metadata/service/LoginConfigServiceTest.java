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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Date;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.MockedStatic.Verification;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.businessUtility.Preferences;
import org.openbravo.erpCommon.utility.PropertyException;
import org.openbravo.model.ad.system.SystemInformation;
import org.openbravo.model.ad.utility.Image;

import com.etendoerp.metadata.exceptions.InternalServerException;
import com.etendoerp.metadata.utils.BrandingLogos;

/**
 * Tests {@link LoginConfigService}: the System-level {@code ForcedLoginURL} the login screen applies, and the
 * login logos of System Info with the addresses they link to.
 */
class LoginConfigServiceTest {

    private static final String FORCED_URL = "https://ui.example.com/";
    private static final String COMPANY_URL = "www.example.com";
    private static final long COMPANY_LOGO_VERSION = 1_700_000_000_000L;
    private static final String NO_VALUE = "";

    private MockedStatic<Preferences> preferences;
    private MockedStatic<OBContext> obContext;
    private MockedStatic<OBDal> obDalStatic;
    private OBDal obDal;

    /**
     * Mocks the preference lookup, the admin mode switches and the DAL that reads System Info.
     */
    @BeforeEach
    void setUp() {
        preferences = mockStatic(Preferences.class);
        obContext = mockStatic(OBContext.class);
        obDal = mock(OBDal.class);
        obDalStatic = mockStatic(OBDal.class);
        obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
    }

    /**
     * Closes the static mocks.
     */
    @AfterEach
    void tearDown() {
        preferences.close();
        obContext.close();
        obDalStatic.close();
    }

    /**
     * Runs the service and parses its answer.
     *
     * @return the JSON the service wrote
     * @throws Exception if the service fails or the answer cannot be parsed
     */
    private static JSONObject processAndRead() throws Exception {
        HttpServletResponse response = mock(HttpServletResponse.class);
        StringWriter body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body));

        new LoginConfigService(mock(HttpServletRequest.class), response).process();

        return new JSONObject(body.toString());
    }

    /** The System-level lookup of ForcedLoginURL, as classic Login.java does it. */
    private static final Verification FORCED_LOGIN_URL_LOOKUP = () -> Preferences.getPreferenceValue(
            eq(LoginConfigService.FORCED_LOGIN_URL_PREFERENCE), eq(true), (String) isNull(), isNull(), isNull(),
            isNull(), isNull());

    /**
     * Stubs the System-level lookup of ForcedLoginURL.
     *
     * @param value the value the preference holds
     */
    private void stubForcedLoginUrl(String value) {
        preferences.when(FORCED_LOGIN_URL_LOOKUP).thenReturn(value);
    }

    /**
     * The value stored at System level is answered.
     */
    @Test
    void readForcedLoginUrlAnswersTheSystemValue() {
        stubForcedLoginUrl(FORCED_URL);

        assertEquals(FORCED_URL, LoginConfigService.readForcedLoginUrl());
    }

    /**
     * An undefined or conflicting preference means the standard login.
     */
    @Test
    void readForcedLoginUrlIsEmptyWithoutThePreference() {
        preferences.when(FORCED_LOGIN_URL_LOOKUP).thenThrow(new PropertyException());

        assertEquals(NO_VALUE, LoginConfigService.readForcedLoginUrl());
    }

    /**
     * The service answers the value as JSON.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void processWritesTheForcedLoginUrl() throws Exception {
        stubForcedLoginUrl(FORCED_URL);

        assertEquals(FORCED_URL, processAndRead().getString(LoginConfigService.FORCED_LOGIN_URL));
    }

    /**
     * A configured login logo is answered with its version and its link; a missing one as null, as classic
     * {@code Login.java} only shows the configured ones.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void processWritesTheConfiguredLoginLogos() throws Exception {
        Image companyLogo = mock(Image.class);
        when(companyLogo.getUpdated()).thenReturn(new Date(COMPANY_LOGO_VERSION));
        SystemInformation systemInformation = mock(SystemInformation.class);
        when(systemInformation.getYourCompanyLoginImage()).thenReturn(companyLogo);
        when(systemInformation.getYourCompanyURL()).thenReturn(COMPANY_URL);
        when(obDal.get(SystemInformation.class, BrandingLogos.SYSTEM_INFORMATION_ID)).thenReturn(systemInformation);

        JSONObject config = processAndRead();

        assertEquals(COMPANY_LOGO_VERSION,
                config.getJSONObject(LoginConfigService.COMPANY_LOGIN_LOGO).getLong(BrandingLogos.VERSION));
        assertTrue(config.isNull(LoginConfigService.IT_SERVICE_LOGIN_LOGO));
        assertEquals(COMPANY_URL, config.getString(LoginConfigService.COMPANY_URL));
        assertEquals(NO_VALUE, config.getString(LoginConfigService.SUPPORT_URL));
    }

    /**
     * Without System Info there are no logos nor links: the login shows the Etendo logo.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void processWritesNoLogosWithoutSystemInformation() throws Exception {
        JSONObject config = processAndRead();

        assertTrue(config.isNull(LoginConfigService.COMPANY_LOGIN_LOGO));
        assertTrue(config.isNull(LoginConfigService.IT_SERVICE_LOGIN_LOGO));
        assertEquals(NO_VALUE, config.getString(LoginConfigService.COMPANY_URL));
    }

    /**
     * An answer that cannot be built is reported as an internal error.
     */
    @Test
    void processFailsWhenTheAnswerCannotBeBuilt() {
        stubForcedLoginUrl(FORCED_URL);
        LoginConfigService service = new LoginConfigService(mock(HttpServletRequest.class),
                mock(HttpServletResponse.class));

        try (MockedConstruction<JSONObject> ignored = mockConstruction(JSONObject.class,
                (json, context) -> when(json.put(anyString(), (Object) any())).thenThrow(new JSONException("broken")))) {
            assertThrows(InternalServerException.class, service::process);
        }
    }
}
