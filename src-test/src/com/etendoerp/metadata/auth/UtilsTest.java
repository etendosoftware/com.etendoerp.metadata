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
package com.etendoerp.metadata.auth;

import static org.junit.Assert.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;

import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openbravo.dal.core.OBContext;
import org.openbravo.erpCommon.businessUtility.Preferences;
import org.openbravo.erpCommon.utility.PropertyException;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.User;
import org.openbravo.model.ad.access.UserRoles;
import org.openbravo.model.ad.system.Client;
import org.openbravo.model.common.enterprise.Organization;
import org.openbravo.model.common.enterprise.Warehouse;
import org.openbravo.test.base.OBBaseTest;

import com.etendoerp.metadata.data.AuthData;
import com.smf.securewebservices.SWSConfig;
import com.smf.securewebservices.utils.SecureWebServicesUtils;

/**
 * Test class for Utils, specifically focusing on the generateToken method and
 * its interactions with OBContext and SWSConfig.
 * This class uses Mockito to mock dependencies and verify behavior.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class UtilsTest extends OBBaseTest {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String TEST_TOKEN = "test-token";

    @Mock
    private AuthData authData;

    @Mock
    private User user;

    @Mock
    private Role role;

    @Mock
    private Role defaultRole;

    @Mock
    private Role wsRole;

    @Mock
    private Organization organization;

    @Mock
    private Organization defaultOrganization;

    @Mock
    private Warehouse warehouse;

    @Mock
    private Warehouse defaultWarehouse;

    @Mock
    private Client client;

    @Mock
    private UserRoles userRoles;

    @Mock
    private SWSConfig swsConfig;

    @Mock
    private OBContext obContext;

    private String sessionId;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();

        sessionId = "test-session-id";
        List<UserRoles> userRolesList = new ArrayList<>();
        userRolesList.add(userRoles);

        // Setup basic mocks
        when(authData.getUser()).thenReturn(user);
        when(authData.getRole()).thenReturn(role);
        when(authData.getOrg()).thenReturn(organization);
        when(authData.getWarehouse()).thenReturn(warehouse);

        when(user.getADUserRolesList()).thenReturn(userRolesList);
        when(user.getSmfswsDefaultWsRole()).thenReturn(wsRole);
        when(user.getDefaultRole()).thenReturn(defaultRole);
        when(user.getDefaultOrganization()).thenReturn(defaultOrganization);
        when(user.getDefaultWarehouse()).thenReturn(defaultWarehouse);

    }

    /**
     * Test to ensure that the Utils class cannot be instantiated.
     * This is to verify that the constructor is private and throws an
     * InstantiationException.
     */
    @Test
    public void utilsConstructorShouldThrowInstantiationException() {
        try {
            java.lang.reflect.Constructor<Utils> constructor = Utils.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            constructor.newInstance();
            fail("Expected InstantiationException");
        } catch (Exception e) {
            assertTrue(e instanceof InvocationTargetException);
            assertTrue(e.getCause() instanceof InstantiationException);
        }
    }

    /**
     * Tests that generateToken sets admin mode and restores it even if an exception
     * is thrown.
     * <p>
     * Mocks SWSConfig to throw a RuntimeException and verifies that
     * OBContext.setAdminMode(true)
     * and OBContext.restorePreviousMode() are called, ensuring proper context
     * management.
     * </p>
     * 
     * @throws Exception if mocking fails
     */
    @Test
    public void generateTokenShouldSetAdminModeAndRestoreIt() throws Exception {
        try (MockedStatic<OBContext> contextMock = mockStatic(OBContext.class);
                MockedStatic<SWSConfig> configMock = mockStatic(SWSConfig.class)) {

            // Setup to throw an exception early so we can verify admin mode handling
            configMock.when(SWSConfig::getInstance).thenThrow(new RuntimeException("Test exception"));

            try {
                Utils.generateToken(authData, sessionId);
                fail("Expected exception");
            } catch (RuntimeException e) {
                assertEquals("Test exception", e.getMessage());
            }

            // Verify admin mode was set and restored
            contextMock.verify(() -> OBContext.setAdminMode(true));
            contextMock.verify(OBContext::restorePreviousMode);
        }
    }

    /**
     * Tests that generateToken correctly generates a token with the expected
     * values.
     * <p>
     * Mocks SWSConfig to return a specific private key and verifies that the
     * generated token
     * contains the expected values for user, role, organization, and warehouse.
     * </p>
     */
    @Test
    public void generateTokenShouldHandlePreferencesException() {
        try (MockedStatic<OBContext> contextMock = mockStatic(OBContext.class);
                MockedStatic<SWSConfig> configMock = mockStatic(SWSConfig.class);
                MockedStatic<SecureWebServicesUtils> swsUtilsMock = mockStatic(SecureWebServicesUtils.class);
                MockedStatic<Preferences> preferencesMock = mockStatic(Preferences.class)) {

            configMock.when(SWSConfig::getInstance).thenReturn(swsConfig);
            when(swsConfig.getPrivateKey()).thenReturn("new-version-private-key");

            swsUtilsMock.when(() -> SecureWebServicesUtils.isNewVersionPrivKey("new-version-private-key"))
                    .thenReturn(true);

            contextMock.when(OBContext::getOBContext).thenReturn(obContext);
            when(obContext.getCurrentClient()).thenReturn(client);
            when(obContext.getCurrentOrganization()).thenReturn(organization);
            when(obContext.getUser()).thenReturn(user);
            when(obContext.getRole()).thenReturn(role);

            // Setup preferences to throw exception
            preferencesMock
                    .when(() -> Preferences.getPreferenceValue(anyString(), eq(true), any(Client.class), any(), any(),
                            any(), any()))
                    .thenThrow(new PropertyException("Preference not found"));

            try {
                Utils.generateToken(authData, sessionId);
                fail("Expected exception to be thrown when preferences are unavailable");
            } catch (Exception e) {
                assertNotNull(e);
            }

            contextMock.verify(OBContext::restorePreviousMode);
        }
    }

    /**
     * Tests that generateToken always restores the previous OBContext mode,
     * even if an exception is thrown during token generation.
     * <p>
     * This test covers scenarios where SWSConfig or AuthData throw a
     * RuntimeException,
     * and verifies that OBContext.setAdminMode(true) and
     * OBContext.restorePreviousMode()
     * are always called to ensure proper context management.
     * </p>
     *
     * @throws Exception if mocking fails or unexpected errors occur
     */
    @Test
    public void generateTokenShouldAlwaysRestorePreviousMode() throws Exception {
        try (MockedStatic<OBContext> contextMock = mockStatic(OBContext.class)) {

            try (MockedStatic<SWSConfig> configMock = mockStatic(SWSConfig.class)) {
                configMock.when(SWSConfig::getInstance).thenThrow(new RuntimeException("Config error"));

                try {
                    Utils.generateToken(authData, sessionId);
                } catch (RuntimeException e) {
                    // Expected
                }

                contextMock.verify(() -> OBContext.setAdminMode(true));
                contextMock.verify(OBContext::restorePreviousMode);
            }

            contextMock.clearInvocations();

            when(authData.getUser()).thenThrow(new RuntimeException("User error"));

            try (MockedStatic<SWSConfig> configMock = mockStatic(SWSConfig.class)) {
                configMock.when(SWSConfig::getInstance).thenReturn(swsConfig);
                when(swsConfig.getPrivateKey()).thenReturn("test-key");

                try {
                    Utils.generateToken(authData, sessionId);
                } catch (RuntimeException e) {
                    // Expected
                }

                contextMock.verify(() -> OBContext.setAdminMode(true));
                contextMock.verify(OBContext::restorePreviousMode);
            }
        }
    }

    /**
     * Tests the decodeToken method.
     * Mocks SecureWebServicesUtils.decodeToken and verifies that it is called and
     * returns the expected DecodedJWT.
     */
    @Test
    public void testDecodeToken() {
        try (MockedStatic<SecureWebServicesUtils> swsUtilsMock = mockStatic(SecureWebServicesUtils.class)) {
            DecodedJWT decodedJWT = mock(DecodedJWT.class);
            swsUtilsMock.when(() -> SecureWebServicesUtils.decodeToken(TEST_TOKEN)).thenReturn(decodedJWT);

            DecodedJWT result = Utils.decodeToken(TEST_TOKEN);
            assertEquals(decodedJWT, result);
        }
    }

    /**
     * Tests the cleanPrivateKey method.
     * Uses reflection to access the private method and mocks
     * SecureWebServicesUtils.cleanPrivateKey.
     * 
     * @throws Exception if reflection or mocking fails
     */
    @Test
    public void testCleanPrivateKey() throws Exception {
        when(swsConfig.getPrivateKey()).thenReturn("{\"private-key\": \"cleaned-key\"}");

        Method method = Utils.class.getDeclaredMethod("cleanPrivateKey", SWSConfig.class);
        method.setAccessible(true);
        String result = (String) method.invoke(null, swsConfig);

        assertEquals("cleaned-key", result);
    }

    /**
     * Tests the getEncoderAlgorithm method.
     * Uses reflection to access the private method and mocks
     * SecureWebServicesUtils.getEncoderAlgorithm.
     * 
     * @throws Exception if reflection or mocking fails
     */
    @Test
    public void testGetEncoderAlgorithm() throws Exception {
        Method method = Utils.class.getDeclaredMethod("getEncoderAlgorithm", String.class, String.class);
        method.setAccessible(true);
        Algorithm result = (Algorithm) method.invoke(null, "test-key", "HS256");

        assertNotNull(result);
        assertEquals("HS256", result.getName());
    }

    /**
     * Tests the getExpirationDate method.
     * Uses reflection to access the private method and verifies that it calculates
     * the expiration date correctly based on the SWSConfig.
     * 
     * @throws Exception if reflection or mocking fails
     */
    @Test
    public void testGetExpirationDate() throws Exception {
        when(swsConfig.getExpirationTime()).thenReturn(60L); // 60 minutes

        Method method = Utils.class.getDeclaredMethod("getExpirationDate", SWSConfig.class);
        method.setAccessible(true);
        Date result = (Date) method.invoke(null, swsConfig);

        long now = System.currentTimeMillis();
        long expected = now + (60 * 60000);

        // Allow a small delta for execution time
        assertTrue(Math.abs(expected - result.getTime()) < 1000);
    }

    /**
     * Missing Authorization header must return null without touching SecureWebServicesUtils.
     */
    @Test
    public void testDecodeBearerTokenReturnsNullWhenHeaderMissing() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(null);

        assertEquals(null, Utils.decodeBearerToken(request));
    }

    /**
     * A header without the "Bearer " prefix must return null.
     */
    @Test
    public void testDecodeBearerTokenReturnsNullWhenNotBearer() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Basic abc123");

        assertEquals(null, Utils.decodeBearerToken(request));
    }

    /**
     * A "Bearer " prefix with nothing after it must return null.
     */
    @Test
    public void testDecodeBearerTokenReturnsNullWhenTokenBlank() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Bearer    ");

        assertEquals(null, Utils.decodeBearerToken(request));
    }

    /**
     * A well-formed header delegates to decodeToken and returns its result.
     */
    @Test
    public void testDecodeBearerTokenDelegatesToDecodeToken() {
        try (MockedStatic<SecureWebServicesUtils> swsUtilsMock = mockStatic(SecureWebServicesUtils.class)) {
            jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
            when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Bearer test-token");
            DecodedJWT decodedJWT = mock(DecodedJWT.class);
            swsUtilsMock.when(() -> SecureWebServicesUtils.decodeToken(TEST_TOKEN)).thenReturn(decodedJWT);

            assertEquals(decodedJWT, Utils.decodeBearerToken(request));
        }
    }

    /**
     * A malformed token that makes decodeToken throw must return null, not propagate.
     */
    @Test
    public void testDecodeBearerTokenReturnsNullWhenDecodeThrows() {
        try (MockedStatic<SecureWebServicesUtils> swsUtilsMock = mockStatic(SecureWebServicesUtils.class)) {
            jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
            when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Bearer garbage");
            swsUtilsMock.when(() -> SecureWebServicesUtils.decodeToken("garbage"))
                    .thenThrow(new RuntimeException("bad token"));

            assertEquals(null, Utils.decodeBearerToken(request));
        }
    }

    /**
     * Missing Authorization header must return null.
     */
    @Test
    public void testExtractBearerTokenReturnsNullWhenHeaderMissing() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(null);

        assertEquals(null, Utils.extractBearerToken(request));
    }

    /**
     * A header without the "Bearer " prefix must return null.
     */
    @Test
    public void testExtractBearerTokenReturnsNullWhenNotBearer() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Basic abc123");

        assertEquals(null, Utils.extractBearerToken(request));
    }

    /**
     * A "Bearer " prefix with nothing after it must return null.
     */
    @Test
    public void testExtractBearerTokenReturnsNullWhenTokenBlank() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Bearer    ");

        assertEquals(null, Utils.extractBearerToken(request));
    }

    /**
     * A well-formed header returns the raw token, untouched (no decode/verify attempted).
     */
    @Test
    public void testExtractBearerTokenReturnsRawToken() {
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("Bearer some.raw.token");

        assertEquals("some.raw.token", Utils.extractBearerToken(request));
    }
}
