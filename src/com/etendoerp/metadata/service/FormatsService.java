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

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.lang3.StringUtils;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.base.ConfigParameters;
import org.openbravo.base.secureApp.LoginUtils;
import org.openbravo.base.secureApp.VariablesSecureApp;
import org.openbravo.base.session.OBPropertiesProvider;

import com.etendoerp.metadata.exceptions.InternalServerException;

/**
 * Serves GET /meta/formats: the number masks of the installation (Classic's {@code Format.xml}), as the
 * session of the user holds them. The new UI takes from them the number of decimals of each kind of number; the
 * decimal and grouping symbols come from the regional settings of the browser. A mask the session does not hold
 * is left out, and the UI keeps the default of Classic.
 */
public class FormatsService extends MetadataService {
    /** Kind of number the UI knows → name of its format in Format.xml (the "Relation" mask is the one grids use). */
    private static final Map<String, String> FORMAT_NAMES = new LinkedHashMap<>();

    static {
        FORMAT_NAMES.put("amount", "EURORELATION");
        FORMAT_NAMES.put("price", "PRICERELATION");
        FORMAT_NAMES.put("integer", "INTEGERRELATION");
        FORMAT_NAMES.put("quantity", "QTYRELATION");
        FORMAT_NAMES.put("generalQuantity", "GENERALQTYRELATION");
    }

    /**
     * Creates a new FormatsService for the given request/response pair.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     */
    public FormatsService(HttpServletRequest request, HttpServletResponse response) {
        super(request, response);
    }

    /**
     * A session opened only through the new UI (a JWT login) never went through the Classic servlets, which are the
     * ones that read {@code Format.xml} into the session: read it here when the session does not hold it yet.
     *
     * @param vars the variables of the session
     */
    void loadNumberFormats(VariablesSecureApp vars) {
        if (StringUtils.isBlank(vars.getSessionValue("#FORMATOUTPUT|" + FORMAT_NAMES.get("amount")))) {
            LoginUtils.readNumberFormat(vars,
                ConfigParameters.retrieveFrom(getRequest().getServletContext()).getFormatPath());
        }
    }

    /**
     * The date pattern of the installation: the one of the session, or the one of {@code Openbravo.properties} that
     * the Classic servlets copy into it when the session never went through them.
     *
     * @param vars the variables of the session
     * @param sessionKey the session variable that holds the pattern
     * @param propertyKey the property of {@code Openbravo.properties} that defines it
     * @return the pattern, or null when the installation has none
     */
    String dateFormat(VariablesSecureApp vars, String sessionKey, String propertyKey) {
        String pattern = vars.getSessionValue(sessionKey);
        if (StringUtils.isNotBlank(pattern)) {
            return pattern;
        }
        return OBPropertiesProvider.getInstance().getOpenbravoProperties().getProperty(propertyKey);
    }

    private static void putIfPresent(JSONObject target, String key, String value) throws JSONException {
        if (StringUtils.isNotBlank(value)) {
            target.put(key, value);
        }
    }

    @Override
    public void process() throws IOException {
        try {
            VariablesSecureApp vars = new VariablesSecureApp(getRequest());
            loadNumberFormats(vars);
            JSONObject masks = new JSONObject();
            for (Map.Entry<String, String> format : FORMAT_NAMES.entrySet()) {
                String mask = vars.getSessionValue("#FORMATOUTPUT|" + format.getValue());
                if (StringUtils.isNotBlank(mask)) {
                    masks.put(format.getKey(), mask);
                }
            }
            JSONObject formats = new JSONObject().put("masks", masks);
            // Date patterns of the installation (dateFormat.java, dateTimeFormat.java), as Classic shows its dates
            putIfPresent(formats, "dateFormat", dateFormat(vars, "#AD_JavaDateFormat", "dateFormat.java"));
            putIfPresent(formats, "dateTimeFormat",
                dateFormat(vars, "#AD_JavaDateTimeFormat", "dateTimeFormat.java"));
            write(formats);
        } catch (JSONException e) {
            throw new InternalServerException(e.getMessage());
        }
    }
}
