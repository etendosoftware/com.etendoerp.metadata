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

import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.base.weld.WeldUtils;
import org.openbravo.client.kernel.I18NComponent;
import org.openbravo.dal.core.OBContext;

/**
 * Builds a JSON object containing all internationalization labels. The texts of the new UI inherit the translations
 * of the Classic messages that have the same base text ({@link ClassicLabelInheritance}).
 */
public class LabelsBuilder extends Builder {
    @Override
    public JSONObject toJSON() throws JSONException {
        JSONObject result = new JSONObject();

        for (I18NComponent.Label label : WeldUtils.getInstanceFromStaticBeanManager(I18NComponent.class).getLabels()) {
            result.put(label.getKey(), label.getValue());
        }

        ClassicLabelInheritance.inherit(result, currentLanguage());

        return result;
    }

    private static String currentLanguage() {
        OBContext context = OBContext.getOBContext();
        return context == null || context.getLanguage() == null ? null : context.getLanguage().getLanguage();
    }
}
