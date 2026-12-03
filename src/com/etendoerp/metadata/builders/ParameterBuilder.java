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
import org.openbravo.client.application.DynamicExpressionParser;
import org.openbravo.client.application.Parameter;
import org.openbravo.client.application.RefWindow;
import org.openbravo.model.ad.domain.Reference;
import org.openbravo.service.json.DataResolvingMode;

import java.util.List;

import static com.etendoerp.metadata.builders.FieldBuilder.getListInfo;
import static com.etendoerp.metadata.builders.FieldBuilder.getSelectorInfo;
import static com.etendoerp.metadata.utils.Constants.*;

/**
 * Builds a JSON representation of a process definition parameter including selector and list info.
 */
public class ParameterBuilder extends Builder {
    /** Public key for the parameter onChange hook in the JSON response. */
    private static final String ETMETA_ON_PARAMETER_CHANGE = "etmetaOnParameterChange";
    /** Public key for the parameter onGridLoad hook in the JSON response. */
    private static final String ETMETA_ON_GRID_LOAD = "etmetaOnGridLoad";

    private final Parameter parameter;

    /**
     * Creates a new ParameterBuilder for the given parameter.
     *
     * @param parameter the process definition parameter to build JSON for
     */
    public ParameterBuilder(Parameter parameter) {
        this.parameter = parameter;
    }

    private static boolean isSelectorParameter(Parameter parameter) {
        return parameter != null && parameter.getReference() != null && SELECTOR_REFERENCES.contains(
            parameter.getReference().getId());
    }

    /**
     * Process Definition parameters using the OBUISEL_Multi Selector reference
     * (e.g. NotPostedDocuments.accounting_status) need the same selector JSON as
     * standard selectors so the client can resolve datasource and grid columns.
     */
    private static boolean isMultiSelectorParameter(Parameter parameter) {
        return parameter != null && parameter.getReference() != null &&
               MULTI_SELECTOR_REFERENCE_ID.equals(parameter.getReference().getId());
    }

    private static boolean isListParameter(Parameter parameter) {
        return parameter != null && parameter.getReference() != null &&
               (LIST_REFERENCE_ID.equals(parameter.getReference().getId()) ||
                BUTTON_REFERENCE_ID.equals(parameter.getReference().getId()));
    }


    private static boolean isButtonListParameter(Parameter parameter) {
        return parameter != null && parameter.getReference() != null &&
               BUTTON_LIST_REFERENCE_ID.equals(parameter.getReference().getId());
    }

    private static boolean isWindowReference(Parameter parameter) {
        return parameter != null && parameter.getReference() != null && WINDOW_REFERENCE_ID.equals(
            parameter.getReference().getId());
    }

    @Override
    public JSONObject toJSON() throws JSONException {
        JSONObject json = converter.toJsonObject(parameter, DataResolvingMode.FULL_TRANSLATABLE);

        addReadOnlyLogicExpression(json, parameter);
        addDisplayLogicExpression(json, parameter);
        addSelectorInfo(json, parameter);
        addListInfo(json, parameter);
        addButtonListInfo(json, parameter);
        addWindowInfo(json, parameter);
        addFieldGroupCollapsed(json, parameter);
        // Emit the parameter-level JS-hook columns directly from the entity so they are
        // always present regardless of the role's derived-read access to OBUIAPP_Parameter.
        putValueOrNull(json, ETMETA_ON_PARAMETER_CHANGE, parameter.getEtmetaOnParameterChange());
        putValueOrNull(json, ETMETA_ON_GRID_LOAD, parameter.getEtmetaOnGridLoad());
        // Classic function names (e.g. OB.ETRVS.OnChange.organizationOnChange): the New UI resolves them
        // against the extension scripts a module delivers in web/<javaPackage>/newui/.
        putValueOrNull(json, Parameter.PROPERTY_ONCHANGEFUNCTION, parameter.getOnChangeFunction());
        putValueOrNull(json, Parameter.PROPERTY_ONGRIDLOADFUNCTION, parameter.getOnGridLoadFunction());

        return json;
    }

    private void addReadOnlyLogicExpression(JSONObject json, Parameter parameter) {
        try {
            String readOnlyLogic = parameter.getReadOnlyLogic();
            if (readOnlyLogic != null && !readOnlyLogic.isBlank()) {
                DynamicExpressionParser parser = new DynamicExpressionParser(readOnlyLogic, parameter, true);
                json.put("readOnlyLogicExpression", parser.getJSExpression());
            }
        } catch (Exception e) {
            logger.warn("Error building readOnlyLogic for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    private void addDisplayLogicExpression(JSONObject json, Parameter parameter) {
        try {
            String displayLogic = parameter.getDisplayLogic();
            if (displayLogic != null && !displayLogic.isBlank()) {
                DynamicExpressionParser parser = new DynamicExpressionParser(displayLogic, parameter, true);
                json.put("displayLogicExpression", parser.getJSExpression());
            }
        } catch (Exception e) {
            logger.warn("Error building displayLogic for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    private void addSelectorInfo(JSONObject json, Parameter parameter) {
        try {
            if (isSelectorParameter(parameter) || isMultiSelectorParameter(parameter)) {
                json.put("selector", getSelectorInfo(parameter.getId(), parameter.getReferenceSearchKey()));
            }
        } catch (Exception e) {
            logger.warn("Error building selector info for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    private void addListInfo(JSONObject json, Parameter parameter) {
        try {
            if (isListParameter(parameter)) {
                json.put("refList", getListInfo(parameter.getReferenceSearchKey(), language));
            }
        } catch (Exception e) {
            logger.warn("Error building refList for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    private void addButtonListInfo(JSONObject json, Parameter parameter) {
        try {
            if (isButtonListParameter(parameter) && parameter.getReferenceSearchKey() != null) {
                json.put("refList", getListInfo(parameter.getReferenceSearchKey(), language));
            }
        } catch (Exception e) {
            logger.warn("Error building refList for BUTTON_LIST parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    private void addWindowInfo(JSONObject json, Parameter parameter) {
        try {
            if (isWindowReference(parameter)) {
                Reference referenceSearchKey = parameter.getReferenceSearchKey();
                List<RefWindow> refWindows = referenceSearchKey.getOBUIAPPRefWindowList();
                if (!refWindows.isEmpty()) {
                    json.put("window", new WindowBuilder(refWindows.get(0).getWindow().getId()).toJSON());
                }
            }
        } catch (Exception e) {
            logger.warn("Error building window info for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }

    /**
     * Adds the {@code fieldGroupCollapsed} property to the parameter JSON when the
     * parameter belongs to a FieldGroup. Mirrors the classic UI behavior implemented
     * in {@code OBViewParameterHandler.OBViewParamGroup#isExpanded()}: a section is
     * collapsed by default iff {@code AD_FieldGroup.IsCollapsed} is {@code true}.
     *
     * @param json      the JSON object to enrich
     * @param parameter the process definition parameter being serialized
     */
    private void addFieldGroupCollapsed(JSONObject json, Parameter parameter) {
        try {
            org.openbravo.model.ad.ui.FieldGroup fg = parameter.getFieldGroup();
            if (fg != null) {
                json.put("fieldGroupCollapsed", Boolean.TRUE.equals(fg.isCollapsed()));
            }
        } catch (Exception e) {
            logger.warn("Error building fieldGroupCollapsed for parameter {}: {}", parameter.getId(), e.getMessage(), e);
        }
    }
}
