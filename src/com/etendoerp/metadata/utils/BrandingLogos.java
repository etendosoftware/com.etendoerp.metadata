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

import java.util.function.Function;

import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.system.Client;
import org.openbravo.model.ad.system.ClientInformation;
import org.openbravo.model.ad.system.SystemInformation;
import org.openbravo.model.ad.utility.Image;

/**
 * Resolves the logos configured in classic (System Info and Client Info) for the new UI, as classic
 * {@code Utility.getImageLogoObject} does, and describes them with the update date of the image as its version,
 * so the browser loads a changed logo without clearing its cache.
 * <p>
 * Callers must run in admin mode: the login screen has no session yet, and the System records belong to the
 * System client.
 */
public final class BrandingLogos {

    /** Key of the image id in the description of a logo. */
    public static final String ID = "id";
    /** Key of the version (update date of the image, in milliseconds) in the description of a logo. */
    public static final String VERSION = "version";

    /** The System Info record is a singleton with this id. */
    public static final String SYSTEM_INFORMATION_ID = "0";

    private BrandingLogos() {
    }

    /**
     * @return the System Info record of the installation, or {@code null} when it cannot be read
     */
    public static SystemInformation systemInformation() {
        return OBDal.getInstance().get(SystemInformation.class, SYSTEM_INFORMATION_ID);
    }

    /**
     * Reads a value of a record that may be missing.
     *
     * @param record the record, or {@code null}
     * @param getter the value to read
     * @param <T>    the type of the record
     * @param <R>    the type of the value
     * @return the value, or {@code null} when there is no record
     */
    public static <T, R> R valueOf(T record, Function<T, R> getter) {
        return record == null ? null : getter.apply(record);
    }

    /**
     * The menu logo of a client: its own Client Info image and, when it has none, the System Info one.
     *
     * @param client the client of the session, or {@code null}
     * @return the image, or {@code null} when neither is configured
     */
    public static Image menuLogo(Client client) {
        ClientInformation clientInformation = client == null ? null
                : OBDal.getInstance().get(ClientInformation.class, client.getId());
        Image image = valueOf(clientInformation, ClientInformation::getYourCompanyMenuImage);
        if (image != null) {
            return image;
        }
        return valueOf(systemInformation(), SystemInformation::getYourCompanyMenuImage);
    }

    /**
     * Describes a logo shown before the login: only its version, since the image is requested by its key.
     *
     * @param image the image, or {@code null}
     * @return {@code {version}}, or {@link JSONObject#NULL} when there is no image
     * @throws JSONException if the description cannot be built
     */
    public static Object versionOf(Image image) throws JSONException {
        if (image == null) {
            return JSONObject.NULL;
        }
        return new JSONObject().put(VERSION, image.getUpdated().getTime());
    }

    /**
     * Describes a logo shown in the session: its image id, requested through the stored image servlet, and its
     * version.
     *
     * @param image the image, or {@code null}
     * @return {@code {id, version}}, or {@link JSONObject#NULL} when there is no image
     * @throws JSONException if the description cannot be built
     */
    public static Object idAndVersionOf(Image image) throws JSONException {
        if (image == null) {
            return JSONObject.NULL;
        }
        return new JSONObject().put(ID, image.getId()).put(VERSION, image.getUpdated().getTime());
    }
}
