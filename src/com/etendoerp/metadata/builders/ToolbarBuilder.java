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

import com.etendoerp.metadata.data.Toolbar;
import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.apache.commons.lang3.StringUtils;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.database.ConnectionProvider;
import org.openbravo.erpCommon.utility.Utility;
import org.openbravo.service.db.DalConnectionProvider;
import com.etendoerp.metadata.data.ToolbarWindow;
import org.openbravo.model.ad.ui.Window;

import java.util.List;
import java.util.Map;

/**
 * Builder class for generating JSON representations of Toolbars.
 * This class extends the Builder class and provides methods to convert Toolbar objects
 * into JSON format, as well as to generate a JSON representation of the menu structure.
 */
public class ToolbarBuilder extends Builder {
    /** Prefix of the Classic message (AD_Message) that holds the label of each toolbar button. */
    static final String BUTTON_MESSAGE_PREFIX = "ETMETA_ToolbarButton_";

    /**
     * The label of a button, read like Classic reads its texts: from the message of the button in the
     * language of the user, so a translation module can translate it. The name stored in the button
     * is the answer when there is no message, so installations without it keep their labels.
     */
    static String resolveButtonName(ConnectionProvider connection, String action, String language,
        String storedName) {
        if (StringUtils.isBlank(action)) {
            return storedName;
        }
        String messageKey = BUTTON_MESSAGE_PREFIX + action;
        // Utility.messageBD answers the key itself when the message does not exist
        String text = Utility.messageBD(connection, messageKey, language, false);
        return StringUtils.isBlank(text) || messageKey.equals(text) ? storedName : text;
    }

    private static String currentLanguage() {
        OBContext context = OBContext.getOBContext();
        return context == null || context.getLanguage() == null ? "en_US" : context.getLanguage().getLanguage();
    }

    private JSONArray toolbarWindowsToJSON(Toolbar toolbar) throws JSONException {
        JSONArray windowsArray = new JSONArray();

        for (ToolbarWindow tw : toolbar.getEtmetaToolbarWindowList()) {
            if (!Boolean.TRUE.equals(tw.isActive())) {
                continue;
            }

            Window window = tw.getWindow();

            JSONObject windowJson = new JSONObject()
                    .put("id", window.getId())
                    .put("name", window.getName());

            windowsArray.put(windowJson);
        }

        return windowsArray;
    }



    /**
   * Constructor that initializes the MenuManager.
   * This ensures that the menu is loaded and ready for processing.
   */
  private JSONObject toolbarToJSON(Toolbar t, Map<String, String> classicTranslations,
      Map<String, String> baseTexts) throws JSONException {
    return new JSONObject().put("id", t.getId())
        .put("client", t.getClient().getId())
        .put("organization", t.getOrganization().getId())
        .put("active", t.isActive())
        .put("creationDate", t.getCreationDate().toString())
        .put("createdBy", t.getCreatedBy().getId())
        .put("updated", t.getUpdated().toString())
        .put("updatedBy", t.getUpdatedBy().getId())
        .put("identifier", t.getIdentifier())
        .put("entityName", t.getEntityName())
        .put("name", ClassicLabelInheritance.translate(
            baseTexts.getOrDefault(BUTTON_MESSAGE_PREFIX + t.getAction(),
                resolveButtonName(new DalConnectionProvider(false), t.getAction(), currentLanguage(), t.getName())),
            classicTranslations))
        .put("icon", t.getIcon())
        .put("seqno", t.getSeqno())
        .put("description", t.getDescription())
        .put("etmetaActionHandler", t.getEtmetaActionHandler())
        .put("nameKey", t.getNameKey())
        .put("action", t.getAction())
        .put("buttonType", t.getButtontype())
        .put("section", t.getSection())
        .put("module", t.getModule() != null ? t.getModule().getId() : null)
        .put("windows", toolbarWindowsToJSON(t));
  }

  /**
   * Converts the current ToolbarBuilder instance into a JSON object.
   * This method retrieves the menu structure and converts it into a JSON representation.
   *
   * @return JSONObject representing the menu structure.
   * @throws JSONException if there is an error during JSON creation.
   */
  @Override
  public JSONObject toJSON() throws JSONException {
    JSONObject output = new JSONObject();
    try {
      List<Toolbar> list = OBDal.getInstance().createCriteria(Toolbar.class).list();
      JSONArray data = new JSONArray();
      Map<String, String> classicTranslations = ClassicLabelInheritance.forLanguage(currentLanguage());
      Map<String, String> baseTexts = ClassicLabelInheritance.untranslatedBaseTexts(currentLanguage());
      for (Toolbar t : list) {
        data.put(toolbarToJSON(t, classicTranslations, baseTexts));
      }
      JSONObject response = new JSONObject().put("data", data)
          .put("startRow", 0)
          .put("endRow", data.length() - 1)
          .put("totalRows", data.length())
          .put("status", 0);
      output.put("response", response);
    } catch (JSONException e) {
      logger.error(e.getMessage(), e);
    }
    return output;
  }
}
