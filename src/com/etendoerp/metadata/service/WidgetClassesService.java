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

package com.etendoerp.metadata.service;

import com.etendoerp.metadata.builders.ClassicLabelInheritance;
import com.etendoerp.metadata.exceptions.InternalServerException;
import com.etendoerp.metadata.widgets.WidgetDataResolver;
import com.etendoerp.metadata.widgets.WidgetResolverRegistryHolder;
import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONObject;
import org.hibernate.query.Query;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * GET /meta/widget/classes — returns all active ETMETA_WIDGET_CLASS records with their params.
 */
public class WidgetClassesService extends MetadataService {

    private static final String CLASS_HQL =
        "select wc.id, wc.name, wc.type, wc.title, wc.description, " +
        "wc.defaultWidth, wc.defaultHeight, wc.refreshInterval " +
        "from etmeta_Widget_Class wc where wc.active = true " +
        "and ( not exists (from etmeta_Widget_Class_Access a where a.widgetClass = wc and a.active = true) " +
        "   or exists (from etmeta_Widget_Class_Access a where a.widgetClass = wc and a.active = true and a.role.id = :roleId) ) " +
        "order by wc.name";

    private static final String PARAM_HQL =
        "select p.name, p.displayName, p.type, p.isRequired, p.isFixed, " +
        "p.defaultValue, p.listValues " +
        "from etmeta_Widget_Param p where p.widgetClass.id = :classId " +
        "and p.active = true order by p.sequence";

    /**
     * Creates a new WidgetClassesService for the given request/response pair.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     */
    public WidgetClassesService(HttpServletRequest request, HttpServletResponse response) {
        super(request, response);
    }

    @Override
    public void process() throws IOException {
        try {
            String roleId = OBContext.getOBContext().getRole().getId();
            OBContext.setAdminMode(true);
            JSONArray classes = new JSONArray();
            Map<String, String> classic = ClassicLabelInheritance.forLanguage(ClassicLabelInheritance.currentLanguage());
            Query<Object[]> q = OBDal.getInstance().getSession()
                    .createQuery(CLASS_HQL, Object[].class);
            q.setParameter("roleId", roleId);
            for (Object[] row : q.list()) {
                String type = (String) row[2];
                WidgetDataResolver resolver = WidgetResolverRegistryHolder.getInstance().getResolver(type);
                boolean available = resolver == null || resolver.isAvailable();
                JSONObject cls = new JSONObject()
                        .put("widgetClassId", row[0])
                        .put("name",          row[1])
                        .put("type",          type)
                        .put("title",         ClassicLabelInheritance.translate((String) row[3], classic))
                        .put("description",   ClassicLabelInheritance.translate((String) row[4], classic))
                        .put("defaultWidth",  row[5])
                        .put("defaultHeight", row[6])
                        .put("refreshInterval", row[7])
                        .put("available",     available)
                        .put("params", buildParams((String) row[0]));
                classes.put(cls);
            }
            write(new JSONObject().put("classes", classes));
        } catch (Exception e) {
            throw new InternalServerException(e.getMessage(), e);
        } finally {
            OBContext.restorePreviousMode();
        }
    }

    private JSONArray buildParams(String classId) throws Exception {
        JSONArray params = new JSONArray();
        Query<Object[]> pq = OBDal.getInstance().getSession()
                .createQuery(PARAM_HQL, Object[].class);
        pq.setParameter("classId", classId);
        for (Object[] p : pq.list()) {
            JSONObject param = new JSONObject()
                    .put("name",         p[0])
                    .put("displayName",  p[1])
                    .put("type",         p[2])
                    .put("required",     Boolean.TRUE.equals(p[3]))
                    .put("fixed",        Boolean.TRUE.equals(p[4]))
                    .put("defaultValue", p[5]);
            if (p[6] != null) {
                param.put("listValues", parseListValues((String) p[6]));
            }
            params.put(param);
        }
        return params;
    }

    private JSONArray parseListValues(String raw) throws Exception {
        // Format: "value1:label1,value2:label2"
        JSONArray arr = new JSONArray();
        for (String pair : raw.split(",")) {
            String[] parts = pair.split(":", 2);
            if (parts.length == 2) {
                arr.put(new JSONObject().put("value", parts[0].trim()).put("label", parts[1].trim()));
            }
        }
        return arr;
    }
}
