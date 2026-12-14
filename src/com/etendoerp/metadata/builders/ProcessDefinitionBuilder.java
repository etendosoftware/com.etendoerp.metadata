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
import org.openbravo.client.application.Parameter;
import org.openbravo.client.application.Process;
import org.openbravo.client.application.ReportDefinition;
import org.openbravo.service.json.DataResolvingMode;

import java.util.List;

/**
 * Builds a JSON representation of an OBUIAPP process definition and its parameters.
 */
public class ProcessDefinitionBuilder extends Builder {
    private static final String PARAMETERS = "parameters";
    private static final String REPORT = "report";

    private final Process process;

    /**
     * Creates a new ProcessDefinitionBuilder for the given process definition.
     *
     * @param process the OBUIAPP process definition to build JSON for
     */
    public ProcessDefinitionBuilder(Process process) {
        this.process = process;
    }

    @Override
    public JSONObject toJSON() throws JSONException {
        JSONObject processJSON = converter.toJsonObject(process, DataResolvingMode.FULL_TRANSLATABLE);
        JSONObject parameters = new JSONObject();

        for (Parameter param : process.getOBUIAPPParameterList()) {
            parameters.put(param.getDBColumnName(), new ParameterBuilder(param).toJSON());
        }

        processJSON.put(PARAMETERS, parameters);
        // Classic function names of the process hooks (e.g. OB.APRM.MatchStatement.onLoad): the New UI resolves them
        // against the extension scripts a module delivers in web/<javaPackage>/newui/. Emitted from the entity so they
        // are present whatever the role's derived-read access to OBUIAPP_Process: the converter skips
        // non-derived-readable properties for business roles.
        putValueOrNull(processJSON, Process.PROPERTY_LOADFUNCTION, process.getLoadFunction());
        putValueOrNull(processJSON, Process.PROPERTY_CLIENTSIDEVALIDATION, process.getClientSideValidation());
        putValueOrNull(processJSON, Process.PROPERTY_REFRESHFUNCTION, process.getRefreshFunction());

        List<ReportDefinition> reports = process.getOBUIAPPReportList();
        if (!reports.isEmpty()) {
            processJSON.put(REPORT, new ReportDefinitionBuilder(reports.get(0)).toJSON());
        }

        return processJSON;
    }
}
