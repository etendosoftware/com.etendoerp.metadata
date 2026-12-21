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
package com.etendoerp.metadata.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Date;

import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.system.Client;
import org.openbravo.model.ad.system.ClientInformation;
import org.openbravo.model.ad.system.SystemInformation;
import org.openbravo.model.ad.utility.Image;

/**
 * Tests {@link BrandingLogos}: the menu logo with its System Info fallback, and the descriptions of the logos
 * the new UI requests.
 */
class BrandingLogosTest {

    private static final String CLIENT_ID = "client-id";
    private static final String IMAGE_ID = "image-id";
    private static final long UPDATED = 1_700_000_000_000L;

    private MockedStatic<OBDal> obDalStatic;
    private OBDal obDal;

    /**
     * Mocks the DAL that reads the information records.
     */
    @BeforeEach
    void setUp() {
        obDal = mock(OBDal.class);
        obDalStatic = mockStatic(OBDal.class);
        obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
    }

    /**
     * Closes the static mock.
     */
    @AfterEach
    void tearDown() {
        obDalStatic.close();
    }

    /**
     * Builds an image with a fixed id and update date.
     *
     * @return the image
     */
    private static Image image() {
        Image image = mock(Image.class);
        when(image.getId()).thenReturn(IMAGE_ID);
        when(image.getUpdated()).thenReturn(new Date(UPDATED));
        return image;
    }

    /**
     * Builds a client with the test id.
     *
     * @return the client
     */
    private static Client client() {
        Client client = mock(Client.class);
        when(client.getId()).thenReturn(CLIENT_ID);
        return client;
    }

    /**
     * Stubs the Client Info record of the test client with a menu image.
     *
     * @param menuImage the image of the record, or {@code null}
     */
    private void stubClientInformation(Image menuImage) {
        ClientInformation clientInformation = mock(ClientInformation.class);
        when(clientInformation.getYourCompanyMenuImage()).thenReturn(menuImage);
        when(obDal.get(ClientInformation.class, CLIENT_ID)).thenReturn(clientInformation);
    }

    /**
     * Stubs the System Info record with a menu image.
     *
     * @param menuImage the image of the record, or {@code null}
     */
    private void stubSystemInformation(Image menuImage) {
        SystemInformation systemInformation = mock(SystemInformation.class);
        when(systemInformation.getYourCompanyMenuImage()).thenReturn(menuImage);
        when(obDal.get(SystemInformation.class, BrandingLogos.SYSTEM_INFORMATION_ID)).thenReturn(systemInformation);
    }

    /**
     * The client's own menu logo wins over the System Info one.
     */
    @Test
    void menuLogoIsTheClientOne() {
        Image clientImage = image();
        stubClientInformation(clientImage);
        stubSystemInformation(image());

        assertSame(clientImage, BrandingLogos.menuLogo(client()));
    }

    /**
     * A client without its own menu logo falls back to the System Info one, as classic.
     */
    @Test
    void menuLogoFallsBackToSystemInformation() {
        Image systemImage = image();
        stubClientInformation(null);
        stubSystemInformation(systemImage);

        assertSame(systemImage, BrandingLogos.menuLogo(client()));
    }

    /**
     * Without a client nor any record there is no menu logo.
     */
    @Test
    void menuLogoIsNullWhenNothingIsConfigured() {
        assertNull(BrandingLogos.menuLogo(null));
    }

    /**
     * A missing record reads as no value.
     */
    @Test
    void valueOfAMissingRecordIsNull() {
        assertNull(BrandingLogos.valueOf((SystemInformation) null, SystemInformation::getYourCompanyURL));
    }

    /**
     * A login logo is described by its version only.
     *
     * @throws JSONException if the description cannot be read
     */
    @Test
    void versionOfDescribesTheUpdateDate() throws JSONException {
        JSONObject description = (JSONObject) BrandingLogos.versionOf(image());

        assertEquals(UPDATED, description.getLong(BrandingLogos.VERSION));
        assertEquals(1, description.length());
    }

    /**
     * A session logo is described by its image id and its version.
     *
     * @throws JSONException if the description cannot be read
     */
    @Test
    void idAndVersionOfDescribesTheImage() throws JSONException {
        JSONObject description = (JSONObject) BrandingLogos.idAndVersionOf(image());

        assertEquals(IMAGE_ID, description.getString(BrandingLogos.ID));
        assertEquals(UPDATED, description.getLong(BrandingLogos.VERSION));
    }

    /**
     * A missing logo is described as JSON null in both descriptions.
     *
     * @throws JSONException if a description cannot be built
     */
    @Test
    void missingLogosAreJsonNull() throws JSONException {
        assertSame(JSONObject.NULL, BrandingLogos.versionOf(null));
        assertSame(JSONObject.NULL, BrandingLogos.idAndVersionOf(null));
    }
}
